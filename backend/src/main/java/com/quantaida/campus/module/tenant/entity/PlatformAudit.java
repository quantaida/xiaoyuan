package com.quantaida.campus.module.tenant.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("platform_audit")
public class PlatformAudit {
    @TableId(type = IdType.AUTO)
    private Long id;
    private Long operatorId;
    private String operatorName;
    private Long tenantId;
    private String module;
    private String action;
    private String detail;
    private String result;
    private String ip;
    private LocalDateTime createdAt;
}
