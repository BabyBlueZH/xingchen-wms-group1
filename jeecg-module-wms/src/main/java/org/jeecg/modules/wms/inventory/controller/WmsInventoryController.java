package org.jeecg.modules.wms.inventory.controller;

import com.baomidou.mybatisplus.core.metadata.IPage;
import lombok.RequiredArgsConstructor;
import org.jeecg.common.api.vo.Result;
import org.jeecg.modules.wms.inventory.entity.WmsInventory;
import org.jeecg.modules.wms.inventory.entity.WmsInventoryTrans;
import org.jeecg.modules.wms.inventory.service.IWmsInventoryService;
import org.springframework.web.bind.annotation.*;

import java.util.Arrays;
import java.util.Date;
import java.util.List;
import java.util.Map;

/**
 * 库存管理控制器：匹配前端 /inventory/wmsInventory/* 接口 + 追溯/预警/缓存查询
 */
@RestController
@RequestMapping("/inventory/wmsInventory")
@RequiredArgsConstructor
public class WmsInventoryController {

    private final IWmsInventoryService inventoryService;

    @GetMapping("/list")
    public Result<IPage<WmsInventory>> queryPageList(
            @RequestParam(defaultValue = "1") Integer pageNo,
            @RequestParam(defaultValue = "10") Integer pageSize,
            @RequestParam(required = false) String ownerId,
            @RequestParam(required = false) String warehouseId,
            @RequestParam(required = false) String productId,
            @RequestParam(required = false) String locationCode,
            @RequestParam(required = false) String batchNumber) {
        return Result.OK(inventoryService.queryInventoryPage(
                pageNo, pageSize, ownerId, warehouseId, productId, locationCode, batchNumber));
    }

    @PostMapping("/add")
    public Result<String> add(@RequestBody WmsInventory inventory) {
        if (inventory.getStockInTime() == null) {
            inventory.setStockInTime(new Date());
        }
        if (inventory.getAllocatedQuantity() == null) {
            inventory.setAllocatedQuantity(0);
        }
        if (inventory.getAvailableQuantity() == null) {
            inventory.setAvailableQuantity(inventory.getStockQuantity());
        }
        inventoryService.save(inventory);
        inventoryService.evictStockCache(inventory.getWarehouseId(), inventory.getProductId());
        return Result.OK("新增库存成功");
    }

    @RequestMapping(value = "/edit", method = {RequestMethod.PUT, RequestMethod.POST})
    public Result<String> edit(@RequestBody WmsInventory inventory) {
        inventory.setUpdateTime(new Date());
        inventoryService.updateById(inventory);
        inventoryService.evictStockCache(inventory.getWarehouseId(), inventory.getProductId());
        return Result.OK("编辑库存成功");
    }

    @DeleteMapping("/delete")
    public Result<String> delete(@RequestParam String id) {
        inventoryService.removeById(id);
        return Result.OK("删除库存成功");
    }

    @DeleteMapping("/deleteBatch")
    public Result<String> deleteBatch(@RequestParam String ids) {
        inventoryService.removeByIds(Arrays.asList(ids.split(",")));
        return Result.OK("批量删除库存成功");
    }

    @GetMapping("/availableStock")
    public Result<Integer> availableStock(@RequestParam String warehouseId,
                                          @RequestParam String productId) {
        return Result.OK(inventoryService.getAvailableStockWithCache(warehouseId, productId));
    }

    @GetMapping("/traceForward")
    public Result<List<WmsInventoryTrans>> traceForward(@RequestParam String batchNumber) {
        return Result.OK(inventoryService.traceForwardByBatch(batchNumber));
    }

    @GetMapping("/traceBackward")
    public Result<List<WmsInventoryTrans>> traceBackward(@RequestParam String locationCode) {
        return Result.OK(inventoryService.traceBackwardByLocation(locationCode));
    }

    @GetMapping("/warnings")
    public Result<Map<String, Object>> warnings(
            @RequestParam(defaultValue = "20") Integer safetyThreshold,
            @RequestParam(defaultValue = "30") Integer expireDays) {
        return Result.OK(inventoryService.queryInventoryWarnings(safetyThreshold, expireDays));
    }
}
