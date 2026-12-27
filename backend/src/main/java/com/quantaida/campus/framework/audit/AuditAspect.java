package com.quantaida.campus.framework.audit;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.quantaida.campus.common.AuthContext;
import com.quantaida.campus.common.LoginUser;
import com.quantaida.campus.framework.util.IpUtils;
import com.quantaida.campus.module.system.entity.SysAuditLog;
import com.quantaida.campus.module.system.service.AuditLogService;
import com.quantaida.campus.module.tenant.entity.PlatformAudit;
import com.quantaida.campus.module.tenant.service.PlatformAuditService;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;
import org.springframework.stereotype.Component;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import java.util.ArrayList;
import java.util.List;

@Aspect
@Component
@RequiredArgsConstructor
public class AuditAspect {
    private final AuditLogService auditLogService;
    private final PlatformAuditService platformAuditService;
    private final ObjectMapper objectMapper;

    @Around("@annotation(audit)")
    public Object around(ProceedingJoinPoint pjp, Audit audit) throws Throwable {
        HttpServletRequest request = null;
        ServletRequestAttributes attrs = (ServletRequestAttributes) RequestContextHolder.getRequestAttributes();
        if (attrs != null) {
            request = attrs.getRequest();
        }
        LoginUser user = AuthContext.get();
        String ip = IpUtils.clientIp(request);
        String argsSummary = summarize(pjp.getArgs());
        try {
            Object result = pjp.proceed();
            record(audit, user, ip, argsSummary, true, "成功");
            return result;
        } catch (Throwable t) {
            record(audit, user, ip, argsSummary, false, "失败：" + t.getMessage());
            throw t;
        }
    }

    private void record(Audit audit, LoginUser user, String ip, String detail, boolean success, String result) {
        Long tenantId = user == null ? 0L : user.getTenantId();
        String operatorName = user == null ? "未登录用户" : user.getUsername();
        Long operatorId = user == null ? 0L : user.getUserId();
        if (audit.platform()) {
            PlatformAudit pa = new PlatformAudit();
            pa.setOperatorId(operatorId);
            pa.setOperatorName(operatorName);
            pa.setTenantId(tenantId);
            pa.setModule(audit.module());
            pa.setAction(audit.action());
            pa.setDetail(detail);
            pa.setResult(success ? "成功" : "失败");
            pa.setIp(ip);
            platformAuditService.save(pa);
        } else {
            SysAuditLog log = new SysAuditLog();
            log.setTenantId(tenantId);
            log.setOperatorId(operatorId);
            log.setOperatorName(operatorName);
            log.setModule(audit.module());
            log.setAction(audit.action());
            log.setTarget(detail);
            log.setBeforeValue(null);
            log.setAfterValue(success ? truncate(detail) : null);
            log.setIp(ip);
            log.setResult(success ? "成功" : "失败");
            auditLogService.save(log);
        }
    }

    private String truncate(String s) {
        return s != null && s.length() > 400 ? s.substring(0, 400) : s;
    }

    private String summarize(Object[] args) {
        if (args == null || args.length == 0) {
            return "";
        }
        List<Object> safe = new ArrayList<>();
        for (Object a : args) {
            if (a == null) {
                continue;
            }
            String cn = a.getClass().getSimpleName();
            if (cn.contains("Request") || cn.contains("Response") || cn.contains("MultipartFile")) {
                continue;
            }
            safe.add(a);
        }
        try {
            String json = objectMapper.writeValueAsString(safe);
            // 脱敏：口令、密钥、令牌不落审计
            json = json.replaceAll("(?i)\"(password|oldPassword|newPassword|passwordHash|secretKey|accessKey|token|clientSecret)\"\\s*:\\s*\"[^\"]*\"", "\"$1\":\"***\"");
            return json.length() > 380 ? json.substring(0, 380) : json;
        } catch (Exception e) {
            return "";
        }
    }
}
