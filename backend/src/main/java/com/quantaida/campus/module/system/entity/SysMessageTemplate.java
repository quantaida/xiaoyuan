package com.quantaida.campus.module.system.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("sys_message_template")
public class SysMessageTemplate {
    @TableId(type = IdType.AUTO)
    private Long id;
    private Long tenantId;
    private String nodeCode;
    private String nodeName;
    private String channel;
    private String templateCode;
    private String templateContent;
    private Integer enabled;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
    @TableLogic
    private Integer deleted;
}
