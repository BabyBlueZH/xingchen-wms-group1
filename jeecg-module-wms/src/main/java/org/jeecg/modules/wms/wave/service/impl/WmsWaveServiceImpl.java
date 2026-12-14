package org.jeecg.modules.wms.wave.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.jeecg.common.exception.JeecgBootException;
import org.jeecg.modules.wms.base.entity.WmsProducts;
import org.jeecg.modules.wms.base.mapper.WmsProductsMapper;
import org.jeecg.modules.wms.config.WarehouseDictEnum;
import org.jeecg.modules.wms.outorder.entity.WmsOutOrders;
import org.jeecg.modules.wms.outorder.entity.WmsOutOrdersAllocation;
import org.jeecg.modules.wms.outorder.mapper.WmsOutOrdersAllocationMapper;
import org.jeecg.modules.wms.outorder.mapper.WmsOutOrdersMapper;
import org.jeecg.modules.wms.statemachine.OutboundStateMachine;
import org.jeecg.modules.wms.statemachine.WaveStateMachine;
import org.jeecg.modules.wms.wave.entity.WmsTasks;
import org.jeecg.modules.wms.wave.entity.WmsWaveMaster;
import org.jeecg.modules.wms.wave.entity.WmsWaveSkuSummary;
import org.jeecg.modules.wms.wave.mapper.WmsTasksMapper;
import org.jeecg.modules.wms.wave.mapper.WmsWaveMasterMapper;
import org.jeecg.modules.wms.wave.mapper.WmsWaveSkuSummaryMapper;
import org.jeecg.modules.wms.wave.service.SPathOptimizer;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.text.SimpleDateFormat;
import java.util.*;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import java.util.stream.Collectors;

/**
 * 波次管理服务：支持每2小时定时扫描待出库订单聚合生成波次、S型路径规划、线程池并发生成拣货任务
 */
@Slf4j
@Service
public class WmsWaveServiceImpl extends ServiceImpl<WmsWaveMasterMapper, WmsWaveMaster> {

    private final WmsOutOrdersMapper outOrdersMapper;
    private final WmsOutOrdersAllocationMapper allocationMapper;
    private final WmsWaveSkuSummaryMapper skuSummaryMapper;
    private final WmsTasksMapper tasksMapper;
    private final WmsProductsMapper productsMapper;
    private final SPathOptimizer sPathOptimizer;
    private final Executor wmsTaskExecutor;

    public WmsWaveServiceImpl(WmsOutOrdersMapper outOrdersMapper,
                              WmsOutOrdersAllocationMapper allocationMapper,
                              WmsWaveSkuSummaryMapper skuSummaryMapper,
                              WmsTasksMapper tasksMapper,
                              WmsProductsMapper productsMapper,
                              SPathOptimizer sPathOptimizer,
                              @Qualifier("wmsTaskExecutor") Executor wmsTaskExecutor) {
        this.outOrdersMapper = outOrdersMapper;
        this.allocationMapper = allocationMapper;
        this.skuSummaryMapper = skuSummaryMapper;
        this.tasksMapper = tasksMapper;
        this.productsMapper = productsMapper;
        this.sPathOptimizer = sPathOptimizer;
        this.wmsTaskExecutor = wmsTaskExecutor;
    }

    /**
     * 定时波次任务：每 2 小时自动扫描已分配且未归属波次的出库单，按仓库聚合生成波次
     */
    @Scheduled(cron = "0 0 0/2 * * ?")
    public void scheduledCreateWaves() {
        List<WmsOutOrders> pending = outOrdersMapper.selectList(new LambdaQueryWrapper<WmsOutOrders>()
                .eq(WmsOutOrders::getStatus, WarehouseDictEnum.OUTBOUND_ALLOCATED.getCode())
                .isNull(WmsOutOrders::getWaveId));
        if (pending.isEmpty()) {
            return;
        }
        Map<String, List<WmsOutOrders>> byWarehouse = pending.stream()
                .collect(Collectors.groupingBy(o -> StringUtils.defaultString(o.getWarehouseId(), "DEFAULT")));
        for (Map.Entry<String, List<WmsOutOrders>> entry : byWarehouse.entrySet()) {
            try {
                WmsWaveMaster wave = createWaveForOrders(entry.getKey(), "TIMED_2H", entry.getValue());
                log.info("定时波次生成成功: waveNo={}, orders={}", wave.getWaveNo(), wave.getTotalOrders());
            } catch (Exception e) {
                log.error("定时波次生成失败 warehouseId={}: {}", entry.getKey(), e.getMessage());
            }
        }
    }

