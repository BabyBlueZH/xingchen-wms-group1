package org.jeecg.modules.wms.inorder.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.io.Serializable;
import java.util.Date;

@Data
@TableName("wms_stock_in_order_items")
public class WmsStockInOrderItems implements Serializable {
    private static final long serialVersionUID = 1L;
    @TableId(type = IdType.ASSIGN_ID)
    private String id;
    private String createBy;
    private Date createTime;
    private String updateBy;
    private Date updateTime;
    private String orderId;
    private String productId;
    private Integer expectedQuantity;
    private Integer receivedQuantity;
    private Integer shelvedQuantity;
    private Integer defectiveQuantity;
    private String remarks;
    private String status;
    private Integer tenantId;
}
