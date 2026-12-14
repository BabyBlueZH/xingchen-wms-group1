package org.jeecg.modules.wms.outorder.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.io.Serializable;
import java.util.Date;

/**
 * 出库库存分配明细表（记录 FIFO 分配命中的具体库位与批次）
 */
@Data
@TableName("wms_out_orders_allocation")
public class WmsOutOrdersAllocation implements Serializable {
    private static final long serialVersionUID = 1L;
    @TableId(type = IdType.ASSIGN_ID)
    private String id;
    private String createBy;
    private Date createTime;
    private String updateBy;
    private Date updateTime;
    private String orderId;
    private String orderItemId;
    private String skuId;
    private String locationCode;
    private String batchNumber;
    private String containerCode;
    private Integer allocatedQuantity;
    private Integer pickedQuantity;
    private String inventoryId;
    private String status;
    private Integer tenantId;
}
