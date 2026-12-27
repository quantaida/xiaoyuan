package com.quantaida.campus.module.flea.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("biz_flea_message")
public class FleaMessage {
    @TableId(type = IdType.AUTO)
    private Long id;
    private Long tenantId;
    private Long itemId;
    private Long userId;
    private String userName;
    private String content;
    private LocalDateTime createdAt;
    @TableLogic
    private Integer deleted;
}
