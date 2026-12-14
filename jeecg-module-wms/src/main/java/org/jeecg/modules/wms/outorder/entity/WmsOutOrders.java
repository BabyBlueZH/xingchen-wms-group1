package org.jeecg.modules.wms.outorder.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.io.Serializable;
import java.util.Date;

@Data
@TableName("wms_out_orders")
public class WmsOutOrders implements Serializable {
    private static final long serialVersionUID = 1L;
    @TableId(type = IdType.ASSIGN_ID)
    private String id;
    private String createBy;
    private Date createTime;
    private String updateBy;
    private Date updateTime;
    private String sysOrgCode;
    private String orderNo;
    private String orderType;
    private String orderSource;
    private String orderSourceNo;
    private String warehouseId;
    private String ownerId;
    private String customerId;
    private Date expectedShipTime;
    private Date actualShipTime;
    private Integer totalQuantity;
    private Integer totalSku;
    private Integer totalWeight;
    private Integer totalVolume;
    private String carrierCode;
    private String consignee;
    private Date shippingTime;
    private String shippingAddress;
    private String contact;
    private String status;
    private String remark;
    private String waveId;
    private String createdWaybill;
    private String shipmentStrategy;
    private String shippingProvince;
    private String shippingCity;
    private String shippingCounty;
    private String region;
    private Integer tenantId;
}
