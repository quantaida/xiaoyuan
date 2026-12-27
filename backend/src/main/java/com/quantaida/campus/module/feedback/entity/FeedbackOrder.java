package com.quantaida.campus.module.feedback.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("biz_feedback_order")
public class FeedbackOrder {
    @TableId(type = IdType.AUTO)
    private Long id;
    private Long tenantId;
    private String feedbackNo;
    private String queryCode;
    private String feedbackType;
    private String involvedDept;
    private String content;
    private String photos;
    private Integer anonymous;
    private String contactPhone;
    private String contactName;
    private Long submitterId;
    private String submitterName;
    private String status;
    private Long accepterId;
    private String accepterName;
    private LocalDateTime acceptTime;
    private String assignDept;
    private Long assignDeptId;
    private LocalDateTime assignDeadline;
    private String replyContent;
    private LocalDateTime replyTime;
    private String replyBy;
    private String revisitSatisfaction;
    private String revisitContent;
    private LocalDateTime revisitTime;
    private String revisitBy;
    private String closeReason;
    private Integer overdueFlag;
    private Integer escalateFlag;
    private Integer reminded;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
    @TableLogic
    private Integer deleted;
}
