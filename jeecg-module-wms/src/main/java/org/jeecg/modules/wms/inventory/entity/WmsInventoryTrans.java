package org.jeecg.modules.wms.inventory.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.io.Serializable;
import java.util.Date;

/**
 * 库存变动日志表（支持按批次正向追溯与按库位反向追溯）
 */
@Data
@TableName("wms_inventory_trans")
public class WmsInventoryTrans implements Serializable {
    private static final long serialVersionUID = 1L;
    @TableId(type = IdType.ASSIGN_ID)
    private String id;
    private String createBy;
    private Date createTime;
    private String updateBy;
    private Date updateTime;
    private String sysOrgCode;
    private String productId;
    private String locationCode;
    private String containerCode;
    /** 变更数量（正数为增加，负数为扣减） */
    private Integer changeQuantity;
    /** 变更类型（RECEIVING/PUTAWAY/ALLOCATION/PICKING/OUTBOUND/ADJUSTMENT/TRANSFER） */
    private String transactionType;
    /** 关联业务单据号 */
    private String referenceNumber;
    private String remarks;
    private Date transactionTime;
    private String batchNumber;
    private Integer tenantId;
}
