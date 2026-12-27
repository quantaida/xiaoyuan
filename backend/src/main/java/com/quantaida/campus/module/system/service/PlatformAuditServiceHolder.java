package com.quantaida.campus.module.system.service;

import com.quantaida.campus.common.LoginUser;
import com.quantaida.campus.module.tenant.entity.PlatformAudit;
import com.quantaida.campus.module.tenant.service.PlatformAuditService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class PlatformAuditServiceHolder {
    private final PlatformAuditService platformAuditService;

    public void record(LoginUser user, String module, String action, String detail, String ip, boolean success) {
        PlatformAudit audit = new PlatformAudit();
        audit.setOperatorId(user == null ? 0L : user.getUserId());
        audit.setOperatorName(user == null ? "未登录用户" : user.getUsername());
        audit.setTenantId(user == null ? 0L : user.getTenantId());
        audit.setModule(module);
        audit.setAction(action);
        audit.setDetail(detail != null && detail.length() > 500 ? detail.substring(0, 500) : detail);
        audit.setResult(success ? "成功" : "失败");
        audit.setIp(ip);
        platformAuditService.save(audit);
    }
}
