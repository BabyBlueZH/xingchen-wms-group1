package org.jeecg.modules.wms.inorder.vo;

import lombok.Data;
import org.jeecg.modules.wms.inorder.entity.WmsStockInOrderItems;

import java.util.Date;
import java.util.List;

@Data
public class WmsStockInOrdersPage {
    private String id;
    private String orderNumber;
    private String orderType;
    private String sourceNumber;
    private String ownerId;
    private Date expectedArrivalTime;
    private String status;
    private String remarks;
    private String warehouseId;
    private List<WmsStockInOrderItems> wmsStockInOrderItemsList;
}
