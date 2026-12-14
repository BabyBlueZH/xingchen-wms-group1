package org.jeecg.modules.wms.shipment.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.io.Serializable;
import java.util.Date;

@Data
@TableName("wms_shipment")
public class WmsShipment implements Serializable {
    private static final long serialVersionUID = 1L;
    @TableId(type = IdType.ASSIGN_ID)
    private String id;
    private String createBy;
    private Date createTime;
    private String updateBy;
    private Date updateTime;
    private String shipmentNo;
    private String orderId;
    private String waveId;
    private String shipmentType;
    private String carrierId;
    private String trackingNo;
    private String packagingId;
    private Double totalWeight;
    private String weightUnit;
    private Double sizeLength;
    private Double sizeWidth;
    private Double sizeHeight;
    private String sizeUnit;
    private Double totalVolume;
    private String volumeUnit;
    private Integer packageCount;
    private String fromAddress;
    private String toAddress;
    private String contact;
    private Date estimatedArrival;
    private Date actualDeparture;
    private Date actualArrival;
    private String status;
    private String packerId;
    private String shipperId;
    private String waybillPdf;
    private Integer tenantId;
}
