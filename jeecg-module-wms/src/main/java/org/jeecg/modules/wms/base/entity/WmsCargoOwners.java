package org.jeecg.modules.wms.base.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.io.Serializable;
import java.util.Date;

@Data
@TableName("wms_cargo_owners")
public class WmsCargoOwners implements Serializable {
    private static final long serialVersionUID = 1L;
    @TableId(type = IdType.ASSIGN_ID)
    private String id;
    private String createBy;
    private Date createTime;
    private String updateBy;
    private Date updateTime;
    private String sysOrgCode;
    private String ownerCode;
    private String ownerName;
    private String country;
    private String city;
    private String address;
    private String email;
    private String phone;
    private String contactPerson;
    private String contactPhone;
    private String settlementCurrency;
    private String remarks;
    private String status;
    private Integer tenantId;
}
