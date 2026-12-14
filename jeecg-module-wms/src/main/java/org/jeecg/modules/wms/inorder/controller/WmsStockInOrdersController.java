package org.jeecg.modules.wms.inorder.controller;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import lombok.RequiredArgsConstructor;
import org.apache.commons.lang3.StringUtils;
import org.jeecg.common.api.vo.Result;
import org.jeecg.modules.wms.inorder.entity.WmsStockInOrderItems;
import org.jeecg.modules.wms.inorder.entity.WmsStockInOrders;
import org.jeecg.modules.wms.inorder.service.IWmsStockInOrdersService;
import org.jeecg.modules.wms.inorder.vo.WmsStockInOrdersPage;
import org.springframework.beans.BeanUtils;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.*;

import java.util.Arrays;
import java.util.Date;
import java.util.List;
import java.util.Map;

/**
 * 入库单管理控制器：匹配前端 /inorder/wmsStockInOrders/*
 */
@RestController
@RequestMapping("/inorder/wmsStockInOrders")
@RequiredArgsConstructor
public class WmsStockInOrdersController {

    private final IWmsStockInOrdersService stockInOrdersService;

    @GetMapping("/list")
    public Result<IPage<WmsStockInOrders>> queryPageList(
            @RequestParam(defaultValue = "1") Integer pageNo,
            @RequestParam(defaultValue = "10") Integer pageSize,
            @RequestParam(required = false) String orderNumber,
            @RequestParam(required = false) String ownerId,
            @RequestParam(required = false) String status) {
        LambdaQueryWrapper<WmsStockInOrders> wrapper = new LambdaQueryWrapper<>();
        wrapper.like(StringUtils.isNotBlank(orderNumber), WmsStockInOrders::getOrderNumber, orderNumber)
                .eq(StringUtils.isNotBlank(ownerId), WmsStockInOrders::getOwnerId, ownerId)
                .eq(StringUtils.isNotBlank(status), WmsStockInOrders::getStatus, status)
                .orderByDesc(WmsStockInOrders::getCreateTime);
        return Result.OK(stockInOrdersService.page(new Page<>(pageNo, pageSize), wrapper));
    }

    @PostMapping("/add")
    public Result<String> add(@RequestBody WmsStockInOrdersPage page) {
        WmsStockInOrders order = new WmsStockInOrders();
        BeanUtils.copyProperties(page, order);
        stockInOrdersService.saveMain(order, page.getWmsStockInOrderItemsList());
        return Result.OK("新增入库单成功");
    }

    @RequestMapping(value = "/edit", method = {RequestMethod.PUT, RequestMethod.POST})
    public Result<String> edit(@RequestBody WmsStockInOrdersPage page) {
        WmsStockInOrders order = new WmsStockInOrders();
        BeanUtils.copyProperties(page, order);
        stockInOrdersService.updateMain(order, page.getWmsStockInOrderItemsList());
        return Result.OK("编辑入库单成功");
    }

    @GetMapping("/queryWmsStockInOrderItemsByMainId")
    public Result<List<WmsStockInOrderItems>> queryItemsByMainId(@RequestParam String id) {
        return Result.OK(stockInOrdersService.selectItemsByMainId(id));
    }

    @PostMapping("/submitAudit")
    public Result<String> submitAudit(@RequestParam String id) {
        stockInOrdersService.submitAudit(id);
        return Result.OK("提交审核成功");
    }

    @PostMapping("/audit")
    public Result<String> audit(@RequestBody Map<String, Object> body) {
        String id = String.valueOf(body.get("id"));
        boolean approved = Boolean.parseBoolean(String.valueOf(body.getOrDefault("approved", "true")));
        String remark = body.get("remark") == null ? null : String.valueOf(body.get("remark"));
        stockInOrdersService.audit(id, approved, remark);
        return Result.OK(approved ? "审核通过" : "已驳回");
    }

    @PostMapping("/receive")
    public Result<String> receive(@RequestParam String orderId,
                                  @RequestParam String itemId,
                                  @RequestParam int receivedQty,
                                  @RequestParam(defaultValue = "0") int defectiveQty) {
        stockInOrdersService.receiveItem(orderId, itemId, receivedQty, defectiveQty);
        return Result.OK("收货采集成功");
    }

    @PostMapping("/putaway")
    public Result<String> putaway(@RequestParam String orderId,
                                  @RequestParam String itemId,
                                  @RequestParam String locationCode,
                                  @RequestParam String batchNumber,
                                  @RequestParam int shelvedQty,
                                  @RequestParam(required = false) @DateTimeFormat(pattern = "yyyy-MM-dd") Date expiryDate) {
        stockInOrdersService.putawayItem(orderId, itemId, locationCode, batchNumber, shelvedQty, expiryDate);
        return Result.OK("上架入库成功");
    }

    @DeleteMapping("/delete")
    public Result<String> delete(@RequestParam String id) {
        stockInOrdersService.removeById(id);
        return Result.OK("删除成功");
    }

    @DeleteMapping("/deleteBatch")
    public Result<String> deleteBatch(@RequestParam String ids) {
        stockInOrdersService.removeByIds(Arrays.asList(ids.split(",")));
        return Result.OK("批量删除成功");
    }
}
