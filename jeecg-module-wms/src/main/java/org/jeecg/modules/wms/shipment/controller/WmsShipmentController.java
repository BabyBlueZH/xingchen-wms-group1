package org.jeecg.modules.wms.shipment.controller;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import lombok.RequiredArgsConstructor;
import org.apache.commons.lang3.StringUtils;
import org.jeecg.common.api.vo.Result;
import org.jeecg.modules.wms.shipment.entity.WmsShipment;
import org.jeecg.modules.wms.shipment.entity.WmsShipmentDetail;
import org.jeecg.modules.wms.shipment.mq.WaybillConsumer;
import org.jeecg.modules.wms.shipment.service.impl.WmsShipmentServiceImpl;
import org.jeecg.modules.wms.shipment.vo.WaybillMessage;
import org.springframework.web.bind.annotation.*;

import java.util.Collection;
import java.util.List;
import java.util.Map;

/**
 * 打包、异步运单与发货交接控制器：匹配前端 /shipment/wmsShipment/* 与 /shipment/waybill/*
 */
@RestController
@RequestMapping("/shipment")
@RequiredArgsConstructor
public class WmsShipmentController {

    private final WmsShipmentServiceImpl shipmentService;
    private final WaybillConsumer waybillConsumer;

    @GetMapping("/wmsShipment/list")
    public Result<IPage<WmsShipment>> list(
            @RequestParam(defaultValue = "1") Integer pageNo,
            @RequestParam(defaultValue = "10") Integer pageSize,
            @RequestParam(required = false) String waveId,
            @RequestParam(required = false) String orderId,
            @RequestParam(required = false) String status) {
        LambdaQueryWrapper<WmsShipment> wrapper = new LambdaQueryWrapper<>();
        wrapper.eq(StringUtils.isNotBlank(waveId), WmsShipment::getWaveId, waveId)
                .eq(StringUtils.isNotBlank(orderId), WmsShipment::getOrderId, orderId)
                .eq(StringUtils.isNotBlank(status), WmsShipment::getStatus, status)
                .orderByDesc(WmsShipment::getCreateTime);
        return Result.OK(shipmentService.page(new Page<>(pageNo, pageSize), wrapper));
    }

    @GetMapping("/wmsShipment/queryWmsShipmentDetailByMainId")
    public Result<List<WmsShipmentDetail>> queryDetails(@RequestParam String id) {
        return Result.OK(shipmentService.listDetailsByMainId(id));
    }

    @PostMapping("/wmsShipment/createShipment")
    public Result<Map<String, Object>> createShipment(@RequestBody Map<String, Object> body) {
        String orderId = String.valueOf(body.get("orderId"));
        double actualWeight = Double.parseDouble(String.valueOf(body.getOrDefault("actualWeight", "1.0")));
        double expectedWeight = Double.parseDouble(String.valueOf(body.getOrDefault("expectedWeight", "1.0")));
        String packerId = String.valueOf(body.getOrDefault("packerId", "packer"));
        boolean forceAccept = Boolean.parseBoolean(String.valueOf(body.getOrDefault("forceAccept", "false")));
        return Result.OK(shipmentService.packAndWeighOrder(orderId, actualWeight, expectedWeight, packerId, forceAccept));
    }

    @GetMapping("/waybill/send")
    public Result<WmsShipment> send(@RequestParam String shipmentId,
                                    @RequestParam(defaultValue = "shipper") String shipperId) {
        return Result.OK(shipmentService.confirmShipmentHandover(shipmentId, shipperId));
    }

    @GetMapping("/waybill/printWaybill")
    public Result<String> printWaybill(@RequestParam String shipmentId) {
        WmsShipment shipment = shipmentService.getById(shipmentId);
        if (shipment == null || StringUtils.isBlank(shipment.getWaybillPdf())) {
            return Result.error("运单尚未生成或包裹不存在");
        }
        return Result.OK(shipment.getWaybillPdf());
    }

    @GetMapping("/waybill/deadLetters")
    public Result<Collection<WaybillMessage>> deadLetters() {
        return Result.OK(waybillConsumer.listDeadLetters());
    }

    @PostMapping("/waybill/replayDeadLetter")
    public Result<String> replayDeadLetter(@RequestParam String shipmentId) {
        boolean ok = waybillConsumer.replayDeadLetter(shipmentId);
        return ok ? Result.OK("死信消息已重新投递") : Result.error("未找到对应的死信记录");
    }
}
