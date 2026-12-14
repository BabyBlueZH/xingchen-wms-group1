package org.jeecg.modules.wms.outorder.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.io.Serializable;
import java.util.Date;

@Data
@TableName("wms_out_orders_items")
public class WmsOutOrdersItems implements Serializable {
    private static final long serialVersionUID = 1L;
    @TableId(type = IdType.ASSIGN_ID)
    private String id;
    private String createBy;
    private Date createTime;
    private String updateBy;
    private Date updateTime;
    private String orderId;
    private String skuId;
    private Integer expectedQuantity;
    private Integer allocatedQuantity;
    private Integer pickedQuantity;
    private Integer packedQuantity;
    private String batchNumber;
    private Date expiryDate;
    private String status;
    private Integer tenantId;
}
