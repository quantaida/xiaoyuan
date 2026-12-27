package com.quantaida.campus.module.portal.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("cms_banner")
public class CmsBanner {
    @TableId(type = IdType.AUTO)
    private Long id;
    private Long tenantId;
    private String position;
    private String title;
    private String imageUrl;
    private String linkType;
    private String linkValue;
    private Integer sortNo;
    private LocalDateTime startTime;
    private LocalDateTime endTime;
    private Integer enabled;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
    @TableLogic
    private Integer deleted;
}
