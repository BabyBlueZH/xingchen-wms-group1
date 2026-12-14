package org.jeecg.modules.wms.outorder.service;

import com.baomidou.mybatisplus.extension.service.IService;
import org.jeecg.modules.wms.outorder.entity.WmsOutOrders;
import org.jeecg.modules.wms.outorder.entity.WmsOutOrdersAllocation;
import org.jeecg.modules.wms.outorder.entity.WmsOutOrdersItems;

import java.util.List;

public interface IWmsOutOrdersService extends IService<WmsOutOrders> {

    void saveMain(WmsOutOrders order, List<WmsOutOrdersItems> items);

    void updateMain(WmsOutOrders order, List<WmsOutOrdersItems> items);

    List<WmsOutOrdersItems> selectItemsByMainId(String mainId);

    List<WmsOutOrdersAllocation> selectAllocationsByMainId(String mainId);

    void submitAudit(String orderId);

    void audit(String orderId, boolean approved, String remark);

    /**
     * FIFO 先进先出库存分配（按入库时间先后锁定并扣减指定库位库存）
     * @return 本次生成的分配明细列表（含库位、批次与数量）
     */
    List<WmsOutOrdersAllocation> allocateStockFifo(String orderId);

    void cancelOrder(String orderId, String reason);
}
