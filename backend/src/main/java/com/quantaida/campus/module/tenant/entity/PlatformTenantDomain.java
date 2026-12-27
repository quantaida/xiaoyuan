package com.quantaida.campus.module.tenant.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDate;
import java.time.LocalDateTime;

@Data
@TableName("platform_tenant_domain")
public class PlatformTenantDomain {
    @TableId(type = IdType.AUTO)
    private Long id;
    private Long tenantId;
    private String domain;
    private String domainType;
    private String verifyStatus;
    private String verifyValue;
    private String certStatus;
    private LocalDate certExpireDate;
    private Integer enabled;
    private LocalDateTime lastVerifiedAt;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
}
