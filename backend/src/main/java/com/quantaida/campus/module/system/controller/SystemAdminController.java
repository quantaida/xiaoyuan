package com.quantaida.campus.module.system.controller;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.quantaida.campus.common.*;
import com.quantaida.campus.framework.audit.Audit;
import com.quantaida.campus.framework.security.SessionService;
import com.quantaida.campus.infra.SmsSender;
import com.quantaida.campus.infra.storage.StorageService;
import com.quantaida.campus.module.system.entity.*;
import com.quantaida.campus.module.system.mapper.*;
import com.quantaida.campus.module.system.service.DictService;
import com.quantaida.campus.module.system.service.ExportService;
import com.quantaida.campus.module.tenant.service.TenantInitService;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.*;

@RestController
@RequestMapping("/api/tenant/system")
@RequiredArgsConstructor
public class SystemAdminController {
    private final SysUserMapper userMapper;
    private final SysRoleMapper roleMapper;
    private final SysUserRoleMapper userRoleMapper;
    private final SysRoleMenuMapper roleMenuMapper;
    private final SysMenuMapper menuMapper;
    private final SysOrgUnitMapper orgMapper;
    private final SysParamMapper paramMapper;
    private final SysDictTypeMapper dictTypeMapper;
    private final SysDictItemMapper dictItemMapper;
    private final SysNoticeMapper noticeMapper;
    private final SysAuditLogMapper auditLogMapper;
    private final SysLoginLogMapper loginLogMapper;
    private final SysMessageTemplateMapper templateMapper;
    private final SysMessageChannelMapper channelMapper;
    private final SysStorageConfigMapper storageMapper;
    private final SysJobLogMapper jobLogMapper;
    private final SysExportTaskMapper exportTaskMapper;
    private final TenantInitService tenantInitService;
    private final DictService dictService;
    private final StorageService storageService;
    private final SmsSender smsSender;
    private final SessionService sessionService;
    private final StringRedisTemplate redis;
    private final ExportService exportService;

    private static final List<String> USER_TYPES = List.of("学生", "教职工", "校外访客", "维修师傅", "场馆管理员", "活动主办方", "跑腿接单员", "平台运营", "学校领导", "后勤管理员");
    private static final Map<String, String> DEFAULT_ROLE = new LinkedHashMap<>();
    private static final Set<String> BUILTIN_ROLE_CODES = Set.of("SCHOOL_ADMIN", "SCHOOL_OPERATOR", "SCHOOL_LEADER", "VENUE_ADMIN", "ACTIVITY_ORGANIZER", "REPAIR_WORKER", "ERRAND_COURIER", "STUDENT", "TEACHER", "VISITOR");
    private static final List<String> DATA_SCOPES = List.of("本人", "本组织单元", "本校区", "全校");

    static {
        DEFAULT_ROLE.put("平台运营", "SCHOOL_OPERATOR");
        DEFAULT_ROLE.put("学校领导", "SCHOOL_LEADER");
        DEFAULT_ROLE.put("场馆管理员", "VENUE_ADMIN");
        DEFAULT_ROLE.put("活动主办方", "ACTIVITY_ORGANIZER");
        DEFAULT_ROLE.put("维修师傅", "REPAIR_WORKER");
        DEFAULT_ROLE.put("跑腿接单员", "ERRAND_COURIER");
        DEFAULT_ROLE.put("学生", "STUDENT");
        DEFAULT_ROLE.put("教职工", "TEACHER");
        DEFAULT_ROLE.put("校外访客", "VISITOR");
        DEFAULT_ROLE.put("后勤管理员", "SCHOOL_OPERATOR");
    }

    private String str(Object o) {
        return o == null ? null : String.valueOf(o);
    }

    private Long lng(Object o) {
        if (o == null || String.valueOf(o).isBlank()) return null;
        try {
            return Long.valueOf(String.valueOf(o));
        } catch (Exception e) {
            throw BizException.of("数字格式不正确");
        }
    }

    private List<Long> idList(Object o) {
        List<Long> out = new ArrayList<>();
        if (o instanceof Collection<?> c) {
            for (Object x : c) {
                if (x != null && !String.valueOf(x).isBlank()) out.add(Long.valueOf(String.valueOf(x)));
            }
        }
        return out;
    }

    // ==================== 账号管理 ====================
    @GetMapping("/users")
    public R<PageResult<Map<String, Object>>> users(@RequestParam(required = false) String keyword, @RequestParam(required = false) String userType,
                                                    @RequestParam(required = false) Integer status, @RequestParam(required = false) Long orgId,
                                                    @RequestParam(defaultValue = "1") int page, @RequestParam(defaultValue = "20") int size) {
        Perm.require("system:user:manage");
        Page<SysUser> p = userMapper.selectPage(new Page<>(Math.max(page, 1), Math.min(Math.max(size, 1), 100)),
                new LambdaQueryWrapper<SysUser>()
                        .and(keyword != null && !keyword.isBlank(), q -> q.like(SysUser::getUsername, keyword).or().like(SysUser::getRealName, keyword).or().like(SysUser::getPhone, keyword))
                        .eq(userType != null && !userType.isBlank(), SysUser::getUserType, userType)
                        .eq(status != null, SysUser::getStatus, status)
                        .eq(orgId != null, SysUser::getOrgId, orgId)
                        .ne(SysUser::getUsername, "admin")
                        .orderByDesc(SysUser::getId));
        Map<Long, String> orgNames = new HashMap<>();
        for (SysOrgUnit o : orgMapper.selectList(new LambdaQueryWrapper<>())) orgNames.put(o.getId(), o.getOrgName());
        List<Map<String, Object>> rows = new ArrayList<>();
        for (SysUser u : p.getRecords()) rows.add(userRow(u, orgNames));
        return R.ok(PageResult.of(rows, p.getTotal(), p.getCurrent(), p.getSize()));
    }

    @GetMapping("/users/options")
    public R<List<Map<String, Object>>> userOptions(@RequestParam(required = false) String userType, @RequestParam(required = false) String keyword) {
        List<SysUser> list = userMapper.selectList(new LambdaQueryWrapper<SysUser>().eq(SysUser::getStatus, 1)
                .eq(userType != null && !userType.isBlank(), SysUser::getUserType, userType)
                .like(keyword != null && !keyword.isBlank(), SysUser::getRealName, keyword)
                .ne(SysUser::getUsername, "admin").orderByAsc(SysUser::getId).last("LIMIT 200"));
        List<Map<String, Object>> out = new ArrayList<>();
        for (SysUser u : list) {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("id", u.getId());
            m.put("realName", u.getRealName());
            m.put("username", u.getUsername());
            m.put("userType", u.getUserType());
            m.put("workStatus", u.getWorkStatus());
            m.put("banned", u.getBanned());
            out.add(m);
        }
        return R.ok(out);
    }

