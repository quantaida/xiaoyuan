package com.quantaida.campus.module.system.service;

import com.quantaida.campus.module.system.entity.SysAuditLog;
import com.quantaida.campus.module.system.mapper.SysAuditLogMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class AuditLogService {
    private final SysAuditLogMapper mapper;

    public void save(SysAuditLog log) {
        if (log.getTenantId() == null) {
            log.setTenantId(0L);
        }
        mapper.insert(log);
    }

    public void security(Long tenantId, Long operatorId, String operatorName, String detail, String ip) {
        SysAuditLog log = new SysAuditLog();
        log.setTenantId(tenantId);
        log.setOperatorId(operatorId);
        log.setOperatorName(operatorName);
        log.setModule("安全审计");
        log.setAction("越权访问拦截");
        log.setTarget(detail);
        log.setResult("拦截");
        log.setIp(ip);
        mapper.insert(log);
    }
}
