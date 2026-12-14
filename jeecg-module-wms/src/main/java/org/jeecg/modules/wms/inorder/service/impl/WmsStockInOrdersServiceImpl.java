package org.jeecg.modules.wms.inorder.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import lombok.RequiredArgsConstructor;
import org.apache.commons.lang3.StringUtils;
import org.jeecg.common.exception.JeecgBootException;
import org.jeecg.modules.wms.config.WarehouseDictEnum;
import org.jeecg.modules.wms.inorder.entity.WmsStockInOrderItems;
import org.jeecg.modules.wms.inorder.entity.WmsStockInOrders;
import org.jeecg.modules.wms.inorder.mapper.WmsStockInOrderItemsMapper;
import org.jeecg.modules.wms.inorder.mapper.WmsStockInOrdersMapper;
import org.jeecg.modules.wms.inorder.service.IWmsStockInOrdersService;
import org.jeecg.modules.wms.inventory.service.IWmsInventoryService;
import org.jeecg.modules.wms.statemachine.InboundStateMachine;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.List;

@Service
@RequiredArgsConstructor
public class WmsStockInOrdersServiceImpl extends ServiceImpl<WmsStockInOrdersMapper, WmsStockInOrders>
        implements IWmsStockInOrdersService {

    private final WmsStockInOrderItemsMapper itemsMapper;
    private final IWmsInventoryService inventoryService;

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void saveMain(WmsStockInOrders order, List<WmsStockInOrderItems> items) {
        Date now = new Date();
        if (StringUtils.isBlank(order.getOrderNumber())) {
            order.setOrderNumber("IN" + new SimpleDateFormat("yyyyMMddHHmmssSSS").format(now));
        }
        order.setStatus(WarehouseDictEnum.INBOUND_INITIAL.getCode());
        order.setCreateTime(now);
        order.setTotalReceivedQuantity(0);
        order.setTotalShelvedQuantity(0);
        order.setTotalDefectiveQuantity(0);
        int totalExp = items == null ? 0 : items.stream()
                .mapToInt(i -> i.getExpectedQuantity() == null ? 0 : i.getExpectedQuantity()).sum();
        order.setTotalExpectedQuantity(totalExp);
        this.save(order);

        if (items != null) {
            for (WmsStockInOrderItems item : items) {
                item.setOrderId(order.getId());
                item.setStatus(WarehouseDictEnum.INBOUND_DETAIL_INITIAL.getCode());
                item.setReceivedQuantity(0);
                item.setShelvedQuantity(0);
                item.setDefectiveQuantity(0);
                item.setCreateTime(now);
                itemsMapper.insert(item);
            }
        }
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void updateMain(WmsStockInOrders order, List<WmsStockInOrderItems> items) {
        WmsStockInOrders existing = requireOrder(order.getId());
        if (!WarehouseDictEnum.INBOUND_INITIAL.getCode().equals(existing.getStatus())
                && !WarehouseDictEnum.INBOUND_REJECTED.getCode().equals(existing.getStatus())) {
            throw new JeecgBootException("仅初始或审核驳回状态的入库单允许编辑");
        }
        order.setUpdateTime(new Date());
        int totalExp = items == null ? 0 : items.stream()
                .mapToInt(i -> i.getExpectedQuantity() == null ? 0 : i.getExpectedQuantity()).sum();
        order.setTotalExpectedQuantity(totalExp);
        this.updateById(order);

        itemsMapper.delete(new LambdaQueryWrapper<WmsStockInOrderItems>()
                .eq(WmsStockInOrderItems::getOrderId, order.getId()));
        if (items != null) {
            for (WmsStockInOrderItems item : items) {
                item.setId(null);
                item.setOrderId(order.getId());
                item.setStatus(WarehouseDictEnum.INBOUND_DETAIL_INITIAL.getCode());
                item.setCreateTime(new Date());
                itemsMapper.insert(item);
            }
        }
    }

    @Override
    public List<WmsStockInOrderItems> selectItemsByMainId(String mainId) {
        return itemsMapper.selectList(new LambdaQueryWrapper<WmsStockInOrderItems>()
                .eq(WmsStockInOrderItems::getOrderId, mainId));
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void submitAudit(String orderId) {
        WmsStockInOrders order = requireOrder(orderId);
        InboundStateMachine.assertTransition(order.getStatus(), WarehouseDictEnum.INBOUND_SUBMIT_AUDIT);
        order.setStatus(WarehouseDictEnum.INBOUND_SUBMIT_AUDIT.getCode());
        order.setUpdateTime(new Date());
        this.updateById(order);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void audit(String orderId, boolean approved, String remark) {
        WmsStockInOrders order = requireOrder(orderId);
        WarehouseDictEnum target = approved ? WarehouseDictEnum.INBOUND_APPROVED : WarehouseDictEnum.INBOUND_REJECTED;
        InboundStateMachine.assertTransition(order.getStatus(), target);
        order.setStatus(target.getCode());
        if (StringUtils.isNotBlank(remark)) {
            order.setRemarks(remark);
        }
        order.setUpdateTime(new Date());
        this.updateById(order);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void receiveItem(String orderId, String itemId, int receivedQty, int defectiveQty) {
        if (receivedQty < 0 || defectiveQty < 0 || (receivedQty + defectiveQty) <= 0) {
            throw new JeecgBootException("收货数量与不良品数量无效");
        }
        WmsStockInOrders order = requireOrder(orderId);
        if (WarehouseDictEnum.INBOUND_APPROVED.getCode().equals(order.getStatus())) {
            InboundStateMachine.assertTransition(order.getStatus(), WarehouseDictEnum.INBOUND_RECEIVING);
            order.setStatus(WarehouseDictEnum.INBOUND_RECEIVING.getCode());
        } else if (!WarehouseDictEnum.INBOUND_RECEIVING.getCode().equals(order.getStatus())) {
            throw new JeecgBootException("当前入库单状态不允许收货: " + order.getStatus());
        }

        WmsStockInOrderItems item = itemsMapper.selectById(itemId);
        if (item == null || !orderId.equals(item.getOrderId())) {
            throw new JeecgBootException("入库单明细不存在");
        }
        int newRec = (item.getReceivedQuantity() == null ? 0 : item.getReceivedQuantity()) + receivedQty;
        int newDef = (item.getDefectiveQuantity() == null ? 0 : item.getDefectiveQuantity()) + defectiveQty;
        item.setReceivedQuantity(newRec);
        item.setDefectiveQuantity(newDef);
        item.setStatus(newRec + newDef >= item.getExpectedQuantity()
                ? WarehouseDictEnum.INBOUND_DETAIL_RECEIVED.getCode()
                : WarehouseDictEnum.INBOUND_DETAIL_RECEIVING.getCode());
        item.setUpdateTime(new Date());
        itemsMapper.updateById(item);

        List<WmsStockInOrderItems> allItems = selectItemsByMainId(orderId);
        int sumRec = allItems.stream().mapToInt(i -> i.getReceivedQuantity() == null ? 0 : i.getReceivedQuantity()).sum();
        int sumDef = allItems.stream().mapToInt(i -> i.getDefectiveQuantity() == null ? 0 : i.getDefectiveQuantity()).sum();
        boolean allDone = allItems.stream().allMatch(i ->
                WarehouseDictEnum.INBOUND_DETAIL_RECEIVED.getCode().equals(i.getStatus()));
        order.setTotalReceivedQuantity(sumRec);
        order.setTotalDefectiveQuantity(sumDef);
        if (allDone) {
            InboundStateMachine.assertTransition(order.getStatus(), WarehouseDictEnum.INBOUND_RECEIVED);
            order.setStatus(WarehouseDictEnum.INBOUND_RECEIVED.getCode());
        }
        order.setUpdateTime(new Date());
        this.updateById(order);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void putawayItem(String orderId, String itemId, String locationCode,
                            String batchNumber, int shelvedQty, Date expiryDate) {
        if (shelvedQty <= 0) {
            throw new JeecgBootException("上架数量必须大于0");
        }
        WmsStockInOrders order = requireOrder(orderId);
        if (WarehouseDictEnum.INBOUND_RECEIVED.getCode().equals(order.getStatus())) {
            InboundStateMachine.assertTransition(order.getStatus(), WarehouseDictEnum.INBOUND_PUTAWAYING);
            order.setStatus(WarehouseDictEnum.INBOUND_PUTAWAYING.getCode());
        } else if (!WarehouseDictEnum.INBOUND_PUTAWAYING.getCode().equals(order.getStatus())) {
            throw new JeecgBootException("当前入库单状态不允许上架: " + order.getStatus());
        }

        WmsStockInOrderItems item = itemsMapper.selectById(itemId);
        if (item == null || !orderId.equals(item.getOrderId())) {
            throw new JeecgBootException("入库单明细不存在");
        }
        int newShelved = (item.getShelvedQuantity() == null ? 0 : item.getShelvedQuantity()) + shelvedQty;
        if (newShelved > (item.getReceivedQuantity() == null ? 0 : item.getReceivedQuantity())) {
            throw new JeecgBootException("上架数量不能超过良品收货数量");
        }
        item.setShelvedQuantity(newShelved);
        if (newShelved == item.getReceivedQuantity()) {
            item.setStatus(WarehouseDictEnum.INBOUND_DETAIL_PUTAWAYED.getCode());
        }
        item.setUpdateTime(new Date());
        itemsMapper.updateById(item);

        // 同步更新库存并写流水日志
        inventoryService.increaseStockOnPutaway(
                order.getOwnerId(), order.getWarehouseId(), item.getProductId(),
                locationCode, batchNumber, shelvedQty, expiryDate, order.getOrderNumber());

        List<WmsStockInOrderItems> allItems = selectItemsByMainId(orderId);
        int sumShelved = allItems.stream().mapToInt(i -> i.getShelvedQuantity() == null ? 0 : i.getShelvedQuantity()).sum();
        boolean allShelved = allItems.stream().allMatch(i ->
                WarehouseDictEnum.INBOUND_DETAIL_PUTAWAYED.getCode().equals(i.getStatus()));
        order.setTotalShelvedQuantity(sumShelved);
        if (allShelved) {
            InboundStateMachine.assertTransition(order.getStatus(), WarehouseDictEnum.INBOUND_PUTAWAYED);
            order.setStatus(WarehouseDictEnum.INBOUND_PUTAWAYED.getCode());
        }
        order.setUpdateTime(new Date());
        this.updateById(order);
    }

    private WmsStockInOrders requireOrder(String orderId) {
        WmsStockInOrders order = this.getById(orderId);
        if (order == null) {
            throw new JeecgBootException("入库单不存在: " + orderId);
        }
        return order;
    }
}
