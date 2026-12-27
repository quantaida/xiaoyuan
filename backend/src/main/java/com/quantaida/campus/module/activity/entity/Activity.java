package com.quantaida.campus.module.activity.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
@TableName("biz_activity")
public class Activity {
    @TableId(type = IdType.AUTO)
    private Long id;
    private Long tenantId;
    private String activityName;
    private Long organizerId;
    private String organizerName;
    private String coverImage;
    private String location;
    private LocalDateTime startTime;
    private LocalDateTime endTime;
    private LocalDateTime signupDeadline;
    private Integer quota;
    private Integer needReview;
    private BigDecimal fee;
    private Integer allowCompanion;
    private Integer maxCompanion;
    private Integer signupCount;
    private Integer waitlistCount;
    private String checkinMode;
    private String description;
    private String safetyPlanUrl;
    private Integer expectedPeople;
    private String status;
    private String rejectReason;
    private String cancelReason;
    private String cancelApplyReason;
    private Long cancelApplicantId;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
    @TableLogic
    private Integer deleted;
}