    private Map<String, Object> userRow(SysUser u, Map<Long, String> orgNames) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", u.getId());
        m.put("username", u.getUsername());
        m.put("realName", u.getRealName());
        m.put("phone", u.getPhone());
        m.put("email", u.getEmail());
        m.put("avatar", u.getAvatar());
        m.put("userType", u.getUserType());
        m.put("orgId", u.getOrgId());
        m.put("orgName", u.getOrgId() == null ? "" : orgNames.getOrDefault(u.getOrgId(), ""));
        m.put("campusId", u.getCampusId());
        m.put("studentNo", u.getStudentNo());
        m.put("certified", u.getCertified());
        m.put("banned", u.getBanned());
        m.put("status", u.getStatus());
        m.put("mustChangePwd", u.getMustChangePwd());
        m.put("workStatus", u.getWorkStatus());
        m.put("skills", u.getSkills());
        m.put("maxOrders", u.getMaxOrders());
        m.put("lastLoginAt", u.getLastLoginAt());
        m.put("createdAt", u.getCreatedAt());
        List<Long> roleIds = new ArrayList<>();
        List<String> roleNames = new ArrayList<>();
        for (SysUserRole ur : userRoleMapper.selectList(new LambdaQueryWrapper<SysUserRole>().eq(SysUserRole::getUserId, u.getId()))) {
            roleIds.add(ur.getRoleId());
            SysRole r = roleMapper.selectById(ur.getRoleId());
            if (r != null) roleNames.add(r.getRoleName());
        }
        m.put("roleIds", roleIds);
        m.put("roleNames", roleNames);
        return m;
    }

    @PostMapping("/users")
    @Audit(module = "账号管理", action = "新增账号")
    @Transactional
    public R<Map<String, Object>> createUser(@RequestBody Map<String, Object> req) {
        Perm.require("system:user:manage");
        String username = str(req.get("username"));
        if (username == null || !username.matches("^[A-Za-z0-9_]{3,30}$")) throw BizException.of("账号须为 3 到 30 位字母、数字或下划线");
        String realName = str(req.get("realName"));
        if (realName == null || realName.isBlank()) throw BizException.of("请填写姓名");
        String userType = str(req.get("userType"));
        if (userType == null || !USER_TYPES.contains(userType)) throw BizException.of("请选择正确的账号身份");
        if (userMapper.selectCount(new LambdaQueryWrapper<SysUser>().eq(SysUser::getUsername, username)) > 0) throw BizException.of("账号已存在，请更换");
        SysUser u = new SysUser();
        u.setTenantId(TenantContext.get());
        u.setUsername(username);
        u.setPasswordHash(tenantInitService.adminInitialHash());
        u.setRealName(realName);
        u.setPhone(str(req.get("phone")));
        u.setEmail(str(req.get("email")));
        u.setUserType(userType);
        u.setOrgId(lng(req.get("orgId")));
        u.setCampusId(lng(req.get("campusId")));
        u.setStudentNo(str(req.get("studentNo")));
        u.setCertified(Boolean.TRUE.equals(req.get("certified")) || "1".equals(String.valueOf(req.get("certified"))) ? 1 : 0);
        u.setBanned(0);
        u.setStatus(1);
        u.setMustChangePwd(1);
        u.setWorkStatus("维修师傅".equals(userType) ? "在岗" : null);
        u.setSkills(str(req.get("skills")));
        u.setCreatedAt(LocalDateTime.now());
        u.setUpdatedAt(LocalDateTime.now());
        u.setDeleted(0);
        userMapper.insert(u);
        bindRoles(u, idList(req.get("roleIds")));
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("id", u.getId());
        out.put("username", username);
        out.put("message", "账号已创建，初始口令为学校统一初始口令，首次登录须修改密码");
        return R.ok(out);
    }

    private void bindRoles(SysUser u, List<Long> roleIds) {
        userRoleMapper.delete(new LambdaQueryWrapper<SysUserRole>().eq(SysUserRole::getUserId, u.getId()));
        List<Long> use = new ArrayList<>(roleIds);
        if (use.isEmpty()) {
            String code = DEFAULT_ROLE.get(u.getUserType());
            SysRole r = code == null ? null : roleMapper.selectOne(new LambdaQueryWrapper<SysRole>().eq(SysRole::getRoleCode, code).last("LIMIT 1"));
            if (r != null) use.add(r.getId());
        }
        for (Long rid : use) {
            SysRole r = roleMapper.selectById(rid);
            if (r == null) throw BizException.of("角色不存在");
            if ("PLATFORM".equals(r.getRoleSide())) throw BizException.of("不能为学校账号分配平台角色");
            if (userRoleMapper.selectCount(new LambdaQueryWrapper<SysUserRole>().eq(SysUserRole::getUserId, u.getId()).eq(SysUserRole::getRoleId, rid)) == 0) {
                SysUserRole ur = new SysUserRole();
                ur.setTenantId(TenantContext.get());
                ur.setUserId(u.getId());
                ur.setRoleId(rid);
                ur.setCreatedAt(LocalDateTime.now());
                userRoleMapper.insert(ur);
            }
        }
    }

    @PutMapping("/users/{id}")
    @Audit(module = "账号管理", action = "编辑账号")
    @Transactional
    public R<Void> updateUser(@PathVariable Long id, @RequestBody Map<String, Object> req) {
        Perm.require("system:user:manage");
        SysUser u = userMapper.selectById(id);
        if (u == null) throw BizException.notFound("账号不存在");
        if ("admin".equals(u.getUsername()) && req.get("status") != null && lng(req.get("status")) != 1) throw BizException.of("学校管理员账号不可停用");
        if (req.get("realName") != null) {
            String rn = str(req.get("realName"));
            if (rn == null || rn.isBlank()) throw BizException.of("姓名不能为空");
            u.setRealName(rn);
        }
        if (req.get("userType") != null) {
            String ut = str(req.get("userType"));
            if (!USER_TYPES.contains(ut)) throw BizException.of("账号身份不正确");
            if ("admin".equals(u.getUsername()) && !"学校管理员".equals(ut) && !"平台运营".equals(ut)) throw BizException.of("学校管理员账号身份不可修改");
            u.setUserType(ut);
        }
        if (req.get("phone") != null) u.setPhone(str(req.get("phone")));
        if (req.get("email") != null) u.setEmail(str(req.get("email")));
        if (req.get("orgId") != null) u.setOrgId(lng(req.get("orgId")));
        if (req.get("campusId") != null) u.setCampusId(lng(req.get("campusId")));
        if (req.get("studentNo") != null) u.setStudentNo(str(req.get("studentNo")));
        if (req.get("certified") != null) u.setCertified(Boolean.TRUE.equals(req.get("certified")) || "1".equals(String.valueOf(req.get("certified"))) ? 1 : 0);
        if (req.get("workStatus") != null) u.setWorkStatus(str(req.get("workStatus")));
        if (req.get("skills") != null) u.setSkills(str(req.get("skills")));
        if (req.get("maxOrders") != null) u.setMaxOrders(lng(req.get("maxOrders")) == null ? null : lng(req.get("maxOrders")).intValue());
        if (req.get("banned") != null) u.setBanned(Boolean.TRUE.equals(req.get("banned")) || "1".equals(String.valueOf(req.get("banned"))) ? 1 : 0);
        if (req.get("status") != null) u.setStatus(lng(req.get("status")).intValue());
        if (req.get("roleIds") != null) bindRoles(u, idList(req.get("roleIds")));
        u.setUpdatedAt(LocalDateTime.now());
        userMapper.updateById(u);
        if ((u.getStatus() != null && u.getStatus() == 0) || (u.getBanned() != null && u.getBanned() == 1)) {
            sessionService.invalidateUser(TenantContext.get(), u.getId());
        }
        return R.ok();
    }

    @PostMapping("/users/{id}/reset-password")
    @Audit(module = "账号管理", action = "重置账号密码")
    public R<Map<String, Object>> resetPassword(@PathVariable Long id) {
        Perm.require("system:user:manage");
        SysUser u = userMapper.selectById(id);
        if (u == null) throw BizException.notFound("账号不存在");
        u.setPasswordHash(tenantInitService.adminInitialHash());
        u.setMustChangePwd(1);
        u.setPwdUpdatedAt(LocalDateTime.now());
        u.setUpdatedAt(LocalDateTime.now());
        userMapper.updateById(u);
        sessionService.invalidateUser(TenantContext.get(), u.getId());
        return R.ok(Map.of("message", "密码已重置为学校统一初始口令，该账号需重新登录并修改密码"));
    }

    // ==================== 组织单元 ====================
    @GetMapping("/orgs")
    public R<List<SysOrgUnit>> orgs() {
        return R.ok(orgMapper.selectList(new LambdaQueryWrapper<SysOrgUnit>().orderByAsc(SysOrgUnit::getSortNo).orderByAsc(SysOrgUnit::getId)));
    }

    @PostMapping("/orgs")
    @Audit(module = "组织管理", action = "新增组织单元")
    public R<SysOrgUnit> saveOrg(@RequestBody Map<String, Object> req) {
        Perm.require("system:user:manage");
        Long id = lng(req.get("id"));
        String name = str(req.get("orgName"));
        if (name == null || name.isBlank()) throw BizException.of("请填写组织单元名称");
        if (req.get("orgType") != null && !List.of("校区", "院系", "班级", "部门").contains(str(req.get("orgType")))) throw BizException.of("组织单元类型须为校区、院系、班级或部门");
        SysOrgUnit o;
        if (id != null) {
            o = orgMapper.selectById(id);
            if (o == null) throw BizException.notFound("组织单元不存在");
        } else {
            o = new SysOrgUnit();
            o.setTenantId(TenantContext.get());
            o.setCreatedAt(LocalDateTime.now());
            o.setDeleted(0);
        }
        Long parentId = lng(req.get("parentId"));
        if (parentId != null && parentId.equals(id)) throw BizException.of("上级组织不能是自己");
        o.setParentId(parentId == null ? 0L : parentId);
        o.setOrgName(name);
        if (req.get("orgType") != null) o.setOrgType(str(req.get("orgType")));
        if (req.get("sortNo") != null) o.setSortNo(lng(req.get("sortNo")).intValue());
        o.setUpdatedAt(LocalDateTime.now());
        if (id == null) orgMapper.insert(o); else orgMapper.updateById(o);
        return R.ok(o);
    }

    @DeleteMapping("/orgs/{id}")
    @Audit(module = "组织管理", action = "删除组织单元")
    public R<Void> deleteOrg(@PathVariable Long id) {
        Perm.require("system:user:manage");
        if (orgMapper.selectCount(new LambdaQueryWrapper<SysOrgUnit>().eq(SysOrgUnit::getParentId, id)) > 0) throw BizException.of("该组织单元下存在子组织，不能删除");
        if (userMapper.selectCount(new LambdaQueryWrapper<SysUser>().eq(SysUser::getOrgId, id)) > 0) throw BizException.of("该组织单元下存在账号，不能删除");
        orgMapper.deleteById(id);
        return R.ok();
    }

    // ==================== 角色与权限 ====================
    @GetMapping("/roles")
    public R<List<Map<String, Object>>> roles() {
        Perm.require("system:role:manage");
        List<Map<String, Object>> out = new ArrayList<>();
        for (SysRole r : roleMapper.selectList(new LambdaQueryWrapper<SysRole>().eq(SysRole::getRoleSide, "SCHOOL").orderByAsc(SysRole::getId))) {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("id", r.getId());
            m.put("roleCode", r.getRoleCode());
            m.put("roleName", r.getRoleName());
            m.put("dataScope", r.getDataScope());
            m.put("remark", r.getRemark());
            m.put("status", r.getStatus());
            m.put("builtin", BUILTIN_ROLE_CODES.contains(r.getRoleCode()));
            m.put("menuIds", roleMenuMapper.selectList(new LambdaQueryWrapper<SysRoleMenu>().eq(SysRoleMenu::getRoleId, r.getId())).stream().map(SysRoleMenu::getMenuId).toList());
            m.put("userCount", userRoleMapper.selectCount(new LambdaQueryWrapper<SysUserRole>().eq(SysUserRole::getRoleId, r.getId())));
            out.add(m);
        }
        return R.ok(out);
    }

    @GetMapping("/roles/options")
    public R<List<Map<String, Object>>> roleOptions() {
        List<Map<String, Object>> out = new ArrayList<>();
        for (SysRole r : roleMapper.selectList(new LambdaQueryWrapper<SysRole>().eq(SysRole::getRoleSide, "SCHOOL").eq(SysRole::getStatus, 1).orderByAsc(SysRole::getId))) {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("id", r.getId());
            m.put("roleName", r.getRoleName());
            m.put("roleCode", r.getRoleCode());
            out.add(m);
        }
        return R.ok(out);
    }

    private void checkScope(Object scope) {
        if (scope == null || !DATA_SCOPES.contains(String.valueOf(scope))) throw BizException.of("数据范围须为本人、本组织单元、本校区或全校");
    }

    @PostMapping("/roles")
    @Audit(module = "角色权限", action = "新增角色")
    public R<SysRole> createRole(@RequestBody Map<String, Object> req) {
        Perm.require("system:role:manage");
        String roleName = str(req.get("roleName"));
        if (roleName == null || roleName.isBlank()) throw BizException.of("请填写角色名称");
        if (!roleName.matches(".*[\\u4e00-\\u9fa5].*")) throw BizException.of("角色名称须使用中文业务术语");
        if (roleMapper.selectCount(new LambdaQueryWrapper<SysRole>().eq(SysRole::getRoleName, roleName)) > 0) throw BizException.of("角色名称已存在");
        checkScope(req.get("dataScope"));
        SysRole r = new SysRole();
        r.setTenantId(TenantContext.get());
        r.setRoleCode("CUSTOM_" + System.currentTimeMillis());
        r.setRoleName(roleName);
        r.setRoleSide("SCHOOL");
        r.setDataScope(str(req.get("dataScope")));
        r.setRemark(str(req.get("remark")));
        r.setStatus(1);
        r.setCreatedAt(LocalDateTime.now());
        r.setUpdatedAt(LocalDateTime.now());
        r.setDeleted(0);
        roleMapper.insert(r);
        return R.ok(r);
    }

    @PutMapping("/roles/{id}")
    @Audit(module = "角色权限", action = "编辑角色")
    public R<Void> updateRole(@PathVariable Long id, @RequestBody Map<String, Object> req) {
        Perm.require("system:role:manage");
        SysRole r = roleMapper.selectById(id);
        if (r == null) throw BizException.notFound("角色不存在");
        if (!"SCHOOL".equals(r.getRoleSide())) throw BizException.forbidden("不能编辑平台角色");
        if (req.get("roleName") != null) {
            String name = str(req.get("roleName"));
            if (name == null || name.isBlank()) throw BizException.of("角色名称不能为空");
            if (BUILTIN_ROLE_CODES.contains(r.getRoleCode()) && !r.getRoleName().equals(name)) throw BizException.of("内置角色的名称不可修改");
            r.setRoleName(name);
        }
        if (req.get("dataScope") != null) {
            checkScope(req.get("dataScope"));
            r.setDataScope(str(req.get("dataScope")));
        }
        if (req.get("remark") != null) r.setRemark(str(req.get("remark")));
        r.setUpdatedAt(LocalDateTime.now());
        roleMapper.updateById(r);
        return R.ok();
    }

    @DeleteMapping("/roles/{id}")
    @Audit(module = "角色权限", action = "删除角色")
    @Transactional
    public R<Void> deleteRole(@PathVariable Long id) {
        Perm.require("system:role:manage");
        SysRole r = roleMapper.selectById(id);
        if (r == null) throw BizException.notFound("角色不存在");
        if (BUILTIN_ROLE_CODES.contains(r.getRoleCode())) throw BizException.of("内置角色不可删除");
        if (userRoleMapper.selectCount(new LambdaQueryWrapper<SysUserRole>().eq(SysUserRole::getRoleId, id)) > 0) throw BizException.of("该角色已分配给账号，不能删除");
        roleMenuMapper.delete(new LambdaQueryWrapper<SysRoleMenu>().eq(SysRoleMenu::getRoleId, id));
        roleMapper.deleteById(id);
        return R.ok();
    }

    @PostMapping("/roles/{id}/menus")
    @Audit(module = "角色权限", action = "角色菜单授权")
    @Transactional
    public R<Void> grantMenus(@PathVariable Long id, @RequestBody Map<String, Object> req) {
        Perm.require("system:role:manage");
        SysRole r = roleMapper.selectById(id);
        if (r == null) throw BizException.notFound("角色不存在");
        List<Long> menuIds = idList(req.get("menuIds"));
        roleMenuMapper.delete(new LambdaQueryWrapper<SysRoleMenu>().eq(SysRoleMenu::getRoleId, id));
        for (Long mid : menuIds) {
            SysMenu m = menuMapper.selectById(mid);
            if (m == null) continue;
            if ("PLATFORM".equals(m.getTerminal()) && !"PLATFORM".equals(r.getRoleSide())) continue;
            SysRoleMenu rm = new SysRoleMenu();
            rm.setTenantId(TenantContext.get());
            rm.setRoleId(id);
            rm.setMenuId(mid);
            rm.setCreatedAt(LocalDateTime.now());
            roleMenuMapper.insert(rm);
        }
        return R.ok();
    }

    // ==================== 菜单可视化 ====================
    @GetMapping("/menus")
    public R<List<Map<String, Object>>> menus(@RequestParam(required = false, defaultValue = "PC") String terminal) {
        Perm.require("system:menu:manage");
        List<SysMenu> all = menuMapper.selectList(new LambdaQueryWrapper<SysMenu>().eq(SysMenu::getTerminal, terminal).orderByAsc(SysMenu::getSortNo).orderByAsc(SysMenu::getId));
        return R.ok(buildTree(all, 0L));
    }

    private List<Map<String, Object>> buildTree(List<SysMenu> all, Long parentId) {
        List<Map<String, Object>> list = new ArrayList<>();
        for (SysMenu m : all) {
            if (!Objects.equals(m.getParentId() == null ? 0L : m.getParentId(), parentId)) continue;
            Map<String, Object> map = new LinkedHashMap<>();
            map.put("id", m.getId());
            map.put("parentId", m.getParentId());
            map.put("menuName", m.getMenuName());
            map.put("menuType", m.getMenuType());
            map.put("terminal", m.getTerminal());
            map.put("path", m.getPath());
            map.put("component", m.getComponent());
            map.put("icon", m.getIcon());
            map.put("permCode", m.getPermCode());
            map.put("sortNo", m.getSortNo());
            map.put("visible", m.getVisible());
            map.put("linkType", m.getLinkType());
            map.put("linkUrl", m.getLinkUrl());
            map.put("requiredRole", m.getRequiredRole());
            List<Map<String, Object>> children = buildTree(all, m.getId());
            if (!children.isEmpty()) map.put("children", children);
            list.add(map);
        }
        return list;
    }

    @PostMapping("/menus/save")
    @Audit(module = "菜单可视化", action = "保存菜单")
    @Transactional
    public R<Map<String, Object>> saveMenus(@RequestBody Map<String, Object> req) {
        Perm.require("system:menu:manage");
        String terminal = str(req.get("terminal"));
        if (!List.of("PC", "PORTAL", "MINIAPP").contains(terminal)) throw BizException.of("端类型不正确");
        Object treeObj = req.get("tree");
        if (!(treeObj instanceof List<?> tree)) throw BizException.of("菜单数据格式不正确");
        List<Map<String, Object>> nodes = new ArrayList<>();
        for (Object o : tree) if (o instanceof Map<?, ?> m) nodes.add((Map<String, Object>) m);
        if (terminal.equals("MINIAPP")) {
            Map<String, Integer> counts = new LinkedHashMap<>();
            for (Map<String, Object> n : nodes) {
                String role = str(n.get("requiredRole"));
                if (role == null || role.isBlank()) throw BizException.of("小程序导航每一项必须指定角色");
                counts.merge(role, 1, Integer::sum);
            }
            for (Map.Entry<String, Integer> e : counts.entrySet()) {
                if (e.getValue() < 2 || e.getValue() > 5) throw BizException.of("小程序底部导航每个角色须为 2 到 5 项，「" + e.getKey() + "」当前 " + e.getValue() + " 项");
            }
            for (String role : new String[]{"学生", "教职工", "维修师傅", "场馆管理员", "活动主办方", "跑腿接单员", "平台运营", "学校管理员", "学校领导", "校外访客"}) {
                if (!counts.containsKey(role)) {
                    // 未在本次提交中出现的角色保留原有配置
                    long exist = menuMapper.selectCount(new LambdaQueryWrapper<SysMenu>().eq(SysMenu::getTerminal, "MINIAPP").eq(SysMenu::getRequiredRole, role));
                    if (exist < 2 || exist > 5) throw BizException.of("小程序底部导航「" + role + "」须为 2 到 5 项");
                }
            }
        }
        List<SysMenu> old = menuMapper.selectList(new LambdaQueryWrapper<SysMenu>().eq(SysMenu::getTerminal, terminal));
        List<Long> oldIds = old.stream().map(SysMenu::getId).toList();
        if (terminal.equals("MINIAPP")) {
            Set<String> roles = new HashSet<>();
            for (Map<String, Object> n : nodes) roles.add(str(n.get("requiredRole")));
            for (SysMenu m : old) {
                if (roles.contains(m.getRequiredRole())) menuMapper.deleteById(m.getId());
            }
            int sort = 100;
            for (Map<String, Object> n : nodes) insertMenu(tenantId(), 0L, n, terminal, ++sort, true);
        } else {
            for (SysMenu m : old) menuMapper.deleteById(m.getId());
            if (!oldIds.isEmpty()) roleMenuMapper.delete(new LambdaQueryWrapper<SysRoleMenu>().in(SysRoleMenu::getMenuId, oldIds));
            int sort = 0;
            Long adminRoleId = null;
            SysRole adminRole = roleMapper.selectOne(new LambdaQueryWrapper<SysRole>().eq(SysRole::getRoleCode, "SCHOOL_ADMIN").last("LIMIT 1"));
            if (adminRole != null) adminRoleId = adminRole.getId();
            for (Map<String, Object> n : nodes) {
                Long id = insertMenu(tenantId(), 0L, n, terminal, ++sort, false);
                if (adminRoleId != null && id != null && !terminal.equals("MINIAPP")) grantTreeToRole(id, adminRoleId, terminal);
            }
        }
        return R.ok(Map.of("message", "菜单已保存并即时生效"));
    }

    private Long tenantId() {
        return TenantContext.get();
    }

    private Long insertMenu(Long tenantId, Long parentId, Map<String, Object> n, String terminal, int sort, boolean keepId) {
        SysMenu m = new SysMenu();
        m.setTenantId(tenantId);
        m.setParentId(parentId);
        String name = str(n.get("menuName"));
        if (name == null || name.isBlank()) throw BizException.of("菜单名称不能为空");
        m.setMenuName(name);
        String type = str(n.get("menuType"));
        m.setMenuType(List.of("DIR", "MENU", "BUTTON").contains(type) ? type : "MENU");
        m.setTerminal(terminal);
        m.setPath(str(n.get("path")));
        m.setComponent(str(n.get("component")));
        m.setIcon(str(n.get("icon")));
        m.setPermCode(str(n.get("permCode")));
        m.setSortNo(n.get("sortNo") == null ? sort : lng(n.get("sortNo")).intValue());
        m.setVisible(n.get("visible") == null ? 1 : (Boolean.TRUE.equals(n.get("visible")) || "1".equals(String.valueOf(n.get("visible"))) ? 1 : 0));
        m.setLinkType(str(n.get("linkType")));
        m.setLinkUrl(str(n.get("linkUrl")));
        m.setRequiredRole(str(n.get("requiredRole")));
        m.setCreatedAt(LocalDateTime.now());
        m.setUpdatedAt(LocalDateTime.now());
        m.setDeleted(0);
        menuMapper.insert(m);
        Object children = n.get("children");
        if (children instanceof List<?> list) {
            int i = 0;
            for (Object c : list) {
                if (c instanceof Map<?, ?> cm) insertMenu(tenantId, m.getId(), (Map<String, Object>) cm, terminal, ++i, keepId);
            }
        }
        return m.getId();
    }

    private void grantTreeToRole(Long menuId, Long roleId, String terminal) {
        SysMenu m = menuMapper.selectById(menuId);
        if (m != null && "BUTTON".equals(m.getMenuType())) {
            if (roleMenuMapper.selectCount(new LambdaQueryWrapper<SysRoleMenu>().eq(SysRoleMenu::getRoleId, roleId).eq(SysRoleMenu::getMenuId, menuId)) == 0) {
                SysRoleMenu rm = new SysRoleMenu();
                rm.setTenantId(TenantContext.get());
                rm.setRoleId(roleId);
                rm.setMenuId(menuId);
                rm.setCreatedAt(LocalDateTime.now());
                roleMenuMapper.insert(rm);
            }
        }
        for (SysMenu c : menuMapper.selectList(new LambdaQueryWrapper<SysMenu>().eq(SysMenu::getParentId, menuId).eq(SysMenu::getTerminal, terminal))) {
            if (c.getPermCode() == null && "MENU".equals(c.getMenuType())) {
                if (roleMenuMapper.selectCount(new LambdaQueryWrapper<SysRoleMenu>().eq(SysRoleMenu::getRoleId, roleId).eq(SysRoleMenu::getMenuId, c.getId())) == 0) {
                    SysRoleMenu rm = new SysRoleMenu();
                    rm.setTenantId(TenantContext.get());
                    rm.setRoleId(roleId);
                    rm.setMenuId(c.getId());
                    rm.setCreatedAt(LocalDateTime.now());
                    roleMenuMapper.insert(rm);
                }
            }
            grantTreeToRole(c.getId(), roleId, terminal);
        }
    }

    @PostMapping("/menus/reset-default")
    @Audit(module = "菜单可视化", action = "恢复默认菜单")
    @Transactional
    public R<Void> resetMenus(@RequestBody(required = false) Map<String, Object> req) {
        Perm.require("system:menu:manage");
        String terminal = req == null || req.get("terminal") == null ? "PC" : str(req.get("terminal"));
        if (!"PC".equals(terminal)) throw BizException.of("仅支持恢复电脑端默认菜单");
        tenantInitService.resetPcMenus();
        return R.ok();
    }

    // ==================== 系统参数 ====================
    @GetMapping("/params")
    public R<List<Map<String, Object>>> params() {
        Perm.require("system:param:manage");
        Map<String, List<Map<String, Object>>> grouped = new LinkedHashMap<>();
        for (SysParam p : paramMapper.selectList(new LambdaQueryWrapper<SysParam>().orderByAsc(SysParam::getId))) {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("id", p.getId());
            m.put("paramGroup", p.getParamGroup());
            m.put("paramKey", p.getParamKey());
            m.put("paramValue", p.getParamValue());
            m.put("valueType", p.getValueType());
            m.put("description", p.getDescription());
            String g = p.getParamGroup() == null ? "其他" : p.getParamGroup();
            m.put("groupName", switch (g) {
                case "business" -> "业务默认";
                case "site" -> "站点基础";
                default -> g;
            });
            grouped.computeIfAbsent(g, k -> new ArrayList<>()).add(m);
        }
        List<Map<String, Object>> out = new ArrayList<>();
        for (Map.Entry<String, List<Map<String, Object>>> e : grouped.entrySet()) {
            Map<String, Object> g = new LinkedHashMap<>();
            g.put("group", e.getKey());
            String name = e.getValue().isEmpty() ? e.getKey() : String.valueOf(e.getValue().get(0).get("groupName"));
            g.put("groupName", name);
            g.put("items", e.getValue());
            out.add(g);
        }
        return R.ok(out);
    }

    private void validateBusinessParam(String key, String value) {
        if (value == null || value.isBlank()) return;
        if (!(key.startsWith("business.") || key.startsWith("site."))) throw BizException.of("不允许修改参数项：" + key);
        if (key.startsWith("site.")) {
            if (value.contains("<script") || value.contains("javascript:")) throw BizException.of("站点参数包含不安全内容");
            return;
        }
        if (key.endsWith("Rate")) {
            try {
                java.math.BigDecimal d = new java.math.BigDecimal(value);
                if (d.compareTo(java.math.BigDecimal.ZERO) < 0 || d.compareTo(java.math.BigDecimal.ONE) > 0) throw BizException.of("比例类参数须在 0 到 1 之间");
            } catch (NumberFormatException e) {
                throw BizException.of("比例类参数须为 0 到 1 之间的数字");
            }
        } else if (key.endsWith("Required") || key.endsWith("Enabled") || key.endsWith("Approve")) {
            if (!List.of("true", "false").contains(value)) throw BizException.of("开关类参数只能填写 true 或 false");
        } else if (key.matches(".*(Minutes|Hours|Days|Limit|Orders|Threshold|Companion|Count|FeePerHour|limit|minutes|hours|days|threshold|perHour).*$")) {
            try {
                java.math.BigDecimal d = new java.math.BigDecimal(value);
                if (d.compareTo(java.math.BigDecimal.ZERO) < 0) throw BizException.of("数值类参数不能小于 0");
            } catch (NumberFormatException e) {
                throw BizException.of("该参数须填写数字");
            }
        }
    }

    @PostMapping("/params")
    @Audit(module = "系统参数", action = "保存系统参数")
    @Transactional
    public R<Void> saveParams(@RequestBody Map<String, Object> req) {
        Perm.require("system:param:manage");
        Object itemsObj = req.get("items");
        List<Map<String, Object>> items = new ArrayList<>();
        if (itemsObj instanceof List<?> list) {
            for (Object o : list) if (o instanceof Map<?, ?> m) items.add((Map<String, Object>) m);
        } else if (req.get("paramKey") != null) {
            items.add(req);
        }
        if (items.isEmpty()) throw BizException.of("没有需要保存的参数");
        for (Map<String, Object> it : items) {
            String key = str(it.get("paramKey"));
            String value = str(it.get("paramValue"));
            if (key == null || key.isBlank()) continue;
            if (value == null || value.isBlank()) continue; // 留空不改
            SysParam exist = paramMapper.selectOne(new LambdaQueryWrapper<SysParam>().eq(SysParam::getParamKey, key).last("LIMIT 1"));
            if (exist == null) {
                if (!key.startsWith("site.")) throw BizException.of("参数项不存在：" + key);
                validateBusinessParam(key, value);
                SysParam p = new SysParam();
                p.setTenantId(TenantContext.get());
                p.setParamGroup("site");
                p.setParamKey(key);
                p.setParamValue(value);
                p.setValueType("文本");
                p.setDescription(str(it.get("description")));
                p.setCreatedAt(LocalDateTime.now());
                p.setUpdatedAt(LocalDateTime.now());
                paramMapper.insert(p);
            } else {
                validateBusinessParam(key, value);
                exist.setParamValue(value);
                exist.setUpdatedAt(LocalDateTime.now());
                paramMapper.updateById(exist);
            }
            redis.delete("campus:" + TenantContext.get() + ":param:" + key);
        }
        return R.ok();
    }

    // ==================== 字典管理 ====================
    @GetMapping("/dicts/types")
    public R<List<Map<String, Object>>> dictTypes() {
        Perm.require("system:dict:manage");
        List<Map<String, Object>> out = new ArrayList<>();
        for (SysDictType t : dictService.types()) {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("id", t.getId());
            m.put("dictCode", t.getDictCode());
            m.put("dictName", t.getDictName());
            m.put("remark", t.getRemark());
            m.put("itemCount", dictItemMapper.selectCount(new LambdaQueryWrapper<SysDictItem>().eq(SysDictItem::getDictCode, t.getDictCode())));
            out.add(m);
        }
        return R.ok(out);
    }

    @PostMapping("/dicts/types")
    @Audit(module = "字典管理", action = "新增字典分类")
    public R<SysDictType> createDictType(@RequestBody Map<String, Object> req) {
        Perm.require("system:dict:manage");
        String code = str(req.get("dictCode"));
        String name = str(req.get("dictName"));
        if (code == null || !code.matches("^[a-z][a-z0-9_]{2,40}$")) throw BizException.of("字典编码须为小写字母、数字、下划线组合");
        if (name == null || name.isBlank()) throw BizException.of("请填写字典名称");
        DictValidator.term(name, "字典名称");
        if (dictTypeMapper.selectCount(new LambdaQueryWrapper<SysDictType>().eq(SysDictType::getDictCode, code)) > 0) throw BizException.of("字典编码已存在");
        SysDictType t = new SysDictType();
        t.setTenantId(TenantContext.get());
        t.setDictCode(code);
        t.setDictName(name);
        t.setRemark(str(req.get("remark")));
        t.setCreatedAt(LocalDateTime.now());
        t.setUpdatedAt(LocalDateTime.now());
        t.setDeleted(0);
        dictTypeMapper.insert(t);
        return R.ok(t);
    }

    @PutMapping("/dicts/types/{id}")
    @Audit(module = "字典管理", action = "编辑字典分类")
    public R<Void> updateDictType(@PathVariable Long id, @RequestBody Map<String, Object> req) {
        Perm.require("system:dict:manage");
        SysDictType t = dictTypeMapper.selectById(id);
        if (t == null) throw BizException.notFound("字典分类不存在");
        if (req.get("dictName") != null) {
            String name = str(req.get("dictName"));
            if (name == null || name.isBlank()) throw BizException.of("字典名称不能为空");
            DictValidator.term(name, "字典名称");
            t.setDictName(name);
        }
        if (req.get("remark") != null) t.setRemark(str(req.get("remark")));
        t.setUpdatedAt(LocalDateTime.now());
        dictTypeMapper.updateById(t);
        return R.ok();
    }

    @DeleteMapping("/dicts/types/{id}")
    @Audit(module = "字典管理", action = "删除字典分类")
    @Transactional
    public R<Void> deleteDictType(@PathVariable Long id) {
        Perm.require("system:dict:manage");
        SysDictType t = dictTypeMapper.selectById(id);
        if (t == null) throw BizException.notFound("字典分类不存在");
        if (List.of("repair_status", "venue_booking_status", "activity_status", "activity_signup_status", "lost_status", "flea_status", "errand_status", "feedback_status", "payment_status").contains(t.getDictCode())) {
            throw BizException.of("业务状态字典受系统保护，不可删除");
        }
        dictItemMapper.delete(new LambdaQueryWrapper<SysDictItem>().eq(SysDictItem::getDictCode, t.getDictCode()));
        dictTypeMapper.deleteById(id);
        dictService.evict(t.getDictCode());
        return R.ok();
    }

    @GetMapping("/dicts/types/{code}/items")
    public R<List<SysDictItem>> dictItems(@PathVariable String code) {
        Perm.require("system:dict:manage");
        return R.ok(dictItemMapper.selectList(new LambdaQueryWrapper<SysDictItem>().eq(SysDictItem::getDictCode, code).orderByAsc(SysDictItem::getSortNo).orderByAsc(SysDictItem::getId)));
    }

    private boolean isStatusDict(String code) {
        return code != null && (code.endsWith("_status") || code.equals("satisfaction"));
    }

    @PostMapping("/dicts/types/{code}/items")
    @Audit(module = "字典管理", action = "新增字典项")
    public R<SysDictItem> createDictItem(@PathVariable String code, @RequestBody Map<String, Object> req) {
        Perm.require("system:dict:manage");
        SysDictType type = dictTypeMapper.selectOne(new LambdaQueryWrapper<SysDictType>().eq(SysDictType::getDictCode, code).last("LIMIT 1"));
        if (type == null) throw BizException.notFound("字典分类不存在");
        String label = str(req.get("itemLabel"));
        String value = str(req.get("itemValue"));
        if (label == null) label = "";
        label = label.trim();
        if (label.isEmpty()) throw BizException.of("请填写字典项名称");
        DictValidator.term(label, "字典项名称");
        boolean status = isStatusDict(code);
        if (status) value = label;
        if (value == null || value.isBlank()) value = label;
        if (dictItemMapper.selectCount(new LambdaQueryWrapper<SysDictItem>().eq(SysDictItem::getDictCode, code).eq(SysDictItem::getItemValue, value)) > 0) throw BizException.of("字典项已存在");
        SysDictItem item = new SysDictItem();
        item.setTenantId(TenantContext.get());
        item.setDictCode(code);
        item.setItemLabel(label);
        item.setItemValue(value);
        item.setSortNo(req.get("sortNo") == null ? 99 : lng(req.get("sortNo")).intValue());
        item.setEnabled(req.get("enabled") == null ? 1 : (Boolean.TRUE.equals(req.get("enabled")) || "1".equals(String.valueOf(req.get("enabled"))) ? 1 : 0));
        item.setRemark(str(req.get("remark")));
        item.setCreatedAt(LocalDateTime.now());
        item.setUpdatedAt(LocalDateTime.now());
        item.setDeleted(0);
        dictItemMapper.insert(item);
        dictService.evict(code);
        return R.ok(item);
    }

    @PutMapping("/dicts/items/{id}")
    @Audit(module = "字典管理", action = "编辑字典项")
    public R<Void> updateDictItem(@PathVariable Long id, @RequestBody Map<String, Object> req) {
        Perm.require("system:dict:manage");
        SysDictItem item = dictItemMapper.selectById(id);
        if (item == null) throw BizException.notFound("字典项不存在");
        boolean status = isStatusDict(item.getDictCode());
        if (req.get("itemLabel") != null) {
            String label = str(req.get("itemLabel"));
            if (label == null || label.isBlank()) throw BizException.of("字典项名称不能为空");
            DictValidator.term(label, "字典项名称");
            item.setItemLabel(label);
            if (status) item.setItemValue(label);
        }
        if (req.get("itemValue") != null && !status) {
            String v = str(req.get("itemValue"));
            if (v == null || v.isBlank()) throw BizException.of("字典项值不能为空");
            item.setItemValue(v);
        }
        if (req.get("sortNo") != null) item.setSortNo(lng(req.get("sortNo")).intValue());
        if (req.get("enabled") != null) item.setEnabled(Boolean.TRUE.equals(req.get("enabled")) || "1".equals(String.valueOf(req.get("enabled"))) ? 1 : 0);
        if (req.get("remark") != null) item.setRemark(str(req.get("remark")));
        item.setUpdatedAt(LocalDateTime.now());
        dictItemMapper.updateById(item);
        dictService.evict(item.getDictCode());
        return R.ok();
    }

    @DeleteMapping("/dicts/items/{id}")
    @Audit(module = "字典管理", action = "删除字典项")
    public R<Void> deleteDictItem(@PathVariable Long id) {
        Perm.require("system:dict:manage");
        SysDictItem item = dictItemMapper.selectById(id);
        if (item == null) throw BizException.notFound("字典项不存在");
        if (List.of("repair_status", "venue_booking_status", "activity_status", "activity_signup_status", "lost_status", "flea_status", "errand_status", "feedback_status", "payment_status").contains(item.getDictCode())) {
            throw BizException.of("业务状态字典项受系统保护，不可删除，可停用");
        }
        dictItemMapper.deleteById(id);
        dictService.evict(item.getDictCode());
        return R.ok();
    }

    // ==================== 通知公告 ====================
    @GetMapping("/notices")
    public R<PageResult<SysNotice>> notices(@RequestParam(required = false) String keyword, @RequestParam(defaultValue = "1") int page, @RequestParam(defaultValue = "20") int size) {
        Perm.require("notice:manage");
        Page<SysNotice> p = noticeMapper.selectPage(new Page<>(Math.max(page, 1), Math.min(Math.max(size, 1), 100)),
                new LambdaQueryWrapper<SysNotice>().like(keyword != null && !keyword.isBlank(), SysNotice::getTitle, keyword).orderByDesc(SysNotice::getId));
        return R.ok(PageResult.of(p.getRecords(), p.getTotal(), p.getCurrent(), p.getSize()));
    }

    @PostMapping("/notices")
    @Audit(module = "通知公告", action = "保存公告")
    public R<SysNotice> saveNotice(@RequestBody Map<String, Object> req) {
        Perm.require("notice:manage");
        String title = str(req.get("title"));
        if (title == null || title.isBlank()) throw BizException.of("请填写公告标题");
        String content = str(req.get("content"));
        if (content == null || content.isBlank()) throw BizException.of("请填写公告内容");
        Long id = lng(req.get("id"));
        SysNotice n;
        if (id != null) {
            n = noticeMapper.selectById(id);
            if (n == null) throw BizException.notFound("公告不存在");
        } else {
            n = new SysNotice();
            n.setTenantId(TenantContext.get());
            n.setCreatedAt(LocalDateTime.now());
            n.setDeleted(0);
        }
        n.setTitle(title);
        n.setContent(content.replaceAll("(?i)<script[^>]*>.*?</script>", ""));
        n.setNoticeScope(str(req.get("noticeScope")) != null && !str(req.get("noticeScope")).isBlank() ? str(req.get("noticeScope")) : "全校");
        String status = str(req.get("status"));
        if (status == null || !List.of("草稿", "已发布").contains(status)) throw BizException.of("公告状态须为草稿或已发布");
        if ("已发布".equals(status) && !"已发布".equals(n.getStatus())) n.setPublishAt(LocalDateTime.now());
        n.setStatus(status);
        n.setUpdatedAt(LocalDateTime.now());
        if (id == null) noticeMapper.insert(n); else noticeMapper.updateById(n);
        return R.ok(n);
    }

    @PostMapping("/notices/{id}/status")
    @Audit(module = "通知公告", action = "发布或下线公告")
    public R<Void> noticeStatus(@PathVariable Long id, @RequestBody Map<String, Object> req) {
        Perm.require("notice:manage");
        SysNotice n = noticeMapper.selectById(id);
        if (n == null) throw BizException.notFound("公告不存在");
        String status = str(req.get("status"));
        if (!List.of("草稿", "已发布").contains(status)) throw BizException.of("公告状态须为草稿或已发布");
        if ("已发布".equals(status)) n.setPublishAt(LocalDateTime.now());
        n.setStatus(status);
        n.setUpdatedAt(LocalDateTime.now());
        noticeMapper.updateById(n);
        return R.ok();
    }

    @DeleteMapping("/notices/{id}")
    @Audit(module = "通知公告", action = "删除公告")
    public R<Void> deleteNotice(@PathVariable Long id) {
        Perm.require("notice:manage");
        noticeMapper.deleteById(id);
        return R.ok();
    }

    // ==================== 审计与登录日志 ====================
    @GetMapping("/audits")
    public R<PageResult<SysAuditLog>> audits(@RequestParam(required = false) String keyword, @RequestParam(required = false) String module,
                                             @RequestParam(required = false) String operatorName, @RequestParam(required = false) String startDate,
                                             @RequestParam(required = false) String endDate, @RequestParam(defaultValue = "1") int page, @RequestParam(defaultValue = "20") int size) {
        Perm.require("system:audit:view");
        return R.ok(auditPage(keyword, module, operatorName, startDate, endDate, page, size));
    }

    private PageResult<SysAuditLog> auditPage(String keyword, String module, String operatorName, String startDate, String endDate, int page, int size) {
        Page<SysAuditLog> p = auditLogMapper.selectPage(new Page<>(Math.max(page, 1), Math.min(Math.max(size, 1), 100)),
                new LambdaQueryWrapper<SysAuditLog>()
                        .and(keyword != null && !keyword.isBlank(), q -> q.like(SysAuditLog::getTarget, keyword).or().like(SysAuditLog::getAction, keyword))
                        .eq(module != null && !module.isBlank(), SysAuditLog::getModule, module)
                        .like(operatorName != null && !operatorName.isBlank(), SysAuditLog::getOperatorName, operatorName)
                        .ge(startDate != null && !startDate.isBlank(), SysAuditLog::getCreatedAt, startDate == null ? null : startDate + " 00:00:00")
                        .le(endDate != null && !endDate.isBlank(), SysAuditLog::getCreatedAt, endDate == null ? null : endDate + " 23:59:59")
                        .orderByDesc(SysAuditLog::getId));
        return PageResult.of(p.getRecords(), p.getTotal(), p.getCurrent(), p.getSize());
    }

    @GetMapping("/audits/export")
    @Audit(module = "审计日志", action = "导出审计日志")
    public Map<String, Object> exportAudits(@RequestParam(required = false) String keyword, @RequestParam(required = false) String module,
                                            @RequestParam(required = false) String operatorName, @RequestParam(required = false) String startDate,
                                            @RequestParam(required = false) String endDate, HttpServletResponse response) {
        Perm.require("system:audit:view");
        PageResult<SysAuditLog> r = auditPage(keyword, module, operatorName, startDate, endDate, 1, 5000);
        List<SysAuditLog> list = r.getList();
        if (r.getTotal() > 5000) list = auditLogMapper.selectList(new LambdaQueryWrapper<SysAuditLog>().orderByDesc(SysAuditLog::getId).last("LIMIT 5001"));
        List<List<Object>> rows = new ArrayList<>();
        for (SysAuditLog l : list) {
            rows.add(List.of(String.valueOf(l.getId()), l.getOperatorName() == null ? "" : l.getOperatorName(), l.getModule() == null ? "" : l.getModule(),
                    l.getAction() == null ? "" : l.getAction(), l.getTarget() == null ? "" : l.getTarget(), l.getResult() == null ? "" : l.getResult(),
                    l.getIp() == null ? "" : l.getIp(), l.getCreatedAt() == null ? "" : l.getCreatedAt().toString()));
        }
        return exportService.export("操作审计", List.of("编号", "操作人", "模块", "动作", "对象", "结果", "IP", "时间"), rows, response);
    }

    @GetMapping("/login-logs")
    public R<PageResult<SysLoginLog>> loginLogs(@RequestParam(required = false) String keyword, @RequestParam(required = false) Integer success,
                                                @RequestParam(defaultValue = "1") int page, @RequestParam(defaultValue = "20") int size) {
        Perm.require("system:audit:view");
        Page<SysLoginLog> p = loginLogMapper.selectPage(new Page<>(Math.max(page, 1), Math.min(Math.max(size, 1), 100)),
                new LambdaQueryWrapper<SysLoginLog>()
                        .and(keyword != null && !keyword.isBlank(), q -> q.like(SysLoginLog::getUsername, keyword).or().like(SysLoginLog::getIp, keyword))
                        .eq(success != null, SysLoginLog::getSuccess, success)
                        .orderByDesc(SysLoginLog::getId));
        return R.ok(PageResult.of(p.getRecords(), p.getTotal(), p.getCurrent(), p.getSize()));
    }

    // ==================== 消息模板与通道 ====================
    @GetMapping("/message-templates")
    public R<List<SysMessageTemplate>> templates() {
        Perm.require("system:message:manage");
        return R.ok(templateMapper.selectList(new LambdaQueryWrapper<SysMessageTemplate>().orderByAsc(SysMessageTemplate::getNodeCode)));
    }

    @PostMapping("/message-templates")
    @Audit(module = "消息配置", action = "保存消息模板")
    public R<SysMessageTemplate> saveTemplate(@RequestBody Map<String, Object> req) {
        Perm.require("system:message:manage");
        String nodeCode = str(req.get("nodeCode"));
        String nodeName = str(req.get("nodeName"));
        String channel = str(req.get("channel"));
        if (nodeCode == null || nodeCode.isBlank()) throw BizException.of("请填写触发节点编码");
        if (nodeName == null || nodeName.isBlank()) throw BizException.of("请填写触发节点名称");
        if (!List.of("站内信", "短信", "小程序订阅消息").contains(channel)) throw BizException.of("通道须为站内信、短信或小程序订阅消息");
        Long id = lng(req.get("id"));
        Long dup = templateMapper.selectCount(new LambdaQueryWrapper<SysMessageTemplate>().eq(SysMessageTemplate::getNodeCode, nodeCode).eq(SysMessageTemplate::getChannel, channel).ne(id != null, SysMessageTemplate::getId, id));
        if (dup > 0) throw BizException.of("同一触发节点与通道的模板已存在");
        SysMessageTemplate t;
        if (id != null) {
            t = templateMapper.selectById(id);
            if (t == null) throw BizException.notFound("消息模板不存在");
        } else {
            t = new SysMessageTemplate();
            t.setTenantId(TenantContext.get());
            t.setCreatedAt(LocalDateTime.now());
            t.setDeleted(0);
        }
        t.setNodeCode(nodeCode);
        t.setNodeName(nodeName);
        t.setChannel(channel);
        t.setTemplateCode(str(req.get("templateCode")));
        String content = str(req.get("templateContent"));
        if (content == null || content.isBlank()) throw BizException.of("请填写模板内容");
        t.setTemplateContent(content);
        t.setEnabled(req.get("enabled") == null ? 1 : (Boolean.TRUE.equals(req.get("enabled")) || "1".equals(String.valueOf(req.get("enabled"))) ? 1 : 0));
        t.setUpdatedAt(LocalDateTime.now());
        if (id == null) templateMapper.insert(t); else templateMapper.updateById(t);
        return R.ok(t);
    }

    @DeleteMapping("/message-templates/{id}")
    @Audit(module = "消息配置", action = "删除消息模板")
    public R<Void> deleteTemplate(@PathVariable Long id) {
        Perm.require("system:message:manage");
        templateMapper.deleteById(id);
        return R.ok();
    }

    @GetMapping("/message-channels")
    public R<Map<String, Object>> channels() {
        Perm.require("system:message:manage");
        List<Map<String, Object>> list = new ArrayList<>();
        for (SysMessageChannel c : channelMapper.selectList(new LambdaQueryWrapper<SysMessageChannel>().orderByAsc(SysMessageChannel::getId))) {
            list.add(channelRow(c));
        }
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("list", list);
        out.put("smsProviders", SmsSender.SMS_PROVIDERS);
        out.put("subscribeProviders", SmsSender.SUBSCRIBE_PROVIDERS);
        return R.ok(out);
    }

    private Map<String, Object> channelRow(SysMessageChannel c) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", c.getId());
        m.put("channelType", c.getChannelType());
        m.put("provider", c.getProvider());
        m.put("enabled", c.getEnabled());
        m.put("accessKey", MaskUtils.maskKey(c.getAccessKey()));
        m.put("secretKey", c.getSecretKey() == null || c.getSecretKey().isBlank() ? "" : "******");
        m.put("hasSecret", c.getSecretKey() != null && !c.getSecretKey().isBlank());
        m.put("signName", c.getSignName());
        m.put("templateCode", c.getTemplateCode());
        m.put("configJson", c.getConfigJson());
        m.put("updatedAt", c.getUpdatedAt());
        return m;
    }

    @PostMapping("/message-channels/test")
    @Audit(module = "消息配置", action = "测试消息通道")
    public R<Map<String, Object>> testChannel(@RequestBody Map<String, Object> req) {
        Perm.require("system:message:manage");
        String channelType = str(req.get("channelType"));
        String provider = str(req.get("provider"));
        if (!List.of("短信", "小程序订阅消息").contains(channelType)) throw BizException.of("通道类型须为短信或小程序订阅消息");
        if ("短信".equals(channelType) && !smsSender.validSmsProvider(provider)) throw BizException.of("短信渠道须为阿里云、腾讯云、华为云、七牛云或本地日志");
        if ("小程序订阅消息".equals(channelType) && !SmsSender.SUBSCRIBE_PROVIDERS.contains(provider)) throw BizException.of("订阅消息渠道须为微信订阅消息或本地日志");
        SysMessageChannel exist = channelMapper.selectOne(new LambdaQueryWrapper<SysMessageChannel>().eq(SysMessageChannel::getChannelType, channelType).eq(SysMessageChannel::getProvider, provider).last("LIMIT 1"));
        String ak = str(req.get("accessKey")), sk = str(req.get("secretKey"));
        if (exist != null) {
            if (ak == null || ak.isBlank() || ak.contains("****")) ak = exist.getAccessKey();
            if (sk == null || sk.isBlank() || sk.equals("******")) sk = exist.getSecretKey();
        }
        smsSender.testSms(provider, ak, sk, str(req.get("signName")), str(req.get("templateCode")), str(req.get("testPhone")));
        redis.opsForValue().set("campus:" + TenantContext.get() + ":msgtest:" + channelType + ":" + provider, "1", Duration.ofMinutes(10));
        return R.ok(Map.of("message", "通道测试成功，10 分钟内可保存并启用"));
    }

    @PostMapping("/message-channels/save")
    @Audit(module = "消息配置", action = "保存消息通道")
    @Transactional
    public R<Void> saveChannel(@RequestBody Map<String, Object> req) {
        Perm.require("system:message:manage");
        String channelType = str(req.get("channelType"));
        String provider = str(req.get("provider"));
        if (!List.of("短信", "小程序订阅消息").contains(channelType)) throw BizException.of("通道类型须为短信或小程序订阅消息");
        boolean enabled = Boolean.TRUE.equals(req.get("enabled")) || "1".equals(String.valueOf(req.get("enabled")));
        if (enabled && !"LOCAL_LOG".equals(provider)) {
            if (!Boolean.TRUE.equals(redis.hasKey("campus:" + TenantContext.get() + ":msgtest:" + channelType + ":" + provider))) {
                throw BizException.of("请先完成通道测试，测试通过后才能保存启用");
            }
        }
        if (enabled) {
            for (SysMessageChannel other : channelMapper.selectList(new LambdaQueryWrapper<SysMessageChannel>().eq(SysMessageChannel::getChannelType, channelType).eq(SysMessageChannel::getEnabled, 1))) {
                if (!other.getProvider().equals(provider)) {
                    other.setEnabled(0);
                    other.setUpdatedAt(LocalDateTime.now());
                    channelMapper.updateById(other);
                }
            }
        }
        SysMessageChannel c = channelMapper.selectOne(new LambdaQueryWrapper<SysMessageChannel>().eq(SysMessageChannel::getChannelType, channelType).eq(SysMessageChannel::getProvider, provider).last("LIMIT 1"));
        if (c == null) {
            c = new SysMessageChannel();
            c.setTenantId(TenantContext.get());
            c.setChannelType(channelType);
            c.setProvider(provider);
            c.setCreatedAt(LocalDateTime.now());
        }
        String ak = str(req.get("accessKey")), sk = str(req.get("secretKey"));
        if (ak != null && !ak.contains("****")) c.setAccessKey(ak);
        if (sk != null && !sk.isBlank() && !"******".equals(sk)) c.setSecretKey(sk);
        if (req.get("signName") != null) c.setSignName(str(req.get("signName")));
        if (req.get("templateCode") != null) c.setTemplateCode(str(req.get("templateCode")));
        if (req.get("configJson") != null) c.setConfigJson(str(req.get("configJson")));
        c.setEnabled(enabled ? 1 : 0);
        c.setUpdatedAt(LocalDateTime.now());
        if (c.getId() == null) channelMapper.insert(c); else channelMapper.updateById(c);
        return R.ok();
    }

    // ==================== 对象存储 ====================
    @GetMapping("/storage-configs")
    public R<List<Map<String, Object>>> storageConfigs() {
        Perm.require("system:storage:manage");
        List<Map<String, Object>> out = new ArrayList<>();
        for (String provider : List.of("LOCAL", "MINIO", "S3", "OSS", "COS")) {
            SysStorageConfig c = storageMapper.selectOne(new LambdaQueryWrapper<SysStorageConfig>().eq(SysStorageConfig::getProvider, provider).last("LIMIT 1"));
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("provider", provider);
            m.put("providerName", providerName(provider));
            m.put("id", c == null ? null : c.getId());
            m.put("endpoint", c == null ? "" : c.getEndpoint());
            m.put("bucket", c == null ? "" : c.getBucket());
            m.put("accessKey", c == null ? "" : MaskUtils.maskKey(c.getAccessKey()));
            m.put("secretKey", c != null && c.getSecretKey() != null && !c.getSecretKey().isBlank() ? "******" : "");
            m.put("region", c == null ? "" : c.getRegion());
            m.put("domain", c == null ? "" : c.getDomain());
            m.put("enabled", c == null ? 0 : c.getEnabled());
            m.put("updatedAt", c == null ? null : c.getUpdatedAt());
            out.add(m);
        }
        return R.ok(out);
    }

    private String providerName(String p) {
        return switch (p) {
            case "LOCAL" -> "本地存储";
            case "MINIO" -> "MinIO";
            case "S3" -> "Amazon S3";
            case "OSS" -> "阿里云 OSS";
            case "COS" -> "腾讯云 COS";
            default -> p;
        };
    }

    @PostMapping("/storage-configs/test")
    @Audit(module = "对象存储", action = "测试存储连接")
    public R<Map<String, Object>> testStorage(@RequestBody Map<String, Object> req) {
        Perm.require("system:storage:manage");
        String provider = str(req.get("provider"));
        if (!StorageService.PROVIDERS.contains(provider)) throw BizException.of("存储驱动须为本地存储、MinIO、Amazon S3、阿里云 OSS 或腾讯云 COS");
        SysStorageConfig exist = storageMapper.selectOne(new LambdaQueryWrapper<SysStorageConfig>().eq(SysStorageConfig::getProvider, provider).last("LIMIT 1"));
        SysStorageConfig cfg = new SysStorageConfig();
        cfg.setProvider(provider);
        cfg.setEndpoint(str(req.get("endpoint")));
        cfg.setBucket(str(req.get("bucket")));
        cfg.setRegion(str(req.get("region")));
        cfg.setDomain(str(req.get("domain")));
        String ak = str(req.get("accessKey")), sk = str(req.get("secretKey"));
        if (exist != null) {
            if (ak == null || ak.isBlank() || ak.contains("****")) ak = exist.getAccessKey();
            if (sk == null || sk.isBlank() || "******".equals(sk)) sk = exist.getSecretKey();
        }
        cfg.setAccessKey(ak);
        cfg.setSecretKey(sk);
        String msg = storageService.testConnection(cfg);
        redis.opsForValue().set("campus:" + TenantContext.get() + ":storagetest:" + provider, "1", Duration.ofMinutes(10));
        return R.ok(Map.of("message", msg, "provider", provider));
    }

    @PostMapping("/storage-configs/save")
    @Audit(module = "对象存储", action = "保存存储配置")
    @Transactional
    public R<Void> saveStorage(@RequestBody Map<String, Object> req) {
        Perm.require("system:storage:manage");
        String provider = str(req.get("provider"));
        if (!StorageService.PROVIDERS.contains(provider)) throw BizException.of("存储驱动不正确");
        boolean enabled = Boolean.TRUE.equals(req.get("enabled")) || "1".equals(String.valueOf(req.get("enabled")));
        if (enabled && !"LOCAL".equals(provider) && !Boolean.TRUE.equals(redis.hasKey("campus:" + TenantContext.get() + ":storagetest:" + provider))) {
            throw BizException.of("请先完成连接测试，测试通过后才能启用该存储驱动");
        }
        if (enabled) {
            for (SysStorageConfig other : storageMapper.selectList(new LambdaQueryWrapper<SysStorageConfig>().ne(SysStorageConfig::getProvider, provider).eq(SysStorageConfig::getEnabled, 1))) {
                other.setEnabled(0);
                other.setUpdatedAt(LocalDateTime.now());
                storageMapper.updateById(other);
            }
        }
        SysStorageConfig c = storageMapper.selectOne(new LambdaQueryWrapper<SysStorageConfig>().eq(SysStorageConfig::getProvider, provider).last("LIMIT 1"));
        if (c == null) {
            c = new SysStorageConfig();
            c.setTenantId(TenantContext.get());
            c.setProvider(provider);
            c.setCreatedAt(LocalDateTime.now());
        }
        if (req.get("endpoint") != null) c.setEndpoint(str(req.get("endpoint")));
        if (req.get("bucket") != null) c.setBucket(str(req.get("bucket")));
        if (req.get("region") != null) c.setRegion(str(req.get("region")));
        if (req.get("domain") != null) c.setDomain(str(req.get("domain")));
        String ak = str(req.get("accessKey")), sk = str(req.get("secretKey"));
        if (ak != null && !ak.contains("****")) c.setAccessKey(ak);
        if (sk != null && !sk.isBlank() && !"******".equals(sk)) c.setSecretKey(sk);
        c.setEnabled(enabled ? 1 : 0);
        c.setUpdatedAt(LocalDateTime.now());
        if (c.getId() == null) storageMapper.insert(c); else storageMapper.updateById(c);
        return R.ok();
    }

    // ==================== 定时任务日志与导出任务 ====================
    @GetMapping("/job-logs")
    public R<PageResult<SysJobLog>> jobLogs(@RequestParam(required = false) String jobName, @RequestParam(required = false) String status,
                                            @RequestParam(defaultValue = "1") int page, @RequestParam(defaultValue = "20") int size) {
        Perm.require("system:job:view");
        Page<SysJobLog> p = jobLogMapper.selectPage(new Page<>(Math.max(page, 1), Math.min(Math.max(size, 1), 100)),
                new LambdaQueryWrapper<SysJobLog>().like(jobName != null && !jobName.isBlank(), SysJobLog::getJobName, jobName)
                        .eq(status != null && !status.isBlank(), SysJobLog::getStatus, status).orderByDesc(SysJobLog::getId));
        return R.ok(PageResult.of(p.getRecords(), p.getTotal(), p.getCurrent(), p.getSize()));
    }

    @GetMapping("/export-tasks")
    public R<PageResult<SysExportTask>> exportTasks(@RequestParam(defaultValue = "1") int page, @RequestParam(defaultValue = "20") int size) {
        Perm.require("system:export:manage");
        Page<SysExportTask> p = exportTaskMapper.selectPage(new Page<>(Math.max(page, 1), Math.min(Math.max(size, 1), 100)), new LambdaQueryWrapper<SysExportTask>().orderByDesc(SysExportTask::getId));
        return R.ok(PageResult.of(p.getRecords(), p.getTotal(), p.getCurrent(), p.getSize()));
    }
}

/** 字典术语校验代理，统一走 TermValidator 规则。 */
final class DictValidator {
    private DictValidator() {
    }

    static void term(String label, String field) {
        com.quantaida.campus.common.TermValidator.requireValid(label, field);
    }
}
