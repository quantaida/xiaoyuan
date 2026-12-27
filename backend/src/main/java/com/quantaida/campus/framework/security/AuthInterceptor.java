package com.quantaida.campus.framework.security;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.quantaida.campus.common.AuthContext;
import com.quantaida.campus.common.LoginUser;
import com.quantaida.campus.common.R;
import com.quantaida.campus.common.TenantContext;
import com.quantaida.campus.framework.util.IpUtils;
import com.quantaida.campus.module.system.entity.SysAuditLog;
import com.quantaida.campus.module.system.service.AuditLogService;
import com.quantaida.campus.module.system.service.PlatformAuditServiceHolder;
import com.quantaida.campus.module.tenant.entity.PlatformTenant;
import com.quantaida.campus.module.tenant.mapper.PlatformTenantMapper;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerInterceptor;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.Set;

@Component
@RequiredArgsConstructor
public class AuthInterceptor implements HandlerInterceptor {
    private final SessionService sessionService;
    private final PlatformTenantMapper tenantMapper;
    private final AuditLogService auditLogService;
    private final PlatformAuditServiceHolder platformAudit;
    private final StringRedisTemplate redis;
    private final ObjectMapper objectMapper;

    private static final Set<String> MUST_CHANGE_ALLOW = Set.of(
            "/api/auth/change-password", "/api/auth/logout", "/api/auth/me");

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) throws Exception {
        if ("OPTIONS".equalsIgnoreCase(request.getMethod())) {
            return true;
        }
        String token = resolveToken(request);
        if (token == null) {
            return reject(response, 401, "登录已失效，请重新登录");
        }
        LoginUser user = sessionService.get(token);
        if (user == null) {
            return reject(response, 401, "登录已失效，请重新登录");
        }
        AuthContext.set(user);
        TenantContext.set(user.getTenantId());

        String uri = request.getRequestURI();
        String method = request.getMethod().toUpperCase();
        String ip = IpUtils.clientIp(request);

        // 首登强制改密：未改密只能访问改密相关接口
        if (user.isMustChangePwd() && !user.isReadOnly() && !MUST_CHANGE_ALLOW.contains(uri)) {
            return reject(response, 403, "首次登录请先修改初始密码");
        }

        // 平台路由与学校路由彻底分离
        if (uri.startsWith("/api/platform/")) {
            if (!user.isPlatform()) {
                auditLogService.security(user.getTenantId(), user.getUserId(), user.getUsername(),
                        "学校账号访问平台接口：" + uri, ip);
                return reject(response, 403, "无权访问平台运营端");
            }
            if (user.isReadOnly() && !uri.equals("/api/platform/view/exit")) {
                platformAudit.record(user, "只读视图", "越权访问", "只读会话访问平台接口：" + uri, ip, false);
                return reject(response, 403, "当前为平台只读查看，不可操作");
            }
        }
        if (uri.startsWith("/api/tenant/")) {
            if (user.isPlatform() && !user.isReadOnly()) {
                platformAudit.record(user, "访问控制", "越权访问", "平台账号直接访问学校接口：" + uri, ip, false);
                return reject(response, 403, "平台账号不可直接访问学校后台");
            }
            if (user.isReadOnly() && !"GET".equals(method)) {
                platformAudit.record(user, "只读视图", "写操作拦截", "只读会话发起写请求：" + method + " " + uri, ip, false);
                return reject(response, 403, "当前为平台只读查看，不可操作");
            }
        }

        // 学校租户生命周期与接口配额校验（平台只读视图不拦截）
        if (isTenantUser(user) && !user.isReadOnly() && uri.startsWith("/api/tenant/")) {
            PlatformTenant tenant = tenantMapper.selectById(user.getTenantId());
            if (tenant == null || "停用".equals(tenant.getStatus()) || "到期".equals(tenant.getStatus())) {
                return reject(response, 403, "该校服务已暂停，请联系学校管理员");
            }
            if ("欠费".equals(tenant.getStatus()) && !"GET".equals(method)) {
                return reject(response, 403, "学校当前处于欠费状态，仅可查看，请联系平台续费");
            }
            if (tenant.getApiLimit() != null && tenant.getApiLimit() > 0) {
                String key = "campus:" + user.getTenantId() + ":api:" + LocalDate.now().format(DateTimeFormatter.BASIC_ISO_DATE);
                Long used = redis.opsForValue().increment(key);
                if (used != null && used == 1) {
                    redis.expire(key, Duration.ofDays(2));
                }
                if (used != null && used > tenant.getApiLimit()) {
                    return reject(response, 429, "接口调用量已达套餐上限，请联系平台升级套餐");
                }
            }
        }
        return true;
    }

    private boolean isTenantUser(LoginUser user) {
        return !user.isPlatform() || user.isReadOnly();
    }

    private String resolveToken(HttpServletRequest request) {
        String auth = request.getHeader("Authorization");
        if (auth != null && auth.startsWith("Bearer ")) {
            return auth.substring(7).trim();
        }
        String token = request.getHeader("token");
        if (token != null && !token.isBlank()) {
            return token.trim();
        }
        return request.getParameter("token");
    }

    private boolean reject(HttpServletResponse response, int code, String msg) throws Exception {
        response.setStatus(code);
        response.setCharacterEncoding(StandardCharsets.UTF_8.name());
        response.setContentType("application/json;charset=UTF-8");
        response.getWriter().write(objectMapper.writeValueAsString(R.fail(code, msg)));
        return false;
    }

    @Override
    public void afterCompletion(HttpServletRequest request, HttpServletResponse response, Object handler, Exception ex) {
        AuthContext.clear();
        TenantContext.clear();
    }
}
