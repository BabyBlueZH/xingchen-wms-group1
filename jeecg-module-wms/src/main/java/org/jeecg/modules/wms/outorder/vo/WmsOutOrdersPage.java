package org.jeecg.modules.wms.outorder.vo;

import lombok.Data;
import org.jeecg.modules.wms.outorder.entity.WmsOutOrdersItems;

import java.util.Date;
import java.util.List;

@Data
public class WmsOutOrdersPage {
    private String id;
    private String orderNo;
    private String orderType;
    private String orderSource;
    private String orderSourceNo;
    private String warehouseId;
    private String ownerId;
    private String customerId;
    private Date expectedShipTime;
    private String carrierCode;
    private String consignee;
    private String shippingAddress;
    private String contact;
    private String status;
    private String remark;
    private List<WmsOutOrdersItems> wmsOutOrdersItemsList;
}
