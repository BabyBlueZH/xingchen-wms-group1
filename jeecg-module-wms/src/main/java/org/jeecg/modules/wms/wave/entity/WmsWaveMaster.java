package org.jeecg.modules.wms.wave.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.io.Serializable;
import java.util.Date;

@Data
@TableName("wms_wave_master")
public class WmsWaveMaster implements Serializable {
    private static final long serialVersionUID = 1L;
    @TableId(type = IdType.ASSIGN_ID)
    private String id;
    private String createBy;
    private Date createTime;
    private String updateBy;
    private Date updateTime;
    private String sysOrgCode;
    private String waveNo;
    private String warehouseId;
    private String zoneId;
    private String waveRuleId;
    private Integer totalOrders;
    private Integer totalItems;
    private String status;
    private String remark;
    private Integer totalSkus;
    private Integer pickedQuantity;
    private Integer sortingQuantity;
    private Integer sortingOrderQuantity;
    private Integer tenantId;
    private String pickPath;
    private String pickPathImg;
}
