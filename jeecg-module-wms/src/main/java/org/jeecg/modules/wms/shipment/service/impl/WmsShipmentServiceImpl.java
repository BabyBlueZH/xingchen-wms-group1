package org.jeecg.modules.wms.shipment.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.jeecg.common.exception.JeecgBootException;
import org.jeecg.modules.wms.config.WarehouseDictEnum;
import org.jeecg.modules.wms.inventory.entity.WmsInventory;
import org.jeecg.modules.wms.inventory.mapper.WmsInventoryMapper;
import org.jeecg.modules.wms.inventory.service.IWmsInventoryService;
import org.jeecg.modules.wms.outorder.entity.WmsOutOrders;
import org.jeecg.modules.wms.outorder.entity.WmsOutOrdersAllocation;
import org.jeecg.modules.wms.outorder.mapper.WmsOutOrdersAllocationMapper;
import org.jeecg.modules.wms.outorder.mapper.WmsOutOrdersMapper;
import org.jeecg.modules.wms.shipment.entity.WmsShipment;
import org.jeecg.modules.wms.shipment.entity.WmsShipmentDetail;
import org.jeecg.modules.wms.shipment.mapper.WmsShipmentDetailMapper;
import org.jeecg.modules.wms.shipment.mapper.WmsShipmentMapper;
import org.jeecg.modules.wms.shipment.mq.WaybillProducer;
import org.jeecg.modules.wms.shipment.vo.WaybillMessage;
import org.jeecg.modules.wms.statemachine.OutboundStateMachine;
import org.jeecg.modules.wms.statemachine.WaveStateMachine;
import org.jeecg.modules.wms.wave.entity.WmsWaveMaster;
import org.jeecg.modules.wms.wave.mapper.WmsWaveMasterMapper;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.text.SimpleDateFormat;
import java.util.*;

