package org.jeecg.modules.wms.outorder.service.impl;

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
import org.jeecg.modules.wms.outorder.entity.WmsOutOrdersItems;
import org.jeecg.modules.wms.outorder.mapper.WmsOutOrdersAllocationMapper;
import org.jeecg.modules.wms.outorder.mapper.WmsOutOrdersItemsMapper;
import org.jeecg.modules.wms.outorder.mapper.WmsOutOrdersMapper;
import org.jeecg.modules.wms.outorder.service.IWmsOutOrdersService;
import org.jeecg.modules.wms.statemachine.OutboundStateMachine;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;

@Slf4j
@Service
@RequiredArgsConstructor
public class WmsOutOrdersServiceImpl extends ServiceImpl<WmsOutOrdersMapper, WmsOutOrders>
        implements IWmsOutOrdersService {

    private final WmsOutOrdersItemsMapper itemsMapper;
    private final WmsOutOrdersAllocationMapper allocationMapper;
    private final WmsInventoryMapper inventoryMapper;
    private final IWmsInventoryService inventoryService;

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void saveMain(WmsOutOrders order, List<WmsOutOrdersItems> items) {
        if (items == null || items.isEmpty()) {
            throw new JeecgBootException("出库单必须至少包含一条商品明细");
        }
        Date now = new Date();
        if (StringUtils.isBlank(order.getOrderNo())) {
            order.setOrderNo("OUT" + new SimpleDateFormat("yyyyMMddHHmmssSSS").format(now));
        }
        order.setStatus(WarehouseDictEnum.OUTBOUND_CREATED.getCode());
        order.setCreatedWaybill("0");
        order.setCreateTime(now);
        order.setTotalSku(items.size());
        order.setTotalQuantity(items.stream()
                .mapToInt(i -> i.getExpectedQuantity() == null ? 0 : i.getExpectedQuantity()).sum());
        this.save(order);

        for (WmsOutOrdersItems item : items) {
            item.setOrderId(order.getId());
            item.setAllocatedQuantity(0);
            item.setPickedQuantity(0);
            item.setPackedQuantity(0);
            item.setStatus(WarehouseDictEnum.OUTBOUND_DETAIL_CREATED.getCode());
            item.setCreateTime(now);
            itemsMapper.insert(item);
        }
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void updateMain(WmsOutOrders order, List<WmsOutOrdersItems> items) {
        WmsOutOrders existing = requireOrder(order.getId());
        if (!WarehouseDictEnum.OUTBOUND_CREATED.getCode().equals(existing.getStatus())
                && !WarehouseDictEnum.OUTBOUND_REJECTED.getCode().equals(existing.getStatus())) {
            throw new JeecgBootException("仅已创建或审核失败状态的出库单允许修改");
        }
        Date now = new Date();
        order.setUpdateTime(now);
        if (items != null) {
            order.setTotalSku(items.size());
            order.setTotalQuantity(items.stream()
                    .mapToInt(i -> i.getExpectedQuantity() == null ? 0 : i.getExpectedQuantity()).sum());
        }
        this.updateById(order);

        itemsMapper.delete(new LambdaQueryWrapper<WmsOutOrdersItems>()
                .eq(WmsOutOrdersItems::getOrderId, order.getId()));
        if (items != null) {
            for (WmsOutOrdersItems item : items) {
                item.setId(null);
                item.setOrderId(order.getId());
                item.setStatus(WarehouseDictEnum.OUTBOUND_DETAIL_CREATED.getCode());
                item.setCreateTime(now);
                itemsMapper.insert(item);
            }
        }
    }

    @Override
    public List<WmsOutOrdersItems> selectItemsByMainId(String mainId) {
        return itemsMapper.selectList(new LambdaQueryWrapper<WmsOutOrdersItems>()
                .eq(WmsOutOrdersItems::getOrderId, mainId));
    }

    @Override
    public List<WmsOutOrdersAllocation> selectAllocationsByMainId(String mainId) {
        return allocationMapper.selectList(new LambdaQueryWrapper<WmsOutOrdersAllocation>()
                .eq(WmsOutOrdersAllocation::getOrderId, mainId));
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void submitAudit(String orderId) {
        WmsOutOrders order = requireOrder(orderId);
        OutboundStateMachine.assertTransition(order.getStatus(), WarehouseDictEnum.OUTBOUND_SUBMIT_AUDIT);
        if (StringUtils.isBlank(order.getOwnerId()) || StringUtils.isBlank(order.getWarehouseId())) {
            throw new JeecgBootException("自动校验失败：货主与仓库不能为空");
        }
        order.setStatus(WarehouseDictEnum.OUTBOUND_SUBMIT_AUDIT.getCode());
        order.setUpdateTime(new Date());
        this.updateById(order);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void audit(String orderId, boolean approved, String remark) {
        WmsOutOrders order = requireOrder(orderId);
        WarehouseDictEnum target = approved ? WarehouseDictEnum.OUTBOUND_APPROVED : WarehouseDictEnum.OUTBOUND_REJECTED;
        OutboundStateMachine.assertTransition(order.getStatus(), target);
        order.setStatus(target.getCode());
        if (StringUtils.isNotBlank(remark)) {
            order.setRemark(remark);
        }
        order.setUpdateTime(new Date());
        this.updateById(order);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public List<WmsOutOrdersAllocation> allocateStockFifo(String orderId) {
        WmsOutOrders order = requireOrder(orderId);
        // 校验状态机：仅 APPROVED 或 ALLOCATED_FAILED 允许进入分配流程
        OutboundStateMachine.assertTransition(order.getStatus(), WarehouseDictEnum.OUTBOUND_ALLOCATED);

        List<WmsOutOrdersItems> items = selectItemsByMainId(orderId);
        if (items.isEmpty()) {
            throw new JeecgBootException("出库单无商品明细，无法分配库存");
        }

        List<WmsOutOrdersAllocation> createdAllocations = new ArrayList<>();
        boolean allSatisfied = true;
        Date now = new Date();

        for (WmsOutOrdersItems item : items) {
            int remaining = (item.getExpectedQuantity() == null ? 0 : item.getExpectedQuantity())
                    - (item.getAllocatedQuantity() == null ? 0 : item.getAllocatedQuantity());
            if (remaining <= 0) {
                continue;
            }
            // 使用悲观锁按 stock_in_time ASC 锁定同一仓库下该 SKU 的可售批次
            List<WmsInventory> fifoCandidates = inventoryMapper.selectFifoForUpdate(
                    item.getSkuId(), order.getWarehouseId());

            int allocatedForItem = 0;
            for (WmsInventory inv : fifoCandidates) {
                if (remaining <= 0) {
                    break;
                }
                int avail = inv.getAvailableQuantity() == null ? 0 : inv.getAvailableQuantity();
                if (avail <= 0) {
                    continue;
                }
                int take = Math.min(remaining, avail);
                inv.setAvailableQuantity(avail - take);
                inv.setAllocatedQuantity((inv.getAllocatedQuantity() == null ? 0 : inv.getAllocatedQuantity()) + take);
                inv.setUpdateTime(now);
                inventoryMapper.updateById(inv);

                // 写库存分配流水日志并失效缓存
                inventoryService.recordTransaction(inv, -take, WarehouseDictEnum.INVENTORY_ALLOCATION.getCode(),
                        order.getOrderNo(), "FIFO出库库存分配，锁定批次=" + inv.getBatchNumber());
                inventoryService.evictStockCache(inv.getWarehouseId(), inv.getProductId());

                // 写入分配明细记录
                WmsOutOrdersAllocation alloc = new WmsOutOrdersAllocation();
                alloc.setOrderId(orderId);
                alloc.setOrderItemId(item.getId());
                alloc.setSkuId(item.getSkuId());
                alloc.setLocationCode(inv.getLocationCode());
                alloc.setBatchNumber(inv.getBatchNumber());
                alloc.setContainerCode(inv.getContainerCode());
                alloc.setAllocatedQuantity(take);
                alloc.setPickedQuantity(0);
                alloc.setInventoryId(inv.getId());
                alloc.setStatus(WarehouseDictEnum.OUTBOUND_DETAIL_ALLOCATED.getCode());
                alloc.setCreateTime(now);
                alloc.setTenantId(0);
                allocationMapper.insert(alloc);
                createdAllocations.add(alloc);

                remaining -= take;
                allocatedForItem += take;
            }

            item.setAllocatedQuantity((item.getAllocatedQuantity() == null ? 0 : item.getAllocatedQuantity()) + allocatedForItem);
            if (remaining == 0) {
                item.setStatus(WarehouseDictEnum.OUTBOUND_DETAIL_ALLOCATED.getCode());
            } else {
                allSatisfied = false;
                item.setStatus(WarehouseDictEnum.OUTBOUND_DETAIL_FAILED.getCode());
            }
            item.setUpdateTime(now);
            itemsMapper.updateById(item);
        }

        if (allSatisfied) {
            order.setStatus(WarehouseDictEnum.OUTBOUND_ALLOCATED.getCode());
        } else {
            OutboundStateMachine.assertTransition(order.getStatus(), WarehouseDictEnum.OUTBOUND_FAILED);
            order.setStatus(WarehouseDictEnum.OUTBOUND_FAILED.getCode());
            order.setRemark("库存不足，已执行部分分配或挂起等待补货");
        }
        order.setUpdateTime(now);
        this.updateById(order);
        return createdAllocations;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void cancelOrder(String orderId, String reason) {
        WmsOutOrders order = requireOrder(orderId);
        OutboundStateMachine.assertTransition(order.getStatus(), WarehouseDictEnum.OUTBOUND_CANCELED);
        // 若已分配库存则释放锁定
        List<WmsOutOrdersAllocation> allocations = selectAllocationsByMainId(orderId);
        Date now = new Date();
        for (WmsOutOrdersAllocation alloc : allocations) {
            WmsInventory inv = inventoryMapper.selectById(alloc.getInventoryId());
            if (inv != null && alloc.getAllocatedQuantity() != null && alloc.getAllocatedQuantity() > 0) {
                int qty = alloc.getAllocatedQuantity();
                inv.setAvailableQuantity((inv.getAvailableQuantity() == null ? 0 : inv.getAvailableQuantity()) + qty);
                inv.setAllocatedQuantity(Math.max(0, (inv.getAllocatedQuantity() == null ? 0 : inv.getAllocatedQuantity()) - qty));
                inv.setUpdateTime(now);
                inventoryMapper.updateById(inv);
                inventoryService.recordTransaction(inv, qty, WarehouseDictEnum.INVENTORY_ADJUSTMENT.getCode(),
                        order.getOrderNo(), "出库单取消释放锁定库存");
                inventoryService.evictStockCache(inv.getWarehouseId(), inv.getProductId());
            }
        }
        order.setStatus(WarehouseDictEnum.OUTBOUND_CANCELED.getCode());
        order.setRemark(reason);
        order.setUpdateTime(now);
        this.updateById(order);
    }

    private WmsOutOrders requireOrder(String orderId) {
        WmsOutOrders order = this.getById(orderId);
        if (order == null) {
            throw new JeecgBootException("出库单不存在: " + orderId);
        }
        return order;
    }
}
