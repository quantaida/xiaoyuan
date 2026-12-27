package com.quantaida.campus.module.flea.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("biz_flea_report")
public class FleaReport {
    @TableId(type = IdType.AUTO)
    private Long id;
    private Long tenantId;
    private Long itemId;
    private Long reporterId;
    private String reporterName;
    private String reason;
    private String detail;
    private String status;
    private String handleResult;
    private Long handlerId;
    private String handlerName;
    private LocalDateTime handledAt;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
}
