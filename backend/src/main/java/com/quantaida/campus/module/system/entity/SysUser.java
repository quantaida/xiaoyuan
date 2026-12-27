package com.quantaida.campus.module.system.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import com.fasterxml.jackson.annotation.JsonIgnore;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("sys_user")
public class SysUser {
    @TableId(type = IdType.AUTO)
    private Long id;
    private Long tenantId;
    private String username;
    @JsonIgnore
    private String passwordHash;
    private String realName;
    private String phone;
    private String email;
    private String avatar;
    private String userType;
    private Long orgId;
    private Long campusId;
    private String studentNo;
    private String certLast4;
    private Integer certified;
    private Integer banned;
    private Integer status;
    private Integer mustChangePwd;
    private String workStatus;
    private String skills;
    private Integer maxOrders;
    private String language;
    private String theme;
    private LocalDateTime lastLoginAt;
    private String lastLoginIp;
    private LocalDateTime pwdUpdatedAt;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
    @TableLogic
    private Integer deleted;
}
