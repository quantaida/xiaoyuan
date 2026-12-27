package com.quantaida.campus.module.portal.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("cms_lead")
public class CmsLead {
    @TableId(type = IdType.AUTO)
    private Long id;
    private Long tenantId;
    private String leadName;
    private String phone;
    private String leadType;
    private String content;
    private String sourcePage;
    private String status;
    private Long handlerId;
    private String handlerName;
    private String handleRemark;
    private Long feedbackId;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
    @TableLogic
    private Integer deleted;
}
