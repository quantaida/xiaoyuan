package com.quantaida.campus.module.settlement.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
@TableName("biz_payment_refund")
public class PaymentRefund {
    @TableId(type = IdType.AUTO)
    private Long id;
    private Long tenantId;
    private String refundNo;
    private Long paymentId;
    private String paymentNo;
    private Long userId;
    private BigDecimal amount;
    private String reason;
    private String status;
    private Long applyBy;
    private Long approveBy;
    private LocalDateTime approveTime;
    private LocalDateTime executedAt;
    private String failReason;
    private String transactionNo;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
}
