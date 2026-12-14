package org.jeecg.modules.wms.wave.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.io.Serializable;
import java.util.Date;

@Data
@TableName("wms_shortage_registration")
public class WmsShortageRegistration implements Serializable {
    private static final long serialVersionUID = 1L;
    @TableId(type = IdType.ASSIGN_ID)
    private String id;
    private Date createTime;
    private String waveId;
    private String waveSkuSummaryId;
    private String taskId;
    private String productId;
    private String sourceLocationCode;
    private String batchNumber;
    private Integer shortageQuantity;
    private String status;
    private String processMethod;
    private String processor;
    private Date processTime;
    private String processRemark;
    private Integer tenantId;
}