    @Transactional(rollbackFor = Exception.class)
    public WmsWaveMaster createWave(String warehouseId, String waveRuleId) {
        LambdaQueryWrapper<WmsOutOrders> wrapper = new LambdaQueryWrapper<WmsOutOrders>()
                .eq(WmsOutOrders::getStatus, WarehouseDictEnum.OUTBOUND_ALLOCATED.getCode())
                .isNull(WmsOutOrders::getWaveId);
        if (StringUtils.isNotBlank(warehouseId)) {
            wrapper.eq(WmsOutOrders::getWarehouseId, warehouseId);
        }
        List<WmsOutOrders> orders = outOrdersMapper.selectList(wrapper);
        if (orders.isEmpty()) {
            throw new JeecgBootException("当前没有可聚合成波次的已分配出库单");
        }
        return createWaveForOrders(
                StringUtils.defaultIfBlank(warehouseId, orders.get(0).getWarehouseId()),
                StringUtils.defaultIfBlank(waveRuleId, "TIMED_2H"),
                orders);
    }

    @Transactional(rollbackFor = Exception.class)
    public WmsWaveMaster createWaveForOrders(String warehouseId, String waveRuleId, List<WmsOutOrders> orders) {
        Date now = new Date();
        List<String> orderIds = orders.stream().map(WmsOutOrders::getId).collect(Collectors.toList());
        List<WmsOutOrdersAllocation> allocations = allocationMapper.selectList(
                new LambdaQueryWrapper<WmsOutOrdersAllocation>().in(WmsOutOrdersAllocation::getOrderId, orderIds));

        if (allocations.isEmpty()) {
            throw new JeecgBootException("所选出库单尚无库存分配记录，无法聚合波次");
        }

        // 按 (skuId, locationCode, batchNumber) 聚合合单拣货明细
        Map<String, List<WmsOutOrdersAllocation>> grouped = allocations.stream()
                .collect(Collectors.groupingBy(a ->
                        a.getSkuId() + "|" + a.getLocationCode() + "|" + StringUtils.defaultString(a.getBatchNumber())));

        int totalQty = allocations.stream().mapToInt(WmsOutOrdersAllocation::getAllocatedQuantity).sum();
        Set<String> distinctSkus = allocations.stream().map(WmsOutOrdersAllocation::getSkuId).collect(Collectors.toSet());

        WmsWaveMaster wave = new WmsWaveMaster();
        wave.setWaveNo("WV" + new SimpleDateFormat("yyyyMMddHHmmssSSS").format(now));
        wave.setWarehouseId(warehouseId);
        wave.setWaveRuleId(waveRuleId);
        wave.setTotalOrders(orders.size());
        wave.setTotalItems(distinctSkus.size());
        wave.setTotalSkus(totalQty);
        wave.setPickedQuantity(0);
        wave.setSortingQuantity(0);
        wave.setSortingOrderQuantity(0);
        wave.setStatus(WarehouseDictEnum.WAVE_CREATED.getCode());
        wave.setCreateTime(now);
        wave.setTenantId(0);

        List<WmsWaveSkuSummary> summaries = new ArrayList<>();
        Map<String, String> orderOwnerMap = orders.stream()
                .collect(Collectors.toMap(WmsOutOrders::getId, o -> StringUtils.defaultString(o.getOwnerId(), "DEFAULT"), (a, b) -> a));

        for (List<WmsOutOrdersAllocation> groupList : grouped.values()) {
            WmsOutOrdersAllocation first = groupList.get(0);
            int sumQty = groupList.stream().mapToInt(WmsOutOrdersAllocation::getAllocatedQuantity).sum();
            WmsProducts prod = productsMapper.selectById(first.getSkuId());

            WmsWaveSkuSummary summary = new WmsWaveSkuSummary();
            summary.setSkuId(first.getSkuId());
            summary.setOwnerId(orderOwnerMap.getOrDefault(first.getOrderId(), "DEFAULT"));
            summary.setProductBarcode(prod != null ? prod.getProductBarcode() : first.getSkuId());
            summary.setLocationCode(first.getLocationCode());
            summary.setBatchNumber(first.getBatchNumber());
            summary.setContainerCode(first.getContainerCode());
            summary.setAllocatedQuantity(sumQty);
            summary.setPickedQuantity(0);
            summary.setStatus(WarehouseDictEnum.WAVESKU_PICKING.getCode());
            summary.setCreateTime(now);
            summary.setTenantId(0);
            summaries.add(summary);
        }

        // 执行 S 型路径排序并持久化路径轨迹
        List<WmsWaveSkuSummary> sortedSummaries = sPathOptimizer.sortBySPath(summaries, WmsWaveSkuSummary::getLocationCode);
        List<String> routeLocations = sortedSummaries.stream()
                .map(WmsWaveSkuSummary::getLocationCode).distinct().collect(Collectors.toList());
        wave.setPickPath(sPathOptimizer.formatRoute(routeLocations));
        this.save(wave);

        for (WmsWaveSkuSummary summary : sortedSummaries) {
            summary.setWaveId(wave.getId());
            skuSummaryMapper.insert(summary);
        }

        for (WmsOutOrders order : orders) {
            order.setWaveId(wave.getId());
            order.setUpdateTime(now);
            outOrdersMapper.updateById(order);
        }
        return wave;
    }

