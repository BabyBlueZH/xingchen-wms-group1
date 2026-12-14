package org.jeecg.modules.wms.base.controller;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import lombok.RequiredArgsConstructor;
import org.apache.commons.lang3.StringUtils;
import org.jeecg.common.api.vo.Result;
import org.jeecg.modules.wms.base.entity.WmsCargoOwners;
import org.jeecg.modules.wms.base.entity.WmsProducts;
import org.jeecg.modules.wms.base.entity.WmsStorageLocations;
import org.jeecg.modules.wms.base.entity.WmsWarehouses;
import org.jeecg.modules.wms.base.mapper.WmsCargoOwnersMapper;
import org.jeecg.modules.wms.base.mapper.WmsProductsMapper;
import org.jeecg.modules.wms.base.mapper.WmsStorageLocationsMapper;
import org.jeecg.modules.wms.base.mapper.WmsWarehousesMapper;
import org.springframework.web.bind.annotation.*;

import java.util.Date;
import java.util.HashMap;
import java.util.Map;

/**
 * 基础资料管理控制器：货主统计、商品资料、仓库与库位 CRUD
 */
@RestController
@RequestMapping("/base")
@RequiredArgsConstructor
public class WmsBaseController {

    private final WmsCargoOwnersMapper cargoOwnersMapper;
    private final WmsProductsMapper productsMapper;
    private final WmsWarehousesMapper warehousesMapper;
    private final WmsStorageLocationsMapper storageLocationsMapper;

    /**
     * 货主统计接口（任务书 D2 拓展要求）
     */
    @GetMapping("/wmsCargoOwners/stats")
    public Result<Map<String, Object>> ownerStats(@RequestParam(required = false) String ownerId) {
        Map<String, Object> stats = new HashMap<>();
        long totalOwners = cargoOwnersMapper.selectCount(null);
        long activeOwners = cargoOwnersMapper.selectCount(
                new LambdaQueryWrapper<WmsCargoOwners>().eq(WmsCargoOwners::getStatus, "ACTIVE"));
        LambdaQueryWrapper<WmsProducts> prodWrapper = new LambdaQueryWrapper<>();
        if (StringUtils.isNotBlank(ownerId)) {
            prodWrapper.eq(WmsProducts::getOwnerId, ownerId);
        }
        long skuCount = productsMapper.selectCount(prodWrapper);
        stats.put("totalOwners", totalOwners);
        stats.put("activeOwners", activeOwners);
        stats.put("skuCount", skuCount);
        stats.put("warehouseCount", warehousesMapper.selectCount(null));
        stats.put("locationCount", storageLocationsMapper.selectCount(null));
        return Result.OK(stats);
    }

    @GetMapping("/wmsWarehouses/list")
    public Result<IPage<WmsWarehouses>> listWarehouses(
            @RequestParam(defaultValue = "1") Integer pageNo,
            @RequestParam(defaultValue = "10") Integer pageSize,
            @RequestParam(required = false) String warehouseCode,
            @RequestParam(required = false) String warehouseName) {
        LambdaQueryWrapper<WmsWarehouses> wrapper = new LambdaQueryWrapper<>();
        wrapper.like(StringUtils.isNotBlank(warehouseCode), WmsWarehouses::getWarehouseCode, warehouseCode)
                .like(StringUtils.isNotBlank(warehouseName), WmsWarehouses::getWarehouseName, warehouseName)
                .orderByDesc(WmsWarehouses::getCreateTime);
        return Result.OK(warehousesMapper.selectPage(new Page<>(pageNo, pageSize), wrapper));
    }

    @PostMapping("/wmsWarehouses/add")
    public Result<String> addWarehouse(@RequestBody WmsWarehouses warehouse) {
        warehouse.setCreateTime(new Date());
        if (StringUtils.isBlank(warehouse.getStatus())) {
            warehouse.setStatus("ACTIVE");
        }
        warehousesMapper.insert(warehouse);
        return Result.OK("新增仓库成功");
    }

    @RequestMapping(value = "/wmsWarehouses/edit", method = {RequestMethod.PUT, RequestMethod.POST})
    public Result<String> editWarehouse(@RequestBody WmsWarehouses warehouse) {
        warehouse.setUpdateTime(new Date());
        warehousesMapper.updateById(warehouse);
        return Result.OK("修改仓库成功");
    }

    @DeleteMapping("/wmsWarehouses/delete")
    public Result<String> deleteWarehouse(@RequestParam String id) {
        warehousesMapper.deleteById(id);
        return Result.OK("删除仓库成功");
    }

    @GetMapping("/wmsStorageLocations/list")
    public Result<IPage<WmsStorageLocations>> listLocations(
            @RequestParam(defaultValue = "1") Integer pageNo,
            @RequestParam(defaultValue = "10") Integer pageSize,
            @RequestParam(required = false) String warehouseId,
            @RequestParam(required = false) String locationCode,
            @RequestParam(required = false) String locationAisle) {
        LambdaQueryWrapper<WmsStorageLocations> wrapper = new LambdaQueryWrapper<>();
        wrapper.eq(StringUtils.isNotBlank(warehouseId), WmsStorageLocations::getWarehouseId, warehouseId)
                .like(StringUtils.isNotBlank(locationCode), WmsStorageLocations::getLocationCode, locationCode)
                .eq(StringUtils.isNotBlank(locationAisle), WmsStorageLocations::getLocationAisle, locationAisle)
                .orderByAsc(WmsStorageLocations::getLocationCode);
        return Result.OK(storageLocationsMapper.selectPage(new Page<>(pageNo, pageSize), wrapper));
    }

    @PostMapping("/wmsStorageLocations/add")
    public Result<String> addLocation(@RequestBody WmsStorageLocations location) {
        location.setCreateTime(new Date());
        if (StringUtils.isBlank(location.getStatus())) {
            location.setStatus("ACTIVE");
        }
        storageLocationsMapper.insert(location);
        return Result.OK("新增库位成功");
    }

    @RequestMapping(value = "/wmsStorageLocations/edit", method = {RequestMethod.PUT, RequestMethod.POST})
    public Result<String> editLocation(@RequestBody WmsStorageLocations location) {
        location.setUpdateTime(new Date());
        storageLocationsMapper.updateById(location);
        return Result.OK("修改库位成功");
    }

    @DeleteMapping("/wmsStorageLocations/delete")
    public Result<String> deleteLocation(@RequestParam String id) {
        storageLocationsMapper.deleteById(id);
        return Result.OK("删除库位成功");
    }
}
