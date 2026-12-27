package com.quantaida.campus.module.settlement.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("biz_evaluation")
public class Evaluation {
    @TableId(type = IdType.AUTO)
    private Long id;
    private Long tenantId;
    private String bizType;
    private Long bizId;
    private String bizNo;
    private Long evaluatorId;
    private String evaluatorName;
    private Integer score;
    private String satisfaction;
    private String tags;
    private String content;
    private Integer anonymous;
    private String status;
    private String hideReason;
    private String hiddenBy;
    private LocalDateTime hiddenAt;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
}
