package com.quantaida.campus.module.system.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("sys_message")
public class SysMessage {
    @TableId(type = IdType.AUTO)
    private Long id;
    private Long tenantId;
    private Long receiverId;
    private String title;
    private String content;
    private String channel;
    private String nodeCode;
    private String bizNo;
    private Integer readFlag;
    private Integer retryCount;
    private String sendStatus;
    private String failReason;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
}
