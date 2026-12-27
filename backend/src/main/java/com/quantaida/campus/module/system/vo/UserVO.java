package com.quantaida.campus.module.system.vo;

import lombok.Data;

import java.time.LocalDateTime;

@Data
public class UserVO {
    private Long id;
    private String username;
    private String realName;
    private String phone;
    private String email;
    private String avatar;
    private String userType;
    private Long orgId;
    private String orgName;
    private Long campusId;
    private String studentNo;
    private String certLast4;
    private Integer certified;
    private Integer status;
    private String workStatus;
    private String skills;
    private Integer maxOrders;
    private String passwordSet;
    private Integer mustChangePwd;
    private LocalDateTime lastLoginAt;
    private LocalDateTime createdAt;
    private java.util.List<String> roleNames;
    private java.util.List<Long> roleIds;
}
