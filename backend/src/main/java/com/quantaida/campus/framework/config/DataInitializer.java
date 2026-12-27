package com.quantaida.campus.framework.config;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.quantaida.campus.common.TenantContext;
import com.quantaida.campus.module.system.entity.SysRole;
import com.quantaida.campus.module.system.entity.SysUser;
import com.quantaida.campus.module.system.entity.SysUserRole;
import com.quantaida.campus.module.system.mapper.SysRoleMapper;
import com.quantaida.campus.module.system.mapper.SysUserMapper;
import com.quantaida.campus.module.system.mapper.SysUserRoleMapper;
import com.quantaida.campus.module.tenant.entity.PlatformTenant;
import com.quantaida.campus.module.tenant.mapper.PlatformTenantMapper;
import com.quantaida.campus.module.tenant.service.TenantInitService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.util.List;

/** 启动时幂等补齐平台与已有学校的默认数据（角色、菜单、参数、字典、门户、管理员角色映射）。 */
@Slf4j
@Component
@RequiredArgsConstructor
public class DataInitializer implements ApplicationRunner {
    private final TenantInitService initService;
    private final PlatformTenantMapper tenantMapper;
    private final SysUserMapper userMapper;
    private final SysRoleMapper roleMapper;
    private final SysUserRoleMapper userRoleMapper;

    @Override
    public void run(ApplicationArguments args) {
        try {
            initService.initializePlatformDefaults();
            TenantContext.set(0L);
            try {
                linkPlatformAdmin();
            } finally {
                TenantContext.clear();
            }
            List<PlatformTenant> tenants = tenantMapper.selectList(new LambdaQueryWrapper<PlatformTenant>().eq(PlatformTenant::getArchiveStatus, 0));
            for (PlatformTenant t : tenants) {
                try {
                    initService.initializeTenant(t.getId(), t.getSchoolName());
                } catch (Exception e) {
                    log.error("campus. 初始化学校默认数据失败 tenant={}", t.getId(), e);
                }
            }
            log.info("campus. 默认数据初始化完成，学校数={}", tenants.size());
        } catch (Exception e) {
            log.error("campus. 默认数据初始化失败", e);
        } finally {
            TenantContext.clear();
        }
    }

    private void linkPlatformAdmin() {
        SysUser system = userMapper.selectOne(new LambdaQueryWrapper<SysUser>().eq(SysUser::getUsername, "system").last("LIMIT 1"));
        SysRole superRole = roleMapper.selectOne(new LambdaQueryWrapper<SysRole>()
                .eq(SysRole::getRoleSide, "PLATFORM").eq(SysRole::getRoleCode, "PLATFORM_SUPER").last("LIMIT 1"));
        if (system == null || superRole == null) {
            return;
        }
        Long linked = userRoleMapper.selectCount(new LambdaQueryWrapper<SysUserRole>()
                .eq(SysUserRole::getUserId, system.getId()).eq(SysUserRole::getRoleId, superRole.getId()));
        if (linked == null || linked == 0) {
            SysUserRole ur = new SysUserRole();
            ur.setTenantId(0L);
            ur.setUserId(system.getId());
            ur.setRoleId(superRole.getId());
            ur.setCreatedAt(LocalDateTime.now());
            userRoleMapper.insert(ur);
        }
    }
}
