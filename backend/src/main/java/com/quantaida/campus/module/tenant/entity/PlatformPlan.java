package com.quantaida.campus.module.tenant.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
@TableName("platform_plan")
public class PlatformPlan {
    @TableId(type = IdType.AUTO)
    private Long id;
    private String planName;
    private BigDecimal price;
    private String billingCycle;
    private String modules;
    private Integer seatLimit;
    private Integer miniappLimit;
    private Integer storageLimitGb;
    private Integer smsLimit;
    private Long apiLimit;
    private Integer trialEnabled;
    private Integer status;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
    @TableLogic
    private Integer deleted;
}
