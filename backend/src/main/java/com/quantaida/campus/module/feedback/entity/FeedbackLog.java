package com.quantaida.campus.module.feedback.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("biz_feedback_log")
public class FeedbackLog {
    @TableId(type = IdType.AUTO)
    private Long id;
    private Long tenantId;
    private Long feedbackId;
    private String action;
    private String fromStatus;
    private String toStatus;
    private Long operatorId;
    private String operatorName;
    private String content;
    private LocalDateTime createdAt;
}
