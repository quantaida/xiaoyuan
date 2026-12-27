package com.quantaida.campus.common;

import lombok.Data;

import java.util.HashSet;
import java.util.Set;

@Data
public class LoginUser {
    private Long userId;
    private Long tenantId;
    private Long homeTenantId;
    private String tenantName;
    private String username;
    private String realName;
    private String userType;
    private Long orgId;
    private Long campusId;
    private boolean platform;
    private boolean readOnly;
    private boolean mustChangePwd;
    private String dataScope;
    private Set<String> roles = new HashSet<>();
    private Set<String> roleNames = new HashSet<>();
    private Set<String> permissions = new HashSet<>();
    private String token;
    private Long loginLogId;
}