/**
 * 打包复核、称重校验告警、异步运单调度与发货交接服务
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class WmsShipmentServiceImpl extends ServiceImpl<WmsShipmentMapper, WmsShipment> {

    /** 重量偏差告警阈值：10% */
    public static final double WEIGHT_DIFF_THRESHOLD = 0.10;

    private final WmsShipmentDetailMapper detailMapper;
    private final WmsOutOrdersMapper outOrdersMapper;
    private final WmsOutOrdersAllocationMapper allocationMapper;
    private final WmsWaveMasterMapper waveMasterMapper;
    private final WmsInventoryMapper inventoryMapper;
    private final IWmsInventoryService inventoryService;
    private final WaybillProducer waybillProducer;

    /**
     * 打包复核 + 称重校验（偏差超过 10% 触发超阈值告警）
     */
    @Transactional(rollbackFor = Exception.class)
    public Map<String, Object> packAndWeighOrder(String orderId, double actualWeight,
                                                 double expectedWeight, String packerId,
                                                 boolean forceAccept) {
        WmsOutOrders order = outOrdersMapper.selectById(orderId);
        if (order == null) {
            throw new JeecgBootException("出库单不存在: " + orderId);
        }
        OutboundStateMachine.assertTransition(order.getStatus(), WarehouseDictEnum.OUTBOUND_PACKED);

        double diffRatio = expectedWeight > 0
                ? Math.abs(actualWeight - expectedWeight) / expectedWeight : 0.0;
        boolean weightAlert = diffRatio > WEIGHT_DIFF_THRESHOLD;
        if (weightAlert && !forceAccept) {
            throw new JeecgBootException(String.format(
                    "称重校验超阈值告警！理论重量 %.2f kg，实测重量 %.2f kg，偏差 %.1f%% 超过 10%%，请人工复核",
                    expectedWeight, actualWeight, diffRatio * 100));
        }

        Date now = new Date();
        WmsShipment shipment = new WmsShipment();
        shipment.setShipmentNo("SHP" + new SimpleDateFormat("yyyyMMddHHmmssSSS").format(now));
        shipment.setOrderId(orderId);
        shipment.setWaveId(order.getWaveId());
        shipment.setShipmentType(WarehouseDictEnum.PACKAGE_TYPE_STANDARD.getCode());
        shipment.setCarrierId(StringUtils.defaultIfBlank(order.getCarrierCode(), "SF"));
        shipment.setTotalWeight(actualWeight);
        shipment.setWeightUnit("KG");
        shipment.setPackageCount(1);
        shipment.setToAddress(order.getShippingAddress());
        shipment.setContact(order.getContact());
        shipment.setPackerId(packerId);
        shipment.setStatus(WarehouseDictEnum.PACKAGE_STATUS_PACKED.getCode());
        shipment.setCreateTime(now);
        shipment.setTenantId(0);
        this.save(shipment);

        order.setStatus(WarehouseDictEnum.OUTBOUND_PACKED.getCode());
        order.setUpdateTime(now);
        outOrdersMapper.updateById(order);

        // 投递 RabbitMQ 异步运单申请
        waybillProducer.sendWaybillRequest(new WaybillMessage(
                shipment.getId(), orderId, shipment.getCarrierId(), 0, false, null));

        Map<String, Object> resp = new LinkedHashMap<>();
        resp.put("shipment", shipment);
        resp.put("weightAlert", weightAlert);
        resp.put("diffRatio", diffRatio);
        return resp;
    }

    /**
     * 定时任务：每 30 秒扫描已打包但尚未回写运单号的包裹，自动补发 MQ 运单消息
     */
    @Scheduled(fixedDelay = 30000)
    public void scheduledEnqueuePendingWaybills() {
        List<WmsShipment> pending = this.list(new LambdaQueryWrapper<WmsShipment>()
                .eq(WmsShipment::getStatus, WarehouseDictEnum.PACKAGE_STATUS_PACKED.getCode())
                .isNull(WmsShipment::getTrackingNo));
        for (WmsShipment shipment : pending) {
            waybillProducer.sendWaybillRequest(new WaybillMessage(
                    shipment.getId(), shipment.getOrderId(), shipment.getCarrierId(), 0, false, null));
        }
    }

    /**
     * 发货交接确认：校验运单号 -> 扣减实际在库数量并写 OUTBOUND 流水 -> 推进包裹/出库单/波次状态
     */
    @Transactional(rollbackFor = Exception.class)
    public WmsShipment confirmShipmentHandover(String shipmentId, String shipperId) {
        WmsShipment shipment = this.getById(shipmentId);
        if (shipment == null) {
            throw new JeecgBootException("包裹不存在: " + shipmentId);
        }
        if (!WarehouseDictEnum.PACKAGE_STATUS_PACKED.getCode().equals(shipment.getStatus())) {
            throw new JeecgBootException("仅已打包状态的包裹允许发货交接: " + shipment.getStatus());
        }
        if (StringUtils.isBlank(shipment.getTrackingNo())) {
            throw new JeecgBootException("运单号尚未生成，请等待异步运单回写后再发货");
        }

        WmsOutOrders order = outOrdersMapper.selectById(shipment.getOrderId());
        if (order == null) {
            throw new JeecgBootException("关联出库单不存在: " + shipment.getOrderId());
        }
        OutboundStateMachine.assertTransition(order.getStatus(), WarehouseDictEnum.OUTBOUND_SHIPPED);

        // 扣减在库数量并写 OUTBOUND 库存流水
        List<WmsOutOrdersAllocation> allocations = allocationMapper.selectList(
                new LambdaQueryWrapper<WmsOutOrdersAllocation>().eq(WmsOutOrdersAllocation::getOrderId, order.getId()));
        for (WmsOutOrdersAllocation alloc : allocations) {
            int qty = alloc.getAllocatedQuantity() == null ? 0 : alloc.getAllocatedQuantity();
            if (qty > 0) {
                int updated = inventoryMapper.deductStockOnOutbound(alloc.getInventoryId(), qty);
                if (updated <= 0) {
                    throw new JeecgBootException("在库库存不足，无法完成发货扣减: inventoryId=" + alloc.getInventoryId());
                }
                WmsInventory inv = inventoryMapper.selectById(alloc.getInventoryId());
                if (inv != null) {
                    inventoryService.recordTransaction(inv, -qty, WarehouseDictEnum.INVENTORY_OUTBOUND.getCode(),
                            order.getOrderNo(), "发货交接出库，运单号=" + shipment.getTrackingNo());
                    inventoryService.evictStockCache(inv.getWarehouseId(), inv.getProductId());
                }
            }
        }

        Date now = new Date();
        shipment.setStatus(WarehouseDictEnum.PACKAGE_STATUS_SHIPPED.getCode());
        shipment.setShipperId(shipperId);
        shipment.setActualDeparture(now);
        shipment.setUpdateTime(now);
        this.updateById(shipment);

        order.setStatus(WarehouseDictEnum.OUTBOUND_SHIPPED.getCode());
        order.setActualShipTime(now);
        order.setUpdateTime(now);
        outOrdersMapper.updateById(order);

        // 若波次下所有出库单均已发货，则推进波次状态至 SHIPPED
        if (StringUtils.isNotBlank(order.getWaveId())) {
            long unshipped = outOrdersMapper.selectCount(new LambdaQueryWrapper<WmsOutOrders>()
                    .eq(WmsOutOrders::getWaveId, order.getWaveId())
                    .ne(WmsOutOrders::getStatus, WarehouseDictEnum.OUTBOUND_SHIPPED.getCode()));
            if (unshipped == 0) {
                WmsWaveMaster wave = waveMasterMapper.selectById(order.getWaveId());
                if (wave != null && WarehouseDictEnum.WAVE_PACKED.getCode().equals(wave.getStatus())) {
                    WaveStateMachine.assertTransition(wave.getStatus(), WarehouseDictEnum.WAVE_SHIPPED);
                    wave.setStatus(WarehouseDictEnum.WAVE_SHIPPED.getCode());
                    wave.setUpdateTime(now);
                    waveMasterMapper.updateById(wave);
                }
            }
        }
        return shipment;
    }

    public List<WmsShipmentDetail> listDetailsByMainId(String shipmentId) {
        return detailMapper.selectList(new LambdaQueryWrapper<WmsShipmentDetail>()
                .eq(WmsShipmentDetail::getShipmentId, shipmentId));
    }
}
