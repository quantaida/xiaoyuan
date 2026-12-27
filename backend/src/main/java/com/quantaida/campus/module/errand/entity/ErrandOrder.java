package com.quantaida.campus.module.errand.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
@TableName("biz_errand_order")
public class ErrandOrder {
    @TableId(type = IdType.AUTO)
    private Long id;
    private Long tenantId;
    private String orderNo;
    private Long userId;
    private String userName;
    private String userPhone;
    private String pickupCampus;
    private String pickupBuilding;
    private String pickupDetail;
    private String deliveryCampus;
    private String deliveryBuilding;
    private String deliveryDetail;
    private String itemDesc;
    private LocalDateTime expectTime;
    private BigDecimal errandFee;
    private String remark;
    private String status;
    private Long courierId;
    private String courierName;
    private String courierPhone;
    private LocalDateTime acceptTime;
    private LocalDateTime pickupTime;
    private String pickupPhoto;
    private LocalDateTime deliveryTime;
    private String deliveryPhoto;
    private LocalDateTime confirmTime;
    private Integer autoConfirmed;
    private String cancelReason;
    private String cancelResponsible;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
    @TableLogic
    private Integer deleted;
}