    /**
     * 使用自定义线程池并发生成波次拣货任务（按 S 型路径顺序）
     */
    @Transactional(rollbackFor = Exception.class)
    public List<WmsTasks> createPickTasksConcurrently(String waveId) {
        WmsWaveMaster wave = this.getById(waveId);
        if (wave == null) {
            throw new JeecgBootException("波次不存在: " + waveId);
        }
        WaveStateMachine.assertTransition(wave.getStatus(), WarehouseDictEnum.WAVE_PICKING);

        List<WmsWaveSkuSummary> summaries = skuSummaryMapper.selectList(
                new LambdaQueryWrapper<WmsWaveSkuSummary>().eq(WmsWaveSkuSummary::getWaveId, waveId));
        List<WmsWaveSkuSummary> sorted = sPathOptimizer.sortBySPath(summaries, WmsWaveSkuSummary::getLocationCode);

        Date now = new Date();
        List<CompletableFuture<WmsTasks>> futures = new ArrayList<>();
        for (int i = 0; i < sorted.size(); i++) {
            final int seq = i + 1;
            final WmsWaveSkuSummary s = sorted.get(i);
            futures.add(CompletableFuture.supplyAsync(() -> {
                WmsTasks task = new WmsTasks();
                task.setTaskNumber(wave.getWaveNo() + "-P" + String.format("%03d", seq));
                task.setTaskType(WarehouseDictEnum.TASK_TYPE_PICKING.getCode());
                task.setTaskStatus(WarehouseDictEnum.TASK_STATUS_CREATED.getCode());
                task.setProductId(s.getSkuId());
                task.setQuantity(s.getAllocatedQuantity());
                task.setCompletedQuantity(0);
                task.setSourceLocationCode(s.getLocationCode());
                task.setSourceContainerCode(s.getContainerCode());
                task.setWaveOrderId(waveId);
                task.setWaveSkuSummaryId(s.getId());
                task.setBatchNumber(s.getBatchNumber());
                task.setSourceWarehouseId(wave.getWarehouseId());
                task.setCreateTime(now);
                task.setTenantId(0);
                return task;
            }, wmsTaskExecutor));
        }

        List<WmsTasks> tasks = futures.stream().map(CompletableFuture::join).collect(Collectors.toList());
        for (WmsTasks t : tasks) {
            tasksMapper.insert(t);
        }

        wave.setStatus(WarehouseDictEnum.WAVE_PICKING.getCode());
        wave.setUpdateTime(now);
        this.updateById(wave);

        List<WmsOutOrders> orders = outOrdersMapper.selectList(
                new LambdaQueryWrapper<WmsOutOrders>().eq(WmsOutOrders::getWaveId, waveId));
        for (WmsOutOrders order : orders) {
            OutboundStateMachine.assertTransition(order.getStatus(), WarehouseDictEnum.OUTBOUND_PICKING);
            order.setStatus(WarehouseDictEnum.OUTBOUND_PICKING.getCode());
            order.setUpdateTime(now);
            outOrdersMapper.updateById(order);
        }
        return tasks;
    }
}
