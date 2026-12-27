package com.quantaida.campus.module.settlement.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
@TableName("biz_payment_order")
public class PaymentOrder {
    @TableId(type = IdType.AUTO)
    private Long id;
    private Long tenantId;
    private String paymentNo;
    private String bizType;
    private Long bizId;
    private String bizNo;
    private String feeType;
    private Long userId;
    private String userName;
    private BigDecimal amount;
    private BigDecimal paidAmount;
    private BigDecimal refundAmount;
    private String paymentMethod;
    private String status;
    private String transactionNo;
    private LocalDateTime paidAt;
    private LocalDateTime refundedAt;
    private LocalDateTime expireAt;
    private String closeReason;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
    @TableLogic
    private Integer deleted;
}
