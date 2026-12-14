package org.jeecg.modules.wms.outorder.controller;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import lombok.RequiredArgsConstructor;
import org.apache.commons.lang3.StringUtils;
import org.jeecg.common.api.vo.Result;
import org.jeecg.modules.wms.outorder.entity.WmsOutOrders;
import org.jeecg.modules.wms.outorder.entity.WmsOutOrdersAllocation;
import org.jeecg.modules.wms.outorder.entity.WmsOutOrdersItems;
import org.jeecg.modules.wms.outorder.service.IWmsOutOrdersService;
import org.jeecg.modules.wms.outorder.vo.WmsOutOrdersPage;
import org.springframework.beans.BeanUtils;
import org.springframework.web.bind.annotation.*;

import java.util.Arrays;
import java.util.List;
import java.util.Map;

/**
 * 出库单控制器：匹配前端 /outorder/wmsOutOrders/*
 */
@RestController
@RequestMapping("/outorder/wmsOutOrders")
@RequiredArgsConstructor
public class WmsOutOrdersController {

    private final IWmsOutOrdersService outOrdersService;

    @GetMapping("/list")
    public Result<IPage<WmsOutOrders>> queryPageList(
            @RequestParam(defaultValue = "1") Integer pageNo,
            @RequestParam(defaultValue = "10") Integer pageSize,
            @RequestParam(required = false) String orderNo,
            @RequestParam(required = false) String ownerId,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String waveId) {
        LambdaQueryWrapper<WmsOutOrders> wrapper = new LambdaQueryWrapper<>();
        wrapper.like(StringUtils.isNotBlank(orderNo), WmsOutOrders::getOrderNo, orderNo)
                .eq(StringUtils.isNotBlank(ownerId), WmsOutOrders::getOwnerId, ownerId)
                .eq(StringUtils.isNotBlank(status), WmsOutOrders::getStatus, status)
                .eq(StringUtils.isNotBlank(waveId), WmsOutOrders::getWaveId, waveId)
                .orderByDesc(WmsOutOrders::getCreateTime);
        return Result.OK(outOrdersService.page(new Page<>(pageNo, pageSize), wrapper));
    }

    @PostMapping("/add")
    public Result<String> add(@RequestBody WmsOutOrdersPage page) {
        WmsOutOrders order = new WmsOutOrders();
        BeanUtils.copyProperties(page, order);
        outOrdersService.saveMain(order, page.getWmsOutOrdersItemsList());
        return Result.OK("新增出库单成功");
    }

    @RequestMapping(value = "/edit", method = {RequestMethod.PUT, RequestMethod.POST})
    public Result<String> edit(@RequestBody WmsOutOrdersPage page) {
        WmsOutOrders order = new WmsOutOrders();
        BeanUtils.copyProperties(page, order);
        outOrdersService.updateMain(order, page.getWmsOutOrdersItemsList());
        return Result.OK("编辑出库单成功");
    }

    @GetMapping("/queryWmsOutOrdersItemsByMainId")
    public Result<List<WmsOutOrdersItems>> queryItemsByMainId(@RequestParam String id) {
        return Result.OK(outOrdersService.selectItemsByMainId(id));
    }

    @GetMapping("/queryWmsOutOrdersAllocationByMainId")
    public Result<List<WmsOutOrdersAllocation>> queryAllocationsByMainId(@RequestParam String id) {
        return Result.OK(outOrdersService.selectAllocationsByMainId(id));
    }

    @PostMapping("/submitAudit")
    public Result<String> submitAudit(@RequestParam String id) {
        outOrdersService.submitAudit(id);
        return Result.OK("提交审核成功");
    }

    @PostMapping("/audit")
    public Result<String> audit(@RequestBody Map<String, Object> body) {
        String id = String.valueOf(body.get("id"));
        boolean approved = Boolean.parseBoolean(String.valueOf(body.getOrDefault("approved", "true")));
        String remark = body.get("remark") == null ? null : String.valueOf(body.get("remark"));
        outOrdersService.audit(id, approved, remark);
        return Result.OK(approved ? "审核通过" : "审核驳回");
    }

    @PostMapping("/allocateStock")
    public Result<List<WmsOutOrdersAllocation>> allocateStock(@RequestParam String id) {
        return Result.OK(outOrdersService.allocateStockFifo(id));
    }

    @PostMapping("/cancel")
    public Result<String> cancel(@RequestParam String id,
                                 @RequestParam(defaultValue = "人工取消") String reason) {
        outOrdersService.cancelOrder(id, reason);
        return Result.OK("出库单已取消");
    }

    @DeleteMapping("/delete")
    public Result<String> delete(@RequestParam String id) {
        outOrdersService.removeById(id);
        return Result.OK("删除成功");
    }

    @DeleteMapping("/deleteBatch")
    public Result<String> deleteBatch(@RequestParam String ids) {
        outOrdersService.removeByIds(Arrays.asList(ids.split(",")));
        return Result.OK("批量删除成功");
    }
}
