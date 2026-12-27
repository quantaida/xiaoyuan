package com.quantaida.campus.module.tenant.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("platform_param")
public class PlatformParam {
    @TableId(type = IdType.AUTO)
    private Long id;
    private Integer paramGroup;
    private String paramGroupName;
    private String paramKey;
    private String paramValue;
    private String valueType;
    private String description;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
}
