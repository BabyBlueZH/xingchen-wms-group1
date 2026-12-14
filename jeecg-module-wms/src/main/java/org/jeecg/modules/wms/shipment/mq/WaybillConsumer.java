package org.jeecg.modules.wms.shipment.mq;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.jeecg.modules.wms.config.WmsRabbitConfig;
import org.jeecg.modules.wms.outorder.entity.WmsOutOrders;
import org.jeecg.modules.wms.outorder.mapper.WmsOutOrdersMapper;
import org.jeecg.modules.wms.shipment.entity.WmsShipment;
import org.jeecg.modules.wms.shipment.mapper.WmsShipmentMapper;
import org.jeecg.modules.wms.shipment.service.MockExpressClient;
import org.jeecg.modules.wms.shipment.vo.WaybillMessage;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.stereotype.Component;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

/**
 * RabbitMQ 异步运单消费者与死信队列监听器：
 * 1. 并发消费运单请求，调用 MockExpressClient 获取运单号并回写包裹与出库单；
 * 2. 失败最多重试 3 次，仍失败则进入死信队列并记录失败原因；
 * 3. 支持按 shipmentId 人工重投死信消息。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class WaybillConsumer {

    public static final int MAX_RETRIES = 3;

    private final MockExpressClient mockExpressClient;
    private final WmsShipmentMapper shipmentMapper;
    private final WmsOutOrdersMapper outOrdersMapper;
    private final WaybillProducer waybillProducer;

    /** 死信记录内存缓存（支持查询失败原因与人工重投） */
    private final Map<String, WaybillMessage> deadLetterStore = new ConcurrentHashMap<>();

    @RabbitListener(queues = WmsRabbitConfig.WAYBILL_QUEUE, concurrency = "2-4")
    public void handleWaybillMessage(WaybillMessage message) {
        processMessage(message);
    }

    /**
     * 核心消费逻辑（独立方法便于单元测试直接验证重试与死信流转）
     */
    public boolean processMessage(WaybillMessage message) {
        try {
            MockExpressClient.WaybillResult result = mockExpressClient.applyWaybill(
                    message.getCarrierCode(), message.getOrderId(), message.isSimulateFail());

            WmsShipment shipment = shipmentMapper.selectById(message.getShipmentId());
            if (shipment != null) {
                shipment.setTrackingNo(result.trackingNo());
                shipment.setWaybillPdf(result.pdfUrl());
                shipment.setUpdateTime(new Date());
                shipmentMapper.updateById(shipment);
            }
            WmsOutOrders order = outOrdersMapper.selectById(message.getOrderId());
            if (order != null) {
                order.setCreatedWaybill("1");
                order.setUpdateTime(new Date());
                outOrdersMapper.updateById(order);
            }
            deadLetterStore.remove(message.getShipmentId());
            log.info("异步运单生成成功: shipmentId={}, trackingNo={}", message.getShipmentId(), result.trackingNo());
            return true;
        } catch (Exception ex) {
            message.setLastError(ex.getMessage());
            if (message.getRetryCount() < MAX_RETRIES) {
                message.setRetryCount(message.getRetryCount() + 1);
                log.warn("运单生成失败，准备第 {} 次重试: shipmentId={}, err={}",
                        message.getRetryCount(), message.getShipmentId(), ex.getMessage());
                waybillProducer.sendWaybillRequest(message);
            } else {
                deadLetterStore.put(message.getShipmentId(), message);
                waybillProducer.sendToDeadLetter(message);
            }
            return false;
        }
    }

    @RabbitListener(queues = WmsRabbitConfig.WAYBILL_DLQ_QUEUE)
    public void handleDeadLetter(WaybillMessage message) {
        deadLetterStore.put(message.getShipmentId(), message);
        log.error("死信队列收到运单失败消息: shipmentId={}, retryCount={}, lastError={}",
                message.getShipmentId(), message.getRetryCount(), message.getLastError());
    }

    public Collection<WaybillMessage> listDeadLetters() {
        return deadLetterStore.values();
    }

    public boolean replayDeadLetter(String shipmentId) {
        WaybillMessage msg = deadLetterStore.remove(shipmentId);
        if (msg == null) {
            return false;
        }
        msg.setRetryCount(0);
        msg.setSimulateFail(false);
        msg.setLastError(null);
        waybillProducer.sendWaybillRequest(msg);
        return true;
    }
}
