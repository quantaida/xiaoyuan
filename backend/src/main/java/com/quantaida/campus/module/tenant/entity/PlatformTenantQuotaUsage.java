package com.quantaida.campus.module.tenant.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDate;
import java.time.LocalDateTime;

@Data
@TableName("platform_tenant_quota_usage")
public class PlatformTenantQuotaUsage {
    @TableId(type = IdType.AUTO)
    private Long id;
    private Long tenantId;
    private Integer usedSeats;
    private Integer usedMiniapp;
    private Long usedStorageMb;
    private Integer usedSms;
    private Long usedApi;
    private LocalDate statDate;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
}
