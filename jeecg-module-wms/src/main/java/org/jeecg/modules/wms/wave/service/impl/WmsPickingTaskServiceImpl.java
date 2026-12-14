package org.jeecg.modules.wms.wave.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import lombok.RequiredArgsConstructor;
import org.apache.commons.lang3.StringUtils;
import org.jeecg.common.exception.JeecgBootException;
import org.jeecg.modules.wms.config.WarehouseDictEnum;
import org.jeecg.modules.wms.outorder.entity.WmsOutOrders;
import org.jeecg.modules.wms.outorder.mapper.WmsOutOrdersMapper;
import org.jeecg.modules.wms.statemachine.OutboundStateMachine;
import org.jeecg.modules.wms.statemachine.WaveStateMachine;
import org.jeecg.modules.wms.wave.entity.WmsShortageRegistration;
import org.jeecg.modules.wms.wave.entity.WmsTasks;
import org.jeecg.modules.wms.wave.entity.WmsTasksRecords;
import org.jeecg.modules.wms.wave.entity.WmsWaveMaster;
import org.jeecg.modules.wms.wave.entity.WmsWaveSkuSummary;
import org.jeecg.modules.wms.wave.mapper.*;
import org.jeecg.modules.wms.wave.service.SPathOptimizer;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.*;
import java.util.stream.Collectors;

/**
 * 拣货任务执行服务：商品码+库位码双重扫码校验、拣货采集留痕、缺货登记、S型路径输出
 */
@Service
@RequiredArgsConstructor
public class WmsPickingTaskServiceImpl {

    private final WmsTasksMapper tasksMapper;
    private final WmsTasksRecordsMapper recordsMapper;
    private final WmsWaveMasterMapper waveMasterMapper;
    private final WmsWaveSkuSummaryMapper skuSummaryMapper;
    private final WmsShortageRegistrationMapper shortageMapper;
    private final WmsOutOrdersMapper outOrdersMapper;
    private final SPathOptimizer sPathOptimizer;

    /**
     * 执行拣货扫码采集（强制执行商品条码 + 库位编码双重校验）
     */
    @Transactional(rollbackFor = Exception.class)
    public WmsTasksRecords executePickWithDoubleScan(String taskId, String scannedLocationCode,
                                                     String scannedBarcode, int pickQty, String operator) {
        if (pickQty <= 0) {
            throw new JeecgBootException("拣货数量必须大于0");
        }
        WmsTasks task = tasksMapper.selectById(taskId);
        if (task == null) {
            throw new JeecgBootException("拣货任务不存在: " + taskId);
        }
        if (WarehouseDictEnum.TASK_STATUS_COMPLETED.getCode().equals(task.getTaskStatus())) {
            throw new JeecgBootException("该拣货任务已完成，禁止重复拣货");
        }

        // 双重校验 1：库位码校验
        if (!StringUtils.equalsIgnoreCase(StringUtils.trim(scannedLocationCode), StringUtils.trim(task.getSourceLocationCode()))) {
            throw new JeecgBootException(String.format(
                    "库位码校验失败！期望库位 [%s]，实际扫描 [%s]", task.getSourceLocationCode(), scannedLocationCode));
        }

        // 双重校验 2：商品条码校验
        WmsWaveSkuSummary summary = task.getWaveSkuSummaryId() != null
                ? skuSummaryMapper.selectById(task.getWaveSkuSummaryId()) : null;
        String expectedBarcode = summary != null && StringUtils.isNotBlank(summary.getProductBarcode())
                ? summary.getProductBarcode() : task.getProductId();
        if (!StringUtils.equalsIgnoreCase(StringUtils.trim(scannedBarcode), StringUtils.trim(expectedBarcode))) {
            throw new JeecgBootException(String.format(
                    "商品条码校验失败！期望条码 [%s]，实际扫描 [%s]", expectedBarcode, scannedBarcode));
        }

        int currentDone = task.getCompletedQuantity() == null ? 0 : task.getCompletedQuantity();
        if (currentDone + pickQty > task.getQuantity()) {
            throw new JeecgBootException("拣货数量超出任务计划量");
        }

        Date now = new Date();
        task.setCompletedQuantity(currentDone + pickQty);
        task.setOperator(operator);
        task.setOperationTime(now);
        if (task.getCompletedQuantity().equals(task.getQuantity())) {
            task.setTaskStatus(WarehouseDictEnum.TASK_STATUS_COMPLETED.getCode());
            task.setCompletedAt(now);
        } else {
            task.setTaskStatus(WarehouseDictEnum.TASK_STATUS_EXECUTING.getCode());
        }
        task.setUpdateTime(now);
        tasksMapper.updateById(task);

        if (summary != null) {
            int newPicked = (summary.getPickedQuantity() == null ? 0 : summary.getPickedQuantity()) + pickQty;
            summary.setPickedQuantity(newPicked);
            if (newPicked >= summary.getAllocatedQuantity()) {
                summary.setStatus(WarehouseDictEnum.WAVESKU_PICKED.getCode());
            }
            summary.setUpdateTime(now);
            skuSummaryMapper.updateById(summary);
        }

        WmsTasksRecords record = new WmsTasksRecords();
        record.setTaskId(task.getId());
        record.setTaskNumber(task.getTaskNumber());
        record.setTaskType(task.getTaskType());
        record.setProductId(task.getProductId());
        record.setExecQuantity(pickQty);
        record.setSourceLocationCode(scannedLocationCode);
        record.setOperator(operator);
        record.setOperationTime(now);
        record.setWaveOrderId(task.getWaveOrderId());
        record.setWaveSkuSummaryId(task.getWaveSkuSummaryId());
        record.setBatchNumber(task.getBatchNumber());
        record.setCreateTime(now);
        record.setTenantId(0);
        recordsMapper.insert(record);
        return record;
    }

