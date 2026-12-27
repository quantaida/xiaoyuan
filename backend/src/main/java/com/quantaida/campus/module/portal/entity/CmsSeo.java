package com.quantaida.campus.module.portal.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("cms_seo")
public class CmsSeo {
    @TableId(type = IdType.AUTO)
    private Long id;
    private Long tenantId;
    private String siteName;
    private String defaultTitle;
    private String defaultKeywords;
    private String defaultDescription;
    private String defaultShareImage;
    private String robotsRule;
    private String analyticsCode;
    private String verificationCode;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
}
