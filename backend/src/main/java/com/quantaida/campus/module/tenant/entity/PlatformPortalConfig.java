package com.quantaida.campus.module.tenant.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("platform_portal_config")
public class PlatformPortalConfig {
    @TableId(type = IdType.AUTO)
    private Long id;
    private String ownerType;
    private Long tenantId;
    private String logo;
    private String brandColor;
    private String schoolName;
    private String contactPhone;
    private String contactEmail;
    private String address;
    private String seoTitle;
    private String seoKeywords;
    private String seoDescription;
    private String icpNo;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
}
