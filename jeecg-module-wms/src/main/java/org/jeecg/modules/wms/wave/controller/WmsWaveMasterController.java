package org.jeecg.modules.wms.wave.controller;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import lombok.RequiredArgsConstructor;
import org.apache.commons.lang3.StringUtils;
import org.jeecg.common.api.vo.Result;
import org.jeecg.modules.wms.outorder.entity.WmsOutOrders;
import org.jeecg.modules.wms.outorder.mapper.WmsOutOrdersMapper;
import org.jeecg.modules.wms.wave.entity.WmsWaveMaster;
import org.jeecg.modules.wms.wave.service.impl.WmsWaveServiceImpl;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

/**
 * 波次管理控制器：匹配前端 /wave/wmsWaveMaster/*
 */
@RestController
@RequestMapping("/wave/wmsWaveMaster")
@RequiredArgsConstructor
public class WmsWaveMasterController {

    private final WmsWaveServiceImpl waveService;
    private final WmsOutOrdersMapper outOrdersMapper;

    @GetMapping("/list")
    public Result<IPage<WmsWaveMaster>> list(
            @RequestParam(defaultValue = "1") Integer pageNo,
            @RequestParam(defaultValue = "10") Integer pageSize,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String waveNo) {
        LambdaQueryWrapper<WmsWaveMaster> wrapper = new LambdaQueryWrapper<>();
        wrapper.eq(StringUtils.isNotBlank(status), WmsWaveMaster::getStatus, status)
                .like(StringUtils.isNotBlank(waveNo), WmsWaveMaster::getWaveNo, waveNo)
                .orderByDesc(WmsWaveMaster::getCreateTime);
        return Result.OK(waveService.page(new Page<>(pageNo, pageSize), wrapper));
    }

    @PostMapping("/createWave")
    public Result<WmsWaveMaster> createWave(@RequestBody(required = false) Map<String, String> params) {
        String warehouseId = params == null ? null : params.get("warehouseId");
        String waveRuleId = params == null ? "TIMED_2H" : params.get("waveRuleId");
        return Result.OK(waveService.createWave(warehouseId, waveRuleId));
    }

    @GetMapping("/listWmsOutOrdersByMainId")
    public Result<List<WmsOutOrders>> listOutOrdersByWave(@RequestParam String waveId) {
        return Result.OK(outOrdersMapper.selectList(
                new LambdaQueryWrapper<WmsOutOrders>().eq(WmsOutOrders::getWaveId, waveId)));
    }
}
