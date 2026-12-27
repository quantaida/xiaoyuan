package com.quantaida.campus.module.system.dto;

import jakarta.validation.constraints.NotBlank;
import lombok.Data;

public class AuthDtos {
    @Data
    public static class LoginRequest {
        private Long tenantId;
        @NotBlank(message = "请输入账号")
        private String username;
        @NotBlank(message = "请输入密码")
        private String password;
        private String captchaId;
        private String captchaCode;
        private Boolean rememberMe;
    }

    @Data
    public static class ChangePasswordRequest {
        @NotBlank(message = "请输入原密码")
        private String oldPassword;
        @NotBlank(message = "请输入新密码")
        private String newPassword;
    }

    @Data
    public static class ProfileRequest {
        private String realName;
        private String phone;
        private String email;
        private String avatar;
        private String language;
        private String theme;
    }

    @Data
    public static class ForgotRequest {
        private Long tenantId;
        private String username;
        private String phone;
        private String captchaId;
        private String captchaCode;
    }

    @Data
    public static class ResetRequest {
        private String resetToken;
        @NotBlank(message = "请输入新密码")
        private String newPassword;
    }
}
