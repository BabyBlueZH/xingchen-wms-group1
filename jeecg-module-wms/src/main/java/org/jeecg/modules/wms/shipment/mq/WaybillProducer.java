package org.jeecg.modules.wms.shipment.mq;

import lombok.extern.slf4j.Slf4j;
import org.jeecg.modules.wms.config.WmsRabbitConfig;
import org.jeecg.modules.wms.shipment.vo.WaybillMessage;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

/**
 * RabbitMQ 异步运单生产者
 */
@Slf4j
@Component
public class WaybillProducer {

    private final RabbitTemplate rabbitTemplate;

    @Autowired
    public WaybillProducer(@Autowired(required = false) RabbitTemplate rabbitTemplate) {
        this.rabbitTemplate = rabbitTemplate;
    }

    public void sendWaybillRequest(WaybillMessage message) {
        if (rabbitTemplate == null) {
            log.warn("RabbitTemplate未注入，跳过MQ发送: shipmentId={}", message.getShipmentId());
            return;
        }
        rabbitTemplate.convertAndSend(
                WmsRabbitConfig.WAYBILL_EXCHANGE,
                WmsRabbitConfig.WAYBILL_ROUTING_KEY,
                message);
        log.info("已投递异步运单消息: shipmentId={}, orderId={}, retryCount={}",
                message.getShipmentId(), message.getOrderId(), message.getRetryCount());
    }

    public void sendToDeadLetter(WaybillMessage message) {
        if (rabbitTemplate == null) {
            return;
        }
        rabbitTemplate.convertAndSend(
                WmsRabbitConfig.WAYBILL_DLX_EXCHANGE,
                WmsRabbitConfig.WAYBILL_DLQ_ROUTING_KEY,
                message);
        log.warn("运单消息达到最大重试次数，已转入死信队列: shipmentId={}, reason={}",
                message.getShipmentId(), message.getLastError());
    }
}
