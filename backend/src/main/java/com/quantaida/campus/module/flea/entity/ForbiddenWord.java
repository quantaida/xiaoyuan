package com.quantaida.campus.module.flea.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("biz_forbidden_word")
public class ForbiddenWord {
    @TableId(type = IdType.AUTO)
    private Long id;
    private Long tenantId;
    private String word;
    private String category;
    private Integer enabled;
    private LocalDateTime createdAt;
}
