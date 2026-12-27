package com.quantaida.campus.module.system.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.fasterxml.jackson.annotation.JsonIgnore;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("sys_message_channel")
public class SysMessageChannel {
    @TableId(type = IdType.AUTO)
    private Long id;
    private Long tenantId;
    private String channelType;
    private String provider;
    private Integer enabled;
    private String accessKey;
    @JsonIgnore
    private String secretKey;
    private String signName;
    private String templateCode;
    private String configJson;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
}
