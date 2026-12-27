package com.quantaida.campus.module.system.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("sys_param")
public class SysParam {
    @TableId(type = IdType.AUTO)
    private Long id;
    private Long tenantId;
    private String paramGroup;
    private String paramKey;
    private String paramValue;
    private String valueType;
    private String description;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
}
