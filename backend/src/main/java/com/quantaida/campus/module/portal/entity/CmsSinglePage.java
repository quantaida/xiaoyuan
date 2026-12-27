package com.quantaida.campus.module.portal.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("cms_single_page")
public class CmsSinglePage {
    @TableId(type = IdType.AUTO)
    private Long id;
    private Long tenantId;
    private String pageCode;
    private String pageName;
    private String title;
    private String content;
    private String seoTitle;
    private String seoKeywords;
    private String seoDescription;
    private String status;
    private LocalDateTime publishedAt;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
    @TableLogic
    private Integer deleted;
}
