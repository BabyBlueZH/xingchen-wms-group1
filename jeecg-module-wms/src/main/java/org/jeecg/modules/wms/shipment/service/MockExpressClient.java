package org.jeecg.modules.wms.shipment.service;

import org.apache.commons.lang3.StringUtils;
import org.springframework.stereotype.Component;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Mock 快递面单接口客户端（按任务书要求模拟第三方快递接口返回运单号与 PDF 地址）
 */
@Component
public class MockExpressClient {

    public record WaybillResult(String trackingNo, String pdfUrl) {
    }

    public WaybillResult applyWaybill(String carrierCode, String orderId, boolean simulateFail) {
        if (simulateFail) {
            throw new IllegalStateException("Mock快递接口超时（503 Service Unavailable），触发异步重试");
        }
        String prefix = StringUtils.defaultIfBlank(carrierCode, "SF").toUpperCase();
        String ts = new SimpleDateFormat("yyMMddHHmmss").format(new Date());
        int rand = ThreadLocalRandom.current().nextInt(1000, 9999);
        String trackingNo = prefix + ts + rand;
        String pdfUrl = "/waybill/mock/" + trackingNo + ".pdf";
        return new WaybillResult(trackingNo, pdfUrl);
    }
}
