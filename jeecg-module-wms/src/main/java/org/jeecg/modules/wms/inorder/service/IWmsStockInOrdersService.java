package org.jeecg.modules.wms.inorder.service;

import com.baomidou.mybatisplus.extension.service.IService;
import org.jeecg.modules.wms.inorder.entity.WmsStockInOrderItems;
import org.jeecg.modules.wms.inorder.entity.WmsStockInOrders;

import java.util.Date;
import java.util.List;

public interface IWmsStockInOrdersService extends IService<WmsStockInOrders> {

    void saveMain(WmsStockInOrders order, List<WmsStockInOrderItems> items);

    void updateMain(WmsStockInOrders order, List<WmsStockInOrderItems> items);

    List<WmsStockInOrderItems> selectItemsByMainId(String mainId);

    void submitAudit(String orderId);

    void audit(String orderId, boolean approved, String remark);

    void receiveItem(String orderId, String itemId, int receivedQty, int defectiveQty);

    void putawayItem(String orderId, String itemId, String locationCode,
                     String batchNumber, int shelvedQty, Date expiryDate);
}
