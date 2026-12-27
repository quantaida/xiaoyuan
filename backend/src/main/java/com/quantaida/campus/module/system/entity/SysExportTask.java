package com.quantaida.campus.module.system.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("sys_export_task")
public class SysExportTask {
    @TableId(type = IdType.AUTO)
    private Long id;
    private Long tenantId;
    private String module;
    private String fileName;
    private String filePath;
    private String status;
    private Long totalCount;
    private String paramsJson;
    private String failReason;
    private Integer notifyFlag;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
}
