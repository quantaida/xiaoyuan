package com.quantaida.campus.module.system.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("sys_file")
public class SysFile {
    @TableId(type = IdType.AUTO)
    private Long id;
    private Long tenantId;
    private String fileName;
    private String originalName;
    private String path;
    private String url;
    private String module;
    private Long sizeBytes;
    private String contentType;
    private LocalDateTime createdAt;
    @TableLogic
    private Integer deleted;
}
