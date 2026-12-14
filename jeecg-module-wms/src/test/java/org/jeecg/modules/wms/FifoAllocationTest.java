package org.jeecg.modules.wms;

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
import org.jeecg.modules.wms.outorder.service.impl.WmsOutOrdersServiceImpl;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.Date;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class FifoAllocationTest {

    @Mock
    private WmsOutOrdersMapper outOrdersMapper;
    @Mock
    private WmsOutOrdersItemsMapper itemsMapper;
    @Mock
    private WmsOutOrdersAllocationMapper allocationMapper;
    @Mock
    private WmsInventoryMapper inventoryMapper;
    @Mock
    private IWmsInventoryService inventoryService;

    private WmsOutOrdersServiceImpl service;

    @BeforeEach
    void setUp() {
        service = new WmsOutOrdersServiceImpl(itemsMapper, allocationMapper, inventoryMapper, inventoryService);
        ReflectionTestUtils.setField(service, "baseMapper", outOrdersMapper);
    }

    @Test
    @DisplayName("FIFO 先进先出分配：跨两批次先后扣减并生成明细与库存流水")
    void allocateFifoAcrossTwoBatches() {
        WmsOutOrders order = new WmsOutOrders();
        order.setId("ORD-1");
        order.setOrderNo("OUT20261214001");
        order.setWarehouseId("WH-1");
        order.setStatus(WarehouseDictEnum.OUTBOUND_APPROVED.getCode());

        WmsOutOrdersItems item = new WmsOutOrdersItems();
        item.setId("ITEM-1");
        item.setOrderId("ORD-1");
        item.setSkuId("SKU-001");
        item.setExpectedQuantity(15);
        item.setAllocatedQuantity(0);

        WmsInventory batch1 = new WmsInventory();
        batch1.setId("INV-1");
        batch1.setWarehouseId("WH-1");
        batch1.setProductId("SKU-001");
        batch1.setLocationCode("A01-01-01");
        batch1.setBatchNumber("B20261201");
        batch1.setStockQuantity(10);
        batch1.setAvailableQuantity(10);
        batch1.setAllocatedQuantity(0);
        batch1.setStockInTime(new Date(1000L));

        WmsInventory batch2 = new WmsInventory();
        batch2.setId("INV-2");
        batch2.setWarehouseId("WH-1");
        batch2.setProductId("SKU-001");
        batch2.setLocationCode("A01-02-01");
        batch2.setBatchNumber("B20261205");
        batch2.setStockQuantity(20);
        batch2.setAvailableQuantity(20);
        batch2.setAllocatedQuantity(0);
        batch2.setStockInTime(new Date(2000L));

        when(outOrdersMapper.selectById("ORD-1")).thenReturn(order);
        when(itemsMapper.selectList(any())).thenReturn(List.of(item));
        when(inventoryMapper.selectFifoForUpdate("SKU-001", "WH-1")).thenReturn(List.of(batch1, batch2));

        List<WmsOutOrdersAllocation> allocs = service.allocateStockFifo("ORD-1");

        assertEquals(2, allocs.size());
        assertEquals("B20261201", allocs.get(0).getBatchNumber());
        assertEquals(10, allocs.get(0).getAllocatedQuantity());
        assertEquals("B20261205", allocs.get(1).getBatchNumber());
        assertEquals(5, allocs.get(1).getAllocatedQuantity());

        assertEquals(0, batch1.getAvailableQuantity());
        assertEquals(10, batch1.getAllocatedQuantity());
        assertEquals(15, batch2.getAvailableQuantity());
        assertEquals(5, batch2.getAllocatedQuantity());
        assertEquals(WarehouseDictEnum.OUTBOUND_ALLOCATED.getCode(), order.getStatus());

        verify(inventoryService, times(2)).recordTransaction(any(), anyInt(), anyString(), anyString(), anyString());
        verify(inventoryService, times(2)).evictStockCache("WH-1", "SKU-001");
    }

    @Test
    @DisplayName("FIFO 分配库存不足：不产生负库存并将出库单置为 ALLOCATED_FAILED")
    void allocateFifoInsufficientStock() {
        WmsOutOrders order = new WmsOutOrders();
        order.setId("ORD-2");
        order.setOrderNo("OUT20261214002");
        order.setWarehouseId("WH-1");
        order.setStatus(WarehouseDictEnum.OUTBOUND_APPROVED.getCode());

        WmsOutOrdersItems item = new WmsOutOrdersItems();
        item.setId("ITEM-2");
        item.setOrderId("ORD-2");
        item.setSkuId("SKU-002");
        item.setExpectedQuantity(30);
        item.setAllocatedQuantity(0);

        WmsInventory onlyBatch = new WmsInventory();
        onlyBatch.setId("INV-3");
        onlyBatch.setWarehouseId("WH-1");
        onlyBatch.setProductId("SKU-002");
        onlyBatch.setLocationCode("A02-01-01");
        onlyBatch.setBatchNumber("B20261202");
        onlyBatch.setStockQuantity(8);
        onlyBatch.setAvailableQuantity(8);
        onlyBatch.setAllocatedQuantity(0);

        when(outOrdersMapper.selectById("ORD-2")).thenReturn(order);
        when(itemsMapper.selectList(any())).thenReturn(List.of(item));
        when(inventoryMapper.selectFifoForUpdate("SKU-002", "WH-1")).thenReturn(List.of(onlyBatch));

        List<WmsOutOrdersAllocation> allocs = service.allocateStockFifo("ORD-2");

        assertEquals(1, allocs.size());
        assertEquals(8, allocs.get(0).getAllocatedQuantity());
        assertEquals(0, onlyBatch.getAvailableQuantity());
        assertEquals(WarehouseDictEnum.OUTBOUND_FAILED.getCode(), order.getStatus());
    }
}
