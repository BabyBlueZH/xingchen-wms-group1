package org.jeecg.modules.wms.shipment.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.io.Serializable;
import java.util.Date;

@Data
@TableName("wms_shipment_detail")
public class WmsShipmentDetail implements Serializable {
    private static final long serialVersionUID = 1L;
    @TableId(type = IdType.ASSIGN_ID)
    private String id;
    private Date createTime;
    private String shipmentId;
    private String orderId;
    private String orderItemId;
    private String skuId;
    private Integer quantity;
    private Integer tenantId;
}
