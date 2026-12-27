package com.quantaida.campus.module.activity.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
@TableName("biz_activity_signup")
public class ActivitySignup {
    @TableId(type = IdType.AUTO)
    private Long id;
    private Long tenantId;
    private Long activityId;
    private String activityName;
    private String signupNo;
    private Long userId;
    private String userName;
    private String userPhone;
    private String studentNo;
    private Integer companionCount;
    private String remark;
    private String status;
    private Integer waitlistNo;
    private BigDecimal feePaid;
    private String payStatus;
    private LocalDateTime checkinTime;
    private String reviewReason;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
}
