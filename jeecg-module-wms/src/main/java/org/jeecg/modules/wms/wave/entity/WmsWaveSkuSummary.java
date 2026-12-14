package org.jeecg.modules.wms.wave.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.io.Serializable;
import java.util.Date;

@Data
@TableName("wms_wave_sku_summary")
public class WmsWaveSkuSummary implements Serializable {
    private static final long serialVersionUID = 1L;
    @TableId(type = IdType.ASSIGN_ID)
    private String id;
    private String createBy;
    private Date createTime;
    private String updateBy;
    private Date updateTime;
    private String waveId;
    private String skuId;
    private String ownerId;
    private String productBarcode;
    private String locationCode;
    private String batchNumber;
    private String containerCode;
    private Integer allocatedQuantity;
    private Integer pickedQuantity;
    private String status;
    private Integer tenantId;
}
