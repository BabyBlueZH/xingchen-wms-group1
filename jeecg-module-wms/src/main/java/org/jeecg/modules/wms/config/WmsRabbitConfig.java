package org.jeecg.modules.wms.config;

import org.springframework.amqp.core.*;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * 星辰WMS RabbitMQ 异步运单与死信队列配置
 */
@Configuration
public class WmsRabbitConfig {

    public static final String WAYBILL_EXCHANGE = "wms.waybill.exchange";
    public static final String WAYBILL_QUEUE = "wms.waybill.queue";
    public static final String WAYBILL_ROUTING_KEY = "wms.waybill.create";

    public static final String WAYBILL_DLX_EXCHANGE = "wms.waybill.dlx.exchange";
    public static final String WAYBILL_DLQ_QUEUE = "wms.waybill.dlq.queue";
    public static final String WAYBILL_DLQ_ROUTING_KEY = "wms.waybill.dead";

    @Bean
    public DirectExchange waybillExchange() {
        return ExchangeBuilder.directExchange(WAYBILL_EXCHANGE).durable(true).build();
    }

    @Bean
    public Queue waybillQueue() {
        return QueueBuilder.durable(WAYBILL_QUEUE)
                .withArgument("x-dead-letter-exchange", WAYBILL_DLX_EXCHANGE)
                .withArgument("x-dead-letter-routing-key", WAYBILL_DLQ_ROUTING_KEY)
                .build();
    }

    @Bean
    public Binding waybillBinding(Queue waybillQueue, DirectExchange waybillExchange) {
        return BindingBuilder.bind(waybillQueue).to(waybillExchange).with(WAYBILL_ROUTING_KEY);
    }

    @Bean
    public DirectExchange waybillDlxExchange() {
        return ExchangeBuilder.directExchange(WAYBILL_DLX_EXCHANGE).durable(true).build();
    }

    @Bean
    public Queue waybillDlqQueue() {
        return QueueBuilder.durable(WAYBILL_DLQ_QUEUE).build();
    }

    @Bean
    public Binding waybillDlqBinding(Queue waybillDlqQueue, DirectExchange waybillDlxExchange) {
        return BindingBuilder.bind(waybillDlqQueue).to(waybillDlxExchange).with(WAYBILL_DLQ_ROUTING_KEY);
    }
}
