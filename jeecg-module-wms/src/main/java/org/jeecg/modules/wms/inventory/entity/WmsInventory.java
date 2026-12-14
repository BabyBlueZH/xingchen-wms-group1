package org.jeecg.modules.wms.inventory.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.io.Serializable;
import java.util.Date;

/**
 * 库存表（货主 -> 仓库 -> 库位 三层模型）
 */
@Data
@TableName("wms_inventory")
public class WmsInventory implements Serializable {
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
    /** 在库数量 */
    private Integer stockQuantity;
    /** 已分配/锁定数量 */
    private Integer allocatedQuantity;
    /** 可用数量 = 在库数量 - 已分配数量 */
    private Integer availableQuantity;
    /** 批次号（用于FIFO与正向追溯） */
    private String batchNumber;
    /** 入库时间（FIFO核心排序依据） */
    private Date stockInTime;
    /** 保质期到期日（用于效期预警） */
    private Date expiryDate;
    /** 货主ID */
    private String ownerId;
    /** 是否可售 (1-可售 / 0-冻结或不可售) */
    private String isSellable;
    /** 仓库ID */
    private String warehouseId;
    private Integer tenantId;
}
