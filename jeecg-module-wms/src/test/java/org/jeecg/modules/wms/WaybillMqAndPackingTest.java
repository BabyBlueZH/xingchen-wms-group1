package org.jeecg.modules.wms;

import org.jeecg.common.exception.JeecgBootException;
import org.jeecg.modules.wms.config.WarehouseDictEnum;
import org.jeecg.modules.wms.inventory.mapper.WmsInventoryMapper;
import org.jeecg.modules.wms.inventory.service.IWmsInventoryService;
import org.jeecg.modules.wms.outorder.entity.WmsOutOrders;
import org.jeecg.modules.wms.outorder.mapper.WmsOutOrdersAllocationMapper;
import org.jeecg.modules.wms.outorder.mapper.WmsOutOrdersMapper;
import org.jeecg.modules.wms.shipment.entity.WmsShipment;
import org.jeecg.modules.wms.shipment.mapper.WmsShipmentDetailMapper;
import org.jeecg.modules.wms.shipment.mapper.WmsShipmentMapper;
import org.jeecg.modules.wms.shipment.mq.WaybillConsumer;
import org.jeecg.modules.wms.shipment.mq.WaybillProducer;
import org.jeecg.modules.wms.shipment.service.MockExpressClient;
import org.jeecg.modules.wms.shipment.service.impl.WmsShipmentServiceImpl;
import org.jeecg.modules.wms.shipment.vo.WaybillMessage;
import org.jeecg.modules.wms.wave.mapper.WmsWaveMasterMapper;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class WaybillMqAndPackingTest {

    @Mock
    private WmsShipmentMapper shipmentMapper;
    @Mock
    private WmsShipmentDetailMapper detailMapper;
    @Mock
    private WmsOutOrdersMapper outOrdersMapper;
    @Mock
    private WmsOutOrdersAllocationMapper allocationMapper;
    @Mock
    private WmsWaveMasterMapper waveMasterMapper;
    @Mock
    private WmsInventoryMapper inventoryMapper;
    @Mock
    private IWmsInventoryService inventoryService;
    @Mock
    private WaybillProducer waybillProducer;

    @Test
    @DisplayName("打包称重校验：实测重量偏差超过 10% 触发超阈值告警拦截")
    void weightAlertBlockedWhenExceedsThreshold() {
        WmsShipmentServiceImpl service = new WmsShipmentServiceImpl(
                detailMapper, outOrdersMapper, allocationMapper, waveMasterMapper,
                inventoryMapper, inventoryService, waybillProducer);
        WmsOutOrders order = new WmsOutOrders();
        order.setId("ORD-PACK-1");
        order.setStatus(WarehouseDictEnum.OUTBOUND_PICKED.getCode());
        when(outOrdersMapper.selectById("ORD-PACK-1")).thenReturn(order);

        JeecgBootException ex = assertThrows(JeecgBootException.class,
                () -> service.packAndWeighOrder("ORD-PACK-1", 12.5, 10.0, "zhouzihao", false));
        assertTrue(ex.getMessage().contains("超阈值告警"));
    }

    @Test
    @DisplayName("RabbitMQ 异步运单：成功回写运单号；失败重试 3 次后转入死信队列并支持人工重投")
    void waybillRetryAndDeadLetterReplay() {
        MockExpressClient client = new MockExpressClient();
        WaybillConsumer consumer = new WaybillConsumer(client, shipmentMapper, outOrdersMapper, waybillProducer);

        // 1. 正常消费回写运单号
        WmsShipment shipment = new WmsShipment();
        shipment.setId("SHP-1");
        WmsOutOrders order = new WmsOutOrders();
        order.setId("ORD-1");
        when(shipmentMapper.selectById("SHP-1")).thenReturn(shipment);
        when(outOrdersMapper.selectById("ORD-1")).thenReturn(order);

        WaybillMessage okMsg = new WaybillMessage("SHP-1", "ORD-1", "SF", 0, false, null);
        assertTrue(consumer.processMessage(okMsg));
        assertNotNull(shipment.getTrackingNo());
        assertTrue(shipment.getTrackingNo().startsWith("SF"));
        assertEquals("1", order.getCreatedWaybill());

        // 2. 模拟失败：前 3 次进入重试，第 4 次转入死信队列
        WaybillMessage failMsg = new WaybillMessage("SHP-FAIL", "ORD-2", "JD", 0, true, null);
        for (int i = 0; i < WaybillConsumer.MAX_RETRIES; i++) {
            assertFalse(consumer.processMessage(failMsg));
        }
        verify(waybillProducer, times(3)).sendWaybillRequest(failMsg);

        // 达到最大重试次数后进入死信队列
        assertFalse(consumer.processMessage(failMsg));
        verify(waybillProducer, times(1)).sendToDeadLetter(failMsg);
        assertEquals(1, consumer.listDeadLetters().size());

        // 3. 人工重投死信
        assertTrue(consumer.replayDeadLetter("SHP-FAIL"));
        assertEquals(0, consumer.listDeadLetters().size());
    }
}
