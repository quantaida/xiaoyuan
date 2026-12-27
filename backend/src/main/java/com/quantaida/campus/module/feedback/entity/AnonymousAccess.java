package com.quantaida.campus.module.feedback.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("biz_anonymous_access")
public class AnonymousAccess {
    @TableId(type = IdType.AUTO)
    private Long id;
    private Long tenantId;
    private Long feedbackId;
    private Long applicantId;
    private String applicantName;
    private String reason;
    private Long platformApproverId;
    private LocalDateTime platformApproveTime;
    private Long schoolApproverId;
    private LocalDateTime schoolApproveTime;
    private String status;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
}
