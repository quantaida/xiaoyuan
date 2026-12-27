package com.quantaida.campus.module.repair.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("biz_repair_dispatch_rule")
public class RepairDispatchRule {
    @TableId(type = IdType.AUTO)
    private Long id;
    private Long tenantId;
    private String building;
    private String faultType;
    private Long workerId;
    private Integer priority;
    private Integer enabled;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
}
