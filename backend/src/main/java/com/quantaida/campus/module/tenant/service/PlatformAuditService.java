package com.quantaida.campus.module.tenant.service;

import com.quantaida.campus.module.tenant.entity.PlatformAudit;
import com.quantaida.campus.module.tenant.mapper.PlatformAuditMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class PlatformAuditService {
    private final PlatformAuditMapper mapper;

    public void save(PlatformAudit audit) {
        if (audit.getTenantId() == null) {
            audit.setTenantId(0L);
        }
        mapper.insert(audit);
    }
}
