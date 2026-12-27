package com.quantaida.campus.module.portal.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("cms_content_version")
public class CmsContentVersion {
    @TableId(type = IdType.AUTO)
    private Long id;
    private Long tenantId;
    private Long contentId;
    private Integer versionNo;
    private String title;
    private String content;
    private String summary;
    private String coverImage;
    private String seoTitle;
    private String seoKeywords;
    private String seoDescription;
    private Long createdBy;
    private LocalDateTime createdAt;
}
