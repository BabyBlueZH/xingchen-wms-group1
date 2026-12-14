package org.jeecg.modules.wms.wave.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.io.Serializable;
import java.util.Date;

@Data
@TableName("wms_tasks")
public class WmsTasks implements Serializable {
    private static final long serialVersionUID = 1L;
    @TableId(type = IdType.ASSIGN_ID)
    private String id;
    private String createBy;
    private Date createTime;
    private String updateBy;
    private Date updateTime;
    private String taskNumber;
    private String taskType;
    private String taskStatus;
    private String productId;
    private Integer quantity;
    private Integer completedQuantity;
    private String sourceLocationCode;
    private String targetLocationCode;
    private String sourceContainerCode;
    private String targetContainerCode;
    private String operator;
    private Date operationTime;
    private Date completedAt;
    private String stockInOrderId;
    private String stockInOrderItemId;
    private String waveOrderId;
    private String batchNumber;
    private Date expiryDate;
    private String outOrderId;
    private String waveSkuSummaryId;
    private String targetWarehouseId;
    private String sourceWarehouseId;
    private Integer tenantId;
}