    /**
     * 查看波次 S 型拣货路径
     */
    public Map<String, Object> viewPickPath(String waveId) {
        WmsWaveMaster wave = waveMasterMapper.selectById(waveId);
        if (wave == null) {
            throw new JeecgBootException("波次不存在: " + waveId);
        }
        List<WmsTasks> tasks = tasksMapper.selectList(new LambdaQueryWrapper<WmsTasks>()
                .eq(WmsTasks::getWaveOrderId, waveId)
                .eq(WmsTasks::getTaskType, WarehouseDictEnum.TASK_TYPE_PICKING.getCode()));
        List<WmsTasks> sorted = sPathOptimizer.sortBySPath(tasks, WmsTasks::getSourceLocationCode);
        List<String> locations = sorted.stream()
                .map(WmsTasks::getSourceLocationCode).filter(Objects::nonNull).collect(Collectors.toList());
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("waveId", waveId);
        result.put("waveNo", wave.getWaveNo());
        result.put("strategy", "S-Shape");
        result.put("orderedLocations", locations);
        result.put("route", sPathOptimizer.formatRoute(locations));
        result.put("tasks", sorted);
        return result;
    }

    /**
     * 拣货缺货登记
     */
    @Transactional(rollbackFor = Exception.class)
    public WmsShortageRegistration registerShortage(String taskId, int shortageQty, String remark) {
        WmsTasks task = tasksMapper.selectById(taskId);
        if (task == null) {
            throw new JeecgBootException("拣货任务不存在: " + taskId);
        }
        WmsShortageRegistration reg = new WmsShortageRegistration();
        reg.setWaveId(task.getWaveOrderId());
        reg.setWaveSkuSummaryId(task.getWaveSkuSummaryId());
        reg.setTaskId(taskId);
        reg.setProductId(task.getProductId());
        reg.setSourceLocationCode(task.getSourceLocationCode());
        reg.setBatchNumber(task.getBatchNumber());
        reg.setShortageQuantity(shortageQty);
        reg.setStatus("PENDING");
        reg.setProcessRemark(remark);
        reg.setCreateTime(new Date());
        reg.setTenantId(0);
        shortageMapper.insert(reg);
        return reg;
    }

    /**
     * 完成波次拣货并推进波次与关联出库单状态至 PICKED
     */
    @Transactional(rollbackFor = Exception.class)
    public void completeWavePicking(String waveId) {
        WmsWaveMaster wave = waveMasterMapper.selectById(waveId);
        if (wave == null) {
            throw new JeecgBootException("波次不存在: " + waveId);
        }
        WaveStateMachine.assertTransition(wave.getStatus(), WarehouseDictEnum.WAVE_PICKED);
        Date now = new Date();
        wave.setStatus(WarehouseDictEnum.WAVE_PICKED.getCode());
        wave.setUpdateTime(now);
        waveMasterMapper.updateById(wave);

        List<WmsOutOrders> orders = outOrdersMapper.selectList(
                new LambdaQueryWrapper<WmsOutOrders>().eq(WmsOutOrders::getWaveId, waveId));
        for (WmsOutOrders order : orders) {
            OutboundStateMachine.assertTransition(order.getStatus(), WarehouseDictEnum.OUTBOUND_PICKED);
            order.setStatus(WarehouseDictEnum.OUTBOUND_PICKED.getCode());
            order.setUpdateTime(now);
            outOrdersMapper.updateById(order);
        }
    }
}
