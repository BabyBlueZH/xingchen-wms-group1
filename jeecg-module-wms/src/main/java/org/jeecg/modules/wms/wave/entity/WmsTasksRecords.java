package org.jeecg.modules.wms.wave.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.io.Serializable;
import java.util.Date;

@Data
@TableName("wms_tasks_records")
public class WmsTasksRecords implements Serializable {
    private static final long serialVersionUID = 1L;
    @TableId(type = IdType.ASSIGN_ID)
    private String id;
    private String createBy;
    private Date createTime;
    private String taskNumber;
    private String taskType;
    private String productId;
    private Integer execQuantity;
    private String sourceLocationCode;
    private String targetLocationCode;
    private String operator;
    private Date operationTime;
    private String waveOrderId;
    private String taskId;
    private String batchNumber;
    private String outOrderId;
    private String waveSkuSummaryId;
    private Integer tenantId;
}
