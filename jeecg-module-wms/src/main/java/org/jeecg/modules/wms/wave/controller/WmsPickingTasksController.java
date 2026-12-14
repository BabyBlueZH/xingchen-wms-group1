package org.jeecg.modules.wms.wave.controller;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import lombok.RequiredArgsConstructor;
import org.apache.commons.lang3.StringUtils;
import org.jeecg.common.api.vo.Result;
import org.jeecg.modules.wms.config.WarehouseDictEnum;
import org.jeecg.modules.wms.wave.entity.WmsShortageRegistration;
import org.jeecg.modules.wms.wave.entity.WmsTasks;
import org.jeecg.modules.wms.wave.entity.WmsTasksRecords;
import org.jeecg.modules.wms.wave.mapper.WmsTasksMapper;
import org.jeecg.modules.wms.wave.mapper.WmsTasksRecordsMapper;
import org.jeecg.modules.wms.wave.service.impl.WmsPickingTaskServiceImpl;
import org.jeecg.modules.wms.wave.service.impl.WmsWaveServiceImpl;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

/**
 * 拣货任务控制器：匹配前端 /wave/pickingTasks/*
 */
@RestController
@RequestMapping("/wave/pickingTasks")
@RequiredArgsConstructor
public class WmsPickingTasksController {

    private final WmsWaveServiceImpl waveService;
    private final WmsPickingTaskServiceImpl pickingTaskService;
    private final WmsTasksMapper tasksMapper;
    private final WmsTasksRecordsMapper recordsMapper;

    @GetMapping("/list")
    public Result<IPage<WmsTasks>> list(
            @RequestParam(defaultValue = "1") Integer pageNo,
            @RequestParam(defaultValue = "10") Integer pageSize,
            @RequestParam(required = false) String waveOrderId) {
        LambdaQueryWrapper<WmsTasks> wrapper = new LambdaQueryWrapper<>();
        wrapper.eq(WmsTasks::getTaskType, WarehouseDictEnum.TASK_TYPE_PICKING.getCode())
                .eq(StringUtils.isNotBlank(waveOrderId), WmsTasks::getWaveOrderId, waveOrderId)
                .orderByAsc(WmsTasks::getTaskNumber);
        return Result.OK(tasksMapper.selectPage(new Page<>(pageNo, pageSize), wrapper));
    }

    @PostMapping("/createPickTask")
    public Result<List<WmsTasks>> createPickTask(@RequestParam String waveId) {
        return Result.OK(waveService.createPickTasksConcurrently(waveId));
    }

    @PostMapping("/addRecords")
    public Result<WmsTasksRecords> addPickRecord(@RequestBody Map<String, Object> body) {
        String taskId = String.valueOf(body.get("taskId"));
        String locationCode = String.valueOf(body.get("sourceLocationCode"));
        String barcode = String.valueOf(body.get("productBarcode"));
        int qty = Integer.parseInt(String.valueOf(body.get("execQuantity")));
        String operator = String.valueOf(body.getOrDefault("operator", "picker"));
        return Result.OK(pickingTaskService.executePickWithDoubleScan(taskId, locationCode, barcode, qty, operator));
    }

    @GetMapping("/records")
    public Result<List<WmsTasksRecords>> records(@RequestParam(required = false) String waveOrderId) {
        return Result.OK(recordsMapper.selectList(new LambdaQueryWrapper<WmsTasksRecords>()
                .eq(StringUtils.isNotBlank(waveOrderId), WmsTasksRecords::getWaveOrderId, waveOrderId)
                .orderByDesc(WmsTasksRecords::getOperationTime)));
    }

    @GetMapping("/viewPickPath")
    public Result<Map<String, Object>> viewPickPath(@RequestParam String waveId) {
        return Result.OK(pickingTaskService.viewPickPath(waveId));
    }

    @PostMapping("/completePickTask")
    public Result<String> completePickTask(@RequestParam String waveId) {
        pickingTaskService.completeWavePicking(waveId);
        return Result.OK("波次拣货已完成");
    }

    @PostMapping("/completeSorting")
    public Result<String> completeSorting(@RequestParam String waveId) {
        pickingTaskService.completeWavePicking(waveId);
        return Result.OK("波次分拣已完成");
    }

    @PostMapping("/registerShortage")
    public Result<WmsShortageRegistration> registerShortage(@RequestParam String taskId,
                                                            @RequestParam int shortageQty,
                                                            @RequestParam(required = false) String remark) {
        return Result.OK(pickingTaskService.registerShortage(taskId, shortageQty, remark));
    }
}
