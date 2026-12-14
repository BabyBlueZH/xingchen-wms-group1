package org.jeecg.modules.wms.shipment.vo;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serializable;

/**
 * RabbitMQ 异步运单消息体
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class WaybillMessage implements Serializable {
    private static final long serialVersionUID = 1L;
    private String shipmentId;
    private String orderId;
    private String carrierCode;
    private int retryCount;
    private boolean simulateFail;
    private String lastError;
}
