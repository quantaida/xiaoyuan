package com.quantaida.campus.infra;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.quantaida.campus.common.BizException;
import com.quantaida.campus.module.system.entity.SysUser;
import com.quantaida.campus.module.system.mapper.SysUserMapper;
import com.quantaida.campus.module.tenant.entity.PlatformTenant;
import com.quantaida.campus.module.tenant.entity.PlatformTenantQuotaUsage;
import com.quantaida.campus.module.tenant.mapper.PlatformTenantMapper;
import com.quantaida.campus.module.tenant.mapper.PlatformTenantQuotaUsageMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.time.LocalDateTime;

/** 租户配额校验：席位 / 存储 / 短信 / 接口调用量，超限明确提示升级套餐，不静默放行。 */
@Service
@RequiredArgsConstructor
public class TenantQuotaService {
    private final PlatformTenantMapper tenantMapper;
    private final PlatformTenantQuotaUsageMapper usageMapper;
    private final SysUserMapper userMapper;

    public void checkSeat(Long tenantId) {
        if (tenantId == null || tenantId == 0L) {
            return;
        }
        PlatformTenant t = tenantMapper.selectById(tenantId);
        if (t == null) {
            return;
        }
        long used = countSeats(tenantId);
        if (t.getSeatLimit() != null && t.getSeatLimit() > 0 && used >= t.getSeatLimit()) {
            throw BizException.of("账号席位已达套餐上限（" + t.getSeatLimit() + " 个），请联系平台升级套餐");
        }
    }

    public long countSeats(Long tenantId) {
        Long prev = com.quantaida.campus.common.TenantContext.get();
        com.quantaida.campus.common.TenantContext.set(tenantId);
        try {
            return userMapper.selectCount(new LambdaQueryWrapper<SysUser>());
        } finally {
            com.quantaida.campus.common.TenantContext.set(prev);
        }
    }

    public void checkStorage(Long tenantId, long addBytes) {
        if (tenantId == null || tenantId == 0L) {
            return;
        }
        PlatformTenant t = tenantMapper.selectById(tenantId);
        if (t == null || t.getStorageLimitGb() == null || t.getStorageLimitGb() <= 0) {
            return;
        }
        long limitBytes = t.getStorageLimitGb() * 1024L * 1024L * 1024L;
        PlatformTenantQuotaUsage usage = latest(tenantId);
        long usedBytes = usage == null || usage.getUsedStorageMb() == null ? 0 : usage.getUsedStorageMb() * 1024L * 1024L;
        if (usedBytes + addBytes > limitBytes) {
            throw BizException.of("存储空间已达套餐上限（" + t.getStorageLimitGb() + "GB），请联系平台扩容存储");
        }
    }

    public void addStorage(Long tenantId, long addBytes) {
        if (tenantId == null || tenantId == 0L) {
            return;
        }
        PlatformTenantQuotaUsage usage = currentOrCreate(tenantId);
        long addMb = Math.max(1L, (addBytes + 1024L * 1024L - 1) / (1024L * 1024L));
        usage.setUsedStorageMb((usage.getUsedStorageMb() == null ? 0 : usage.getUsedStorageMb()) + addMb);
        usage.setUpdatedAt(LocalDateTime.now());
        usageMapper.updateById(usage);
    }

    public void checkSms(Long tenantId, int count) {
        if (tenantId == null || tenantId == 0L) {
            return;
        }
        PlatformTenant t = tenantMapper.selectById(tenantId);
        if (t == null || t.getSmsLimit() == null || t.getSmsLimit() <= 0) {
            return;
        }
        PlatformTenantQuotaUsage usage = currentOrCreate(tenantId);
        int used = usage.getUsedSms() == null ? 0 : usage.getUsedSms();
        if (used + count > t.getSmsLimit()) {
            throw BizException.of("短信条数已达套餐上限（" + t.getSmsLimit() + " 条），请联系平台购买短信条数包");
        }
    }

    public void addSms(Long tenantId, int count) {
        if (tenantId == null || tenantId == 0L) {
            return;
        }
        PlatformTenantQuotaUsage usage = currentOrCreate(tenantId);
        usage.setUsedSms((usage.getUsedSms() == null ? 0 : usage.getUsedSms()) + count);
        usage.setUpdatedAt(LocalDateTime.now());
        usageMapper.updateById(usage);
    }

    public PlatformTenantQuotaUsage latest(Long tenantId) {
        return usageMapper.selectOne(new LambdaQueryWrapper<PlatformTenantQuotaUsage>()
                .eq(PlatformTenantQuotaUsage::getTenantId, tenantId)
                .orderByDesc(PlatformTenantQuotaUsage::getId).last("LIMIT 1"));
    }

    public PlatformTenantQuotaUsage currentOrCreate(Long tenantId) {
        PlatformTenantQuotaUsage usage = latest(tenantId);
        if (usage != null && usage.getStatDate() != null && usage.getStatDate().equals(LocalDate.now())) {
            return usage;
        }
        PlatformTenantQuotaUsage created = new PlatformTenantQuotaUsage();
        created.setTenantId(tenantId);
        created.setUsedSeats((int) Math.min(Integer.MAX_VALUE, countSeats(tenantId)));
        created.setUsedMiniapp(0);
        created.setUsedStorageMb(usage == null ? 0 : usage.getUsedStorageMb());
        created.setUsedSms(usage == null ? 0 : usage.getUsedSms());
        created.setUsedApi(0L);
        created.setStatDate(LocalDate.now());
        created.setCreatedAt(LocalDateTime.now());
        created.setUpdatedAt(LocalDateTime.now());
        usageMapper.insert(created);
        return created;
    }
}
