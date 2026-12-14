package org.jeecg.modules.wms;

import org.jeecg.common.exception.JeecgBootException;
import org.jeecg.modules.wms.config.WarehouseDictEnum;
import org.jeecg.modules.wms.outorder.mapper.WmsOutOrdersMapper;
import org.jeecg.modules.wms.wave.entity.WmsTasks;
import org.jeecg.modules.wms.wave.entity.WmsTasksRecords;
import org.jeecg.modules.wms.wave.entity.WmsWaveSkuSummary;
import org.jeecg.modules.wms.wave.mapper.*;
import org.jeecg.modules.wms.wave.service.SPathOptimizer;
import org.jeecg.modules.wms.wave.service.impl.WmsPickingTaskServiceImpl;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class SPathAndPickingTest {

    private final SPathOptimizer optimizer = new SPathOptimizer();

    @Mock
    private WmsTasksMapper tasksMapper;
    @Mock
    private WmsTasksRecordsMapper recordsMapper;
    @Mock
    private WmsWaveMasterMapper waveMasterMapper;
    @Mock
    private WmsWaveSkuSummaryMapper skuSummaryMapper;
    @Mock
    private WmsShortageRegistrationMapper shortageMapper;
    @Mock
    private WmsOutOrdersMapper outOrdersMapper;

    @Test
    @DisplayName("S 型拣货路径排序：奇数巷道升序、偶数巷道降序折返")
    void sPathSortingOrder() {
        List<String> raw = List.of("A02-01-01", "A01-05-01", "A02-04-01", "A01-02-01", "A03-03-01", "A03-01-01");
        List<String> sorted = optimizer.sortBySPath(raw, s -> s);
        assertEquals(
                List.of("A01-02-01", "A01-05-01", "A02-04-01", "A02-01-01", "A03-01-01", "A03-03-01"),
                sorted);
        assertEquals("A01-02-01 -> A01-05-01 -> A02-04-01 -> A02-01-01 -> A03-01-01 -> A03-03-01",
                optimizer.formatRoute(sorted));
    }

    @Test
    @DisplayName("拣货双重扫码校验：库位码与商品条码均匹配放行，任一错误拦截")
    void doubleScanValidation() {
        WmsPickingTaskServiceImpl service = new WmsPickingTaskServiceImpl(
                tasksMapper, recordsMapper, waveMasterMapper, skuSummaryMapper, shortageMapper, outOrdersMapper, optimizer);

        WmsTasks task = new WmsTasks();
        task.setId("T-1");
        task.setTaskNumber("WV001-P001");
        task.setTaskType(WarehouseDictEnum.TASK_TYPE_PICKING.getCode());
        task.setTaskStatus(WarehouseDictEnum.TASK_STATUS_CREATED.getCode());
        task.setProductId("SKU-001");
        task.setQuantity(10);
        task.setCompletedQuantity(0);
        task.setSourceLocationCode("A01-02-01");
        task.setWaveSkuSummaryId("SUM-1");

        WmsWaveSkuSummary summary = new WmsWaveSkuSummary();
        summary.setId("SUM-1");
        summary.setProductBarcode("6901234567890");
        summary.setAllocatedQuantity(10);
        summary.setPickedQuantity(0);

        when(tasksMapper.selectById("T-1")).thenReturn(task);
        when(skuSummaryMapper.selectById("SUM-1")).thenReturn(summary);

        // 错误库位码拦截
        assertThrows(JeecgBootException.class,
                () -> service.executePickWithDoubleScan("T-1", "A99-99-01", "6901234567890", 5, "zhengchuzhou"));

        // 错误商品条码拦截
        assertThrows(JeecgBootException.class,
                () -> service.executePickWithDoubleScan("T-1", "A01-02-01", "6900000000000", 5, "zhengchuzhou"));

        // 双码匹配成功
        WmsTasksRecords rec = service.executePickWithDoubleScan("T-1", "A01-02-01", "6901234567890", 10, "zhengchuzhou");
        assertNotNull(rec);
        assertEquals(10, task.getCompletedQuantity());
        assertEquals(WarehouseDictEnum.TASK_STATUS_COMPLETED.getCode(), task.getTaskStatus());
        verify(recordsMapper, times(1)).insert(any(WmsTasksRecords.class));
    }
}
