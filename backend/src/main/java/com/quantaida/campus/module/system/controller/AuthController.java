package com.quantaida.campus.module.system.controller;

import com.quantaida.campus.common.AuthContext;
import com.quantaida.campus.common.LoginUser;
import com.quantaida.campus.common.PageResult;
import com.quantaida.campus.common.R;
import com.quantaida.campus.framework.security.CaptchaService;
import com.quantaida.campus.framework.util.IpUtils;
import com.quantaida.campus.module.system.dto.AuthDtos;
import com.quantaida.campus.module.system.entity.SysLoginLog;
import com.quantaida.campus.module.system.service.AuthService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RestController
@RequestMapping("/api/auth")
@RequiredArgsConstructor
public class AuthController {
    private final AuthService authService;

    @GetMapping("/health")
    public R<Map<String, Object>> health() {
        return R.ok(Map.of("status", "运行中", "service", "校园综合服务平台"));
    }

    @GetMapping("/captcha")
    public R<CaptchaService.Captcha> captcha(@RequestParam(required = false) String scope) {
        return R.ok(authService.captcha(scope));
    }

    @GetMapping("/tenants")
    public R<PageResult<Map<String, Object>>> tenants(@RequestParam(required = false) String keyword,
                                                      @RequestParam(defaultValue = "1") int page,
                                                      @RequestParam(defaultValue = "20") int size) {
        return R.ok(authService.schoolOptions(keyword, page, size));
    }

    @PostMapping("/platform/login")
    public R<Map<String, Object>> platformLogin(@Valid @RequestBody AuthDtos.LoginRequest req, HttpServletRequest request) {
        return R.ok(authService.platformLogin(req, IpUtils.clientIp(request), request.getHeader("User-Agent")));
    }

    @PostMapping("/tenant/login")
    public R<Map<String, Object>> tenantLogin(@Valid @RequestBody AuthDtos.LoginRequest req, HttpServletRequest request) {
        return R.ok(authService.tenantLogin(req, IpUtils.clientIp(request), request.getHeader("User-Agent")));
    }

    @PostMapping("/forgot")
    public R<Void> forgot(@RequestBody AuthDtos.ForgotRequest req) {
        authService.forgotPassword(req);
        return R.ok();
    }

    @PostMapping("/logout")
    public R<Void> logout(@RequestHeader(value = "Authorization", required = false) String auth) {
        LoginUser lu = AuthContext.get();
        String token = auth != null && auth.startsWith("Bearer ") ? auth.substring(7) : null;
        authService.logout(lu, token);
        return R.ok();
    }

    @GetMapping("/me")
    public R<Map<String, Object>> me() {
        return R.ok(authService.me(AuthContext.require()));
    }

    @PostMapping("/change-password")
    public R<Map<String, Object>> changePassword(@Valid @RequestBody AuthDtos.ChangePasswordRequest req, HttpServletRequest request) {
        authService.changePassword(AuthContext.require(), req, IpUtils.clientIp(request));
        return R.ok(Map.of("message", "密码修改成功，请重新登录"));
    }

    @PutMapping("/profile")
    public R<Map<String, Object>> updateProfile(@RequestBody AuthDtos.ProfileRequest req) {
        return R.ok(authService.updateProfile(AuthContext.require(), req));
    }

    @GetMapping("/login-logs")
    public R<PageResult<SysLoginLog>> loginLogs(@RequestParam(defaultValue = "1") int page,
                                                @RequestParam(defaultValue = "20") int size) {
        return R.ok(authService.loginLogs(AuthContext.require(), page, size));
    }

    @PostMapping("/login-logs/{id}/kick")
    public R<Void> kick(@PathVariable Long id) {
        authService.kickSession(AuthContext.require(), id);
        return R.ok();
    }
}
