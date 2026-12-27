package com.quantaida.campus.module.system.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.quantaida.campus.common.*;
import com.quantaida.campus.framework.security.CaptchaService;
import com.quantaida.campus.framework.security.PasswordPolicy;
import com.quantaida.campus.framework.security.SessionService;
import com.quantaida.campus.module.system.dto.AuthDtos;
import com.quantaida.campus.module.system.entity.*;
import com.quantaida.campus.module.system.mapper.*;
import com.quantaida.campus.module.tenant.entity.PlatformParam;
import com.quantaida.campus.module.tenant.entity.PlatformTenant;
import com.quantaida.campus.module.tenant.mapper.PlatformParamMapper;
import com.quantaida.campus.module.tenant.mapper.PlatformTenantMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.*;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class AuthService {
    private final SysUserMapper userMapper;
    private final SysRoleMapper roleMapper;
    private final SysUserRoleMapper userRoleMapper;
    private final SysRoleMenuMapper roleMenuMapper;
    private final SysMenuMapper menuMapper;
    private final SysLoginLogMapper loginLogMapper;
    private final SysPwdHistoryMapper pwdHistoryMapper;
    private final PlatformTenantMapper tenantMapper;
    private final PlatformParamMapper platformParamMapper;
    private final PasswordEncoder passwordEncoder;
    private final PasswordPolicy passwordPolicy;
    private final CaptchaService captchaService;
    private final SessionService sessionService;
    private final AuditLogService auditLogService;
    private final PlatformAuditServiceHolder platformAudit;
    private final StringRedisTemplate redis;

    private String platformParam(String key, String defaultValue) {
        PlatformParam p = platformParamMapper.selectOne(new LambdaQueryWrapper<PlatformParam>()
                .eq(PlatformParam::getParamKey, key).last("LIMIT 1"));
        return p == null || p.getParamValue() == null || p.getParamValue().isBlank() ? defaultValue : p.getParamValue();
    }

    public CaptchaService.Captcha captcha(String scope) {
        String safeScope = "platform".equalsIgnoreCase(scope) || scope == null || scope.isBlank() ? "0" : scope.replaceAll("[^0-9]", "");
        if (safeScope.isEmpty()) {
            safeScope = "0";
        }
        return captchaService.create(safeScope);
    }

    /** 学校登录页下拉：只返回学校标识与名称，不返回租户编码。 */
    public PageResult<Map<String, Object>> schoolOptions(String keyword, int page, int size) {
        int p = Math.max(page, 1);
        int s = Math.min(Math.max(size, 1), 20);
        List<PlatformTenant> list = tenantMapper.selectEnabledForLogin(keyword, (p - 1) * s, s);
        long total = tenantMapper.countEnabledForLogin(keyword);
        List<Map<String, Object>> out = new ArrayList<>();
        for (PlatformTenant t : list) {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("id", t.getId());
            m.put("schoolName", t.getSchoolName());
            out.add(m);
        }
        return PageResult.of(out, total, p, s);
    }

    public Map<String, Object> platformLogin(AuthDtos.LoginRequest req, String ip, String userAgent) {
        return doLogin(req, 0L, true, ip, userAgent);
    }

    public Map<String, Object> tenantLogin(AuthDtos.LoginRequest req, String ip, String userAgent) {
        if (req.getTenantId() == null) {
            throw BizException.of("请先选择所属学校");
        }
        return doLogin(req, req.getTenantId(), false, ip, userAgent);
    }

    private Map<String, Object> doLogin(AuthDtos.LoginRequest req, long tenantId, boolean platform, String ip, String userAgent) {
        String scope = String.valueOf(tenantId);
        boolean captchaEnabled = !"false".equalsIgnoreCase(platformParam("security.captcha_enabled", "true"));
        if (captchaEnabled) {
            if (req.getCaptchaCode() == null || req.getCaptchaCode().isBlank()) {
                throw BizException.of("请输入图形验证码");
            }
            if (!captchaService.verify(scope, req.getCaptchaId(), req.getCaptchaCode())) {
                throw BizException.of("验证码错误或已过期");
            }
        }
        String failKey = "campus:" + scope + ":login:fail:" + req.getUsername() + ":" + ip;
        int maxFail = parseInt(platformParam("security.login_fail_max", "5"), 5);
        int lockMinutes = parseInt(platformParam("security.login_lock_minutes", "15"), 15);
        String failStr = redis.opsForValue().get(failKey);
        if (failStr != null && Integer.parseInt(failStr) >= maxFail) {
            throw BizException.tooMany("登录失败次数过多，请 " + lockMinutes + " 分钟后再试");
        }
        TenantContext.set(tenantId);
        try {
            if (!platform) {
                PlatformTenant tenant = tenantMapper.selectById(tenantId);
                if (tenant == null || tenant.getArchiveStatus() != null && tenant.getArchiveStatus() == 1) {
                    throw BizException.of("请先选择所属学校");
                }
                if ("停用".equals(tenant.getStatus()) || "到期".equals(tenant.getStatus())) {
                    throw BizException.forbidden("该校服务已暂停，请联系学校管理员");
                }
                if (!List.of("试用", "正常", "欠费").contains(tenant.getStatus())) {
                    throw BizException.forbidden("该校服务已暂停，请联系学校管理员");
                }
            }
            SysUser user = userMapper.selectOne(new LambdaQueryWrapper<SysUser>()
                    .eq(SysUser::getUsername, req.getUsername()).last("LIMIT 1"));
            boolean ok = user != null && user.getStatus() != null && user.getStatus() == 1
                    && user.getBanned() != null && user.getBanned() == 0
                    && passwordEncoder.matches(req.getPassword(), user.getPasswordHash());
            if (!ok) {
                Long count = redis.opsForValue().increment(failKey);
                if (count != null && count == 1) {
                    redis.expire(failKey, Duration.ofMinutes(lockMinutes));
                }
                writeLoginLog(tenantId, user == null ? null : user.getId(), req.getUsername(),
                        platform ? "平台端" : "学校端", ip, userAgent, 0, "账号或密码错误", null);
                if (count != null && count >= maxFail) {
                    redis.expire(failKey, Duration.ofMinutes(lockMinutes));
                }
                throw new BizException(401, "账号或密码错误");
            }
            redis.delete(failKey);
            LoginUser lu = buildLoginUser(user, tenantId, platform);
            String token = SessionService.newToken(platform ? 0 : tenantId);
            lu.setToken(token);
            // 先写登录日志拿到日志标识，再保存会话
            SysLoginLog log = writeLoginLog(tenantId, user.getId(), user.getUsername(),
                    platform ? "平台端" : "学校端", ip, userAgent, 1, null, token);
            lu.setLoginLogId(log.getId());
            if (platform) {
                PlatformTenant t = tenantMapper.selectById(tenantId);
                lu.setTenantName(t == null ? null : t.getSchoolName());
            }
            sessionService.save(lu);
            user.setLastLoginAt(LocalDateTime.now());
            user.setLastLoginIp(ip);
            userMapper.updateById(user);

            Map<String, Object> result = new LinkedHashMap<>();
            result.put("token", token);
            result.put("mustChangePwd", user.getMustChangePwd() != null && user.getMustChangePwd() == 1);
            result.put("platform", platform);
            result.put("user", safeUser(user, lu));
            result.put("roles", lu.getRoleNames());
            result.put("permissions", lu.getPermissions());
            result.put("dataScope", lu.getDataScope());
            result.put("menus", menusOf(lu));
            return result;
        } finally {
            TenantContext.clear();
        }
    }

    private LoginUser buildLoginUser(SysUser user, long tenantId, boolean platform) {
        LoginUser lu = new LoginUser();
        lu.setUserId(user.getId());
        lu.setTenantId(tenantId);
        lu.setHomeTenantId(platform ? 0L : tenantId);
        lu.setUsername(user.getUsername());
        lu.setRealName(user.getRealName());
        lu.setUserType(user.getUserType());
        lu.setOrgId(user.getOrgId());
        lu.setCampusId(user.getCampusId());
        lu.setPlatform(platform);
        lu.setReadOnly(false);
        lu.setMustChangePwd(user.getMustChangePwd() != null && user.getMustChangePwd() == 1);
        List<SysUserRole> urs = userRoleMapper.selectList(new LambdaQueryWrapper<SysUserRole>().eq(SysUserRole::getUserId, user.getId()));
        Set<Long> roleIds = urs.stream().map(SysUserRole::getRoleId).collect(Collectors.toSet());
        String dataScope = "本人";
        if (!roleIds.isEmpty()) {
            List<SysRole> roles = roleMapper.selectBatchIds(roleIds);
            for (SysRole r : roles) {
                if (r.getStatus() == null || r.getStatus() != 1) {
                    continue;
                }
                lu.getRoleNames().add(r.getRoleName());
                if (platform && !"PLATFORM".equals(r.getRoleSide())) {
                    continue;
                }
                if (!platform && "PLATFORM".equals(r.getRoleSide())) {
                    continue;
                }
                dataScope = widerScope(dataScope, r.getDataScope());
                addPermissions(lu, r.getId());
            }
        }
        lu.setDataScope(dataScope);
        return lu;
    }

    private void addPermissions(LoginUser lu, Long roleId) {
        List<SysRoleMenu> rms = roleMenuMapper.selectList(new LambdaQueryWrapper<SysRoleMenu>().eq(SysRoleMenu::getRoleId, roleId));
        if (rms.isEmpty()) {
            return;
        }
        Set<Long> menuIds = rms.stream().map(SysRoleMenu::getMenuId).collect(Collectors.toSet());
        List<SysMenu> menus = menuMapper.selectBatchIds(menuIds);
        for (SysMenu m : menus) {
            boolean visiblePerm = "BUTTON".equals(m.getMenuType()) || "MENU".equals(m.getMenuType());
            if (visiblePerm && m.getPermCode() != null && !m.getPermCode().isBlank()) {
                lu.getPermissions().add(m.getPermCode());
            }
        }
    }

    private String widerScope(String a, String b) {
        List<String> order = List.of("本人", "本组织单元", "本校区", "全校");
        return order.indexOf(b) > order.indexOf(a) ? (b == null ? a : b) : a;
    }

    public List<Map<String, Object>> menusOf(LoginUser lu) {
        List<SysMenu> menus;
        if (lu.isReadOnly()) {
            // 平台只读视图复用学校后台页面：展示目标学校全部 PC 菜单（只读，写操作由服务端拦截）
            menus = menuMapper.selectList(new LambdaQueryWrapper<SysMenu>()
                    .eq(SysMenu::getTerminal, "PC").eq(SysMenu::getVisible, 1)
                    .orderByAsc(SysMenu::getSortNo));
        } else {
            List<Long> roleIds = new ArrayList<>();
            for (SysUserRole ur : userRoleMapper.selectList(new LambdaQueryWrapper<SysUserRole>().eq(SysUserRole::getUserId, lu.getUserId()))) {
                roleIds.add(ur.getRoleId());
            }
            if (roleIds.isEmpty()) {
                return new ArrayList<>();
            }
            Set<Long> menuIds = roleMenuMapper.selectList(new LambdaQueryWrapper<SysRoleMenu>().in(SysRoleMenu::getRoleId, roleIds))
                    .stream().map(SysRoleMenu::getMenuId).collect(Collectors.toSet());
            if (menuIds.isEmpty()) {
                return new ArrayList<>();
            }
            menus = menuMapper.selectBatchIds(menuIds);
        }
        String terminal = lu.isPlatform() && !lu.isReadOnly() ? "PLATFORM" : "PC";
        List<Map<String, Object>> out = new ArrayList<>();
        menus.stream()
                .filter(m -> terminal.equals(m.getTerminal()) && m.getVisible() != null && m.getVisible() == 1)
                .sorted(Comparator.comparing(m -> m.getSortNo() == null ? 0 : m.getSortNo()))
                .forEach(m -> {
                    Map<String, Object> map = new LinkedHashMap<>();
                    map.put("id", m.getId());
                    map.put("parentId", m.getParentId());
                    map.put("menuName", m.getMenuName());
                    map.put("menuType", m.getMenuType());
                    map.put("path", m.getPath());
                    map.put("component", m.getComponent());
                    map.put("icon", m.getIcon());
                    map.put("sortNo", m.getSortNo());
                    out.add(map);
                });
        return out;
    }

    public Map<String, Object> me(LoginUser lu) {
        TenantContext.set(lu.getTenantId());
        try {
            SysUser user = userMapper.selectById(lu.getUserId());
            Map<String, Object> m = new LinkedHashMap<>();
            if (user != null) {
                m.put("user", safeUser(user, lu));
            }
            m.put("platform", lu.isPlatform());
            m.put("readOnly", lu.isReadOnly());
            m.put("roles", lu.getRoleNames());
            m.put("permissions", lu.getPermissions());
            m.put("dataScope", lu.getDataScope());
            m.put("menus", menusOf(lu));
            m.put("mustChangePwd", user != null && user.getMustChangePwd() != null && user.getMustChangePwd() == 1);
            m.put("tenantId", lu.getTenantId());
            m.put("tenantName", lu.getTenantName());
            return m;
        } finally {
            TenantContext.clear();
        }
    }

    private Map<String, Object> safeUser(SysUser u, LoginUser lu) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", u.getId());
        m.put("username", u.getUsername());
        m.put("realName", u.getRealName());
        m.put("phone", MaskUtils.maskPhone(u.getPhone()));
        m.put("email", u.getEmail());
        m.put("avatar", u.getAvatar());
        m.put("userType", u.getUserType());
        m.put("orgId", u.getOrgId());
        m.put("campusId", u.getCampusId());
        m.put("studentNo", u.getStudentNo());
        m.put("certLast4", u.getCertLast4());
        m.put("certified", u.getCertified());
        m.put("mustChangePwd", u.getMustChangePwd());
        m.put("tenantId", lu.getTenantId());
        m.put("tenantName", lu.getTenantName());
        m.put("roleNames", lu.getRoleNames());
        return m;
    }

    public void logout(LoginUser lu, String token) {
        if (lu != null) {
            sessionService.remove(lu);
            if (lu.getLoginLogId() != null) {
                SysLoginLog log = new SysLoginLog();
                log.setId(lu.getLoginLogId());
                log.setOnline(0);
                loginLogMapper.updateById(log);
            }
        } else {
            sessionService.removeByToken(token);
        }
    }

    @Transactional
    public void changePassword(LoginUser lu, AuthDtos.ChangePasswordRequest req, String ip) {
        long homeTenant = lu.isPlatform() ? 0L : lu.getTenantId();
        TenantContext.set(homeTenant);
        try {
            SysUser user = userMapper.selectById(lu.getUserId());
            if (user == null) {
                throw BizException.unauthorized("登录已失效，请重新登录");
            }
            if (!passwordEncoder.matches(req.getOldPassword(), user.getPasswordHash())) {
                throw BizException.of("原密码不正确");
            }
            if (req.getOldPassword().equals(req.getNewPassword())) {
                throw BizException.of("新密码不能与原密码相同");
            }
            passwordPolicy.validate(req.getNewPassword(), user.getUsername());
            List<SysPwdHistory> history = pwdHistoryMapper.selectList(new LambdaQueryWrapper<SysPwdHistory>()
                    .eq(SysPwdHistory::getUserId, user.getId()).orderByDesc(SysPwdHistory::getId).last("LIMIT 3"));
            for (SysPwdHistory h : history) {
                if (passwordEncoder.matches(req.getNewPassword(), h.getPasswordHash())) {
                    throw BizException.of("新密码不能与最近 3 次使用过的密码相同");
                }
            }
            SysPwdHistory ph = new SysPwdHistory();
            ph.setTenantId(homeTenant);
            ph.setUserId(user.getId());
            ph.setPasswordHash(user.getPasswordHash());
            pwdHistoryMapper.insert(ph);

            user.setPasswordHash(passwordEncoder.encode(req.getNewPassword()));
            user.setMustChangePwd(0);
            user.setPwdUpdatedAt(LocalDateTime.now());
            userMapper.updateById(user);
            // 清空历史记录中的多余项（保留最近 5 条）
            List<SysPwdHistory> all = pwdHistoryMapper.selectList(new LambdaQueryWrapper<SysPwdHistory>()
                    .eq(SysPwdHistory::getUserId, user.getId()).orderByDesc(SysPwdHistory::getId));
            for (int i = 5; i < all.size(); i++) {
                pwdHistoryMapper.deleteById(all.get(i).getId());
            }
            // 改密后全部会话失效，强制重新登录
            sessionService.invalidateUser(homeTenant, user.getId());
            if (lu.isPlatform()) {
                platformAudit.record(lu, "个人中心", "修改密码", "修改登录密码并强制重新登录", ip, true);
            } else {
                SysAuditLog log = new SysAuditLog();
                log.setTenantId(homeTenant);
                log.setOperatorId(user.getId());
                log.setOperatorName(user.getUsername());
                log.setModule("个人中心");
                log.setAction("修改密码");
                log.setTarget("修改登录密码并强制重新登录");
                log.setResult("成功");
                log.setIp(ip);
                auditLogService.save(log);
            }
        } finally {
            TenantContext.clear();
        }
    }

    public PageResult<SysLoginLog> loginLogs(LoginUser lu, int page, int size) {
        TenantContext.set(lu.isPlatform() ? 0L : lu.getTenantId());
        try {
            Page<SysLoginLog> p = loginLogMapper.selectPage(new Page<>(Math.max(page, 1), Math.min(Math.max(size, 1), 100)),
                    new LambdaQueryWrapper<SysLoginLog>().eq(SysLoginLog::getUserId, lu.getUserId()).orderByDesc(SysLoginLog::getId));
            return PageResult.of(p.getRecords(), p.getTotal(), p.getCurrent(), p.getSize());
        } finally {
            TenantContext.clear();
        }
    }

    public void kickSession(LoginUser lu, Long logId) {
        long homeTenant = lu.isPlatform() ? 0L : lu.getTenantId();
        TenantContext.set(homeTenant);
        try {
            SysLoginLog log = loginLogMapper.selectById(logId);
            if (log == null || !Objects.equals(log.getUserId(), lu.getUserId())) {
                throw BizException.forbidden("无权操作该登录记录");
            }
            if (log.getOnline() == null || log.getOnline() == 0 || log.getTokenKey() == null) {
                throw BizException.of("该设备已下线");
            }
            sessionService.removeByToken(log.getTokenKey());
            log.setOnline(0);
            loginLogMapper.updateById(log);
        } finally {
            TenantContext.clear();
        }
    }

    @Transactional
    public Map<String, Object> updateProfile(LoginUser lu, AuthDtos.ProfileRequest req) {
        long homeTenant = lu.isPlatform() ? 0L : lu.getTenantId();
        TenantContext.set(homeTenant);
        try {
            SysUser user = userMapper.selectById(lu.getUserId());
            if (user == null) {
                throw BizException.unauthorized("登录已失效，请重新登录");
            }
            if (req.getRealName() != null && !req.getRealName().isBlank()) {
                user.setRealName(req.getRealName().trim());
            }
            if (req.getPhone() != null && !req.getPhone().isBlank()) {
                if (!req.getPhone().matches("^1[3-9]\\d{9}$")) {
                    throw BizException.of("请输入正确的手机号");
                }
                user.setPhone(req.getPhone().trim());
            }
            if (req.getEmail() != null) {
                user.setEmail(req.getEmail().trim());
            }
            if (req.getAvatar() != null) {
                user.setAvatar(req.getAvatar());
            }
            if (req.getLanguage() != null) {
                user.setLanguage(req.getLanguage());
            }
            if (req.getTheme() != null) {
                user.setTheme(req.getTheme());
            }
            userMapper.updateById(user);
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("realName", user.getRealName());
            m.put("phone", MaskUtils.maskPhone(user.getPhone()));
            m.put("email", user.getEmail());
            m.put("avatar", user.getAvatar());
            m.put("language", user.getLanguage());
            m.put("theme", user.getTheme());
            return m;
        } finally {
            TenantContext.clear();
        }
    }

    public void forgotPassword(AuthDtos.ForgotRequest req) {
        long tenantId = req.getTenantId() == null ? 0L : req.getTenantId();
        if (!captchaService.verify(String.valueOf(tenantId), req.getCaptchaId(), req.getCaptchaCode())) {
            throw BizException.of("验证码错误或已过期");
        }
        // 统一提示，不泄露账号是否存在；重置链接由消息通道下发，30 分钟有效
        redis.opsForValue().set("campus:" + tenantId + ":pwd-reset:" + UUID.randomUUID(), String.valueOf(req.getUsername()), Duration.ofMinutes(30));
    }

    private SysLoginLog writeLoginLog(long tenantId, Long userId, String username, String loginType, String ip,
                                      String userAgent, int success, String failReason, String token) {
        SysLoginLog log = new SysLoginLog();
        log.setTenantId(tenantId);
        log.setUserId(userId);
        log.setUsername(username);
        log.setLoginType(loginType);
        log.setIp(ip);
        log.setUserAgent(userAgent == null ? "" : userAgent.length() > 240 ? userAgent.substring(0, 240) : userAgent);
        log.setSuccess(success);
        log.setFailReason(failReason);
        log.setTokenKey(token);
        log.setOnline(success == 1 ? 1 : 0);
        log.setCreatedAt(LocalDateTime.now());
        loginLogMapper.insert(log);
        return log;
    }

    private int parseInt(String v, int d) {
        try {
            return Integer.parseInt(v.trim());
        } catch (Exception e) {
            return d;
        }
    }
}
