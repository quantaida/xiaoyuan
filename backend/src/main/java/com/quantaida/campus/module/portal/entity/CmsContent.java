package com.quantaida.campus.module.portal.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("cms_content")
public class CmsContent {
    @TableId(type = IdType.AUTO)
    private Long id;
    private Long tenantId;
    private Long categoryId;
    private String title;
    private String summary;
    private String coverImage;
    private String content;
    private String author;
    private String source;
    private Integer topFlag;
    private String status;
    private LocalDateTime publishedAt;
    private LocalDateTime offlineAt;
    private LocalDateTime scheduledAt;
    private Integer sortNo;
    private Integer viewCount;
    private String seoTitle;
    private String seoKeywords;
    private String seoDescription;
    private String rejectReason;
    private Long createdBy;
    private Long updatedBy;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
    private Integer deleted;
}
