package com.quantaida.campus.module.tenant.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.fasterxml.jackson.annotation.JsonIgnore;
import lombok.Data;

import java.time.LocalDate;
import java.time.LocalDateTime;

@Data
@TableName("platform_tenant")
public class PlatformTenant {
    @TableId(type = IdType.AUTO)
    private Long id;
    @JsonIgnore
    private String tenantCode;
    private String schoolName;
    private String schoolType;
    private String city;
    private String contactName;
    private String contactPhone;
    private Long planId;
    private String status;
    private LocalDate trialEndDate;
    private LocalDate expireDate;
    private Integer seatLimit;
    private Integer miniappLimit;
    private Integer storageLimitGb;
    private Integer smsLimit;
    private Long apiLimit;
    private Integer archiveStatus;
    private String remark;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
}
