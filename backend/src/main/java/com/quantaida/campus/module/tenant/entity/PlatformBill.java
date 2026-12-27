package com.quantaida.campus.module.tenant.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

@Data
@TableName("platform_bill")
public class PlatformBill {
    @TableId(type = IdType.AUTO)
    private Long id;
    private Long tenantId;
    private String billNo;
    private String billPeriod;
    private String billingItem;
    private Integer quantity;
    private BigDecimal amount;
    private String status;
    private LocalDateTime paidAt;
    private LocalDate dueDate;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
}
