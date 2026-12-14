package org.jeecg.modules.wms.inorder.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.io.Serializable;
import java.util.Date;

@Data
@TableName("wms_stock_in_orders")
public class WmsStockInOrders implements Serializable {
    private static final long serialVersionUID = 1L;
    @TableId(type = IdType.ASSIGN_ID)
    private String id;
    private String createBy;
    private Date createTime;
    private String updateBy;
    private Date updateTime;
    private String sysOrgCode;
    private String orderNumber;
    private String orderType;
    private String sourceNumber;
    private String ownerId;
    /** 预计到货日期（D3 实战拓展字段） */
    private Date expectedArrivalTime;
    private String status;
    private String remarks;
    private Integer totalExpectedQuantity;
    private Integer totalReceivedQuantity;
    private Integer totalShelvedQuantity;
    private Integer totalDefectiveQuantity;
    private String warehouseId;
    private Integer tenantId;
}
