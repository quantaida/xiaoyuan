package com.quantaida.campus.module.tenant.controller;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.quantaida.campus.common.*;
import com.quantaida.campus.framework.audit.Audit;
import com.quantaida.campus.framework.security.PasswordPolicy;
import com.quantaida.campus.framework.security.SessionService;
import com.quantaida.campus.framework.util.IpUtils;
import com.quantaida.campus.module.system.entity.*;
import com.quantaida.campus.module.system.mapper.*;
import com.quantaida.campus.module.system.service.ExportService;
import com.quantaida.campus.module.tenant.entity.*;
import com.quantaida.campus.module.tenant.mapper.*;
import com.quantaida.campus.module.tenant.service.PlatformAuditService;
import com.quantaida.campus.module.tenant.service.PlatformTenantService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.*;

@RestController
@RequestMapping("/api/platform")
@RequiredArgsConstructor
public class PlatformAdminController {
    private final PlatformTenantService tenantService;
    private final PlatformTenantMapper tenantMapper;
    private final PlatformPlanMapper planMapper;
    private final PlatformBillMapper billMapper;
    private final PlatformParamMapper platformParamMapper;
    private final PlatformAuditMapper platformAuditMapper;
    private final PlatformAuditService platformAuditService;
    private final PlatformTenantDomainMapper domainMapper;
    private final PlatformPortalConfigMapper portalConfigMapper;
    private final SysUserMapper userMapper;
    private final SysRoleMapper roleMapper;
    private final SysUserRoleMapper userRoleMapper;
    private final SysLoginLogMapper loginLogMapper;
    private final SysNoticeMapper noticeMapper;
    private final SysAuditLogMapper auditLogMapper;
    private final SysMessageMapper messageMapper;
    private final PasswordEncoder passwordEncoder;
    private final PasswordPolicy passwordPolicy;
    private final SessionService sessionService;
    private final StringRedisTemplate redis;
    private final ExportService exportService;

    // ==================== 工作台 ====================
    @GetMapping("/dashboard/stats")
    public R<Map<String, Object>> dashboard() {
        Perm.require("platform:dashboard");
        TenantContext.set(0L);
        return R.ok(tenantService.dashboard());
    }

    // ==================== 学校管理 ====================
    @GetMapping("/tenants")
    public R<PageResult<Map<String, Object>>> tenants(@RequestParam(required = false) String keyword,
                                                      @RequestParam(required = false) String status,
                                                      @RequestParam(defaultValue = "1") int page,
                                                      @RequestParam(defaultValue = "20") int size) {
        Perm.require("platform:tenant:view");
        TenantContext.set(0L);
        return R.ok(tenantService.list(keyword, status, page, size));
    }

    @GetMapping("/tenants/options")
    public R<List<Map<String, Object>>> tenantOptions() {
        Perm.require("platform:tenant:view");
        TenantContext.set(0L);
        List<Map<String, Object>> out = new ArrayList<>();
        for (PlatformTenant t : tenantMapper.selectList(new LambdaQueryWrapper<PlatformTenant>()
                .eq(PlatformTenant::getArchiveStatus, 0).orderByAsc(PlatformTenant::getId))) {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("id", t.getId());
            m.put("schoolName", t.getSchoolName());
            m.put("status", t.getStatus());
            m.put("expireDate", t.getExpireDate());
            out.add(m);
        }
        return R.ok(out);
    }

    @GetMapping("/tenants/{id}")
    public R<Map<String, Object>> tenantDetail(@PathVariable Long id) {
        Perm.require("platform:tenant:view");
        TenantContext.set(0L);
        return R.ok(tenantService.detail(id));
    }

    @PostMapping("/tenants")
    @Audit(module = "学校管理", action = "开通学校", platform = true)
    public R<Map<String, Object>> onboard(@RequestBody Map<String, Object> req) {
        Perm.require("platform:tenant:manage");
        TenantContext.set(0L);
        return R.ok(tenantService.onboard(req));
    }

    @PutMapping("/tenants/{id}")
    @Audit(module = "学校管理", action = "编辑学校", platform = true)
    public R<Map<String, Object>> updateTenant(@PathVariable Long id, @RequestBody Map<String, Object> req) {
        Perm.require("platform:tenant:manage");
        TenantContext.set(0L);
        return R.ok(tenantService.update(id, req));
    }

    @PostMapping("/tenants/{id}/disable")
    @Audit(module = "学校管理", action = "停用学校", platform = true)
    public R<Void> disable(@PathVariable Long id, @RequestBody(required = false) Map<String, Object> req) {
        Perm.require("platform:tenant:manage");
        TenantContext.set(0L);
        tenantService.changeStatus(id, "disable", req);
        return R.ok();
    }

    @PostMapping("/tenants/{id}/enable")
    @Audit(module = "学校管理", action = "恢复学校", platform = true)
    public R<Void> enable(@PathVariable Long id, @RequestBody(required = false) Map<String, Object> req) {
        Perm.require("platform:tenant:manage");
        TenantContext.set(0L);
        tenantService.changeStatus(id, "enable", req);
        return R.ok();
    }

    @PostMapping("/tenants/{id}/restore")
    @Audit(module = "学校管理", action = "恢复学校", platform = true)
    public R<Void> restore(@PathVariable Long id, @RequestBody(required = false) Map<String, Object> req) {
        Perm.require("platform:tenant:manage");
        TenantContext.set(0L);
        tenantService.changeStatus(id, "restore", req);
        return R.ok();
    }

    @PostMapping("/tenants/{id}/renew")
    @Audit(module = "学校管理", action = "续期", platform = true)
    public R<Void> renew(@PathVariable Long id, @RequestBody(required = false) Map<String, Object> req) {
        Perm.require("platform:tenant:manage");
        TenantContext.set(0L);
        tenantService.changeStatus(id, "renew", req);
        return R.ok();
    }

    @DeleteMapping("/tenants/{id}")
    @Audit(module = "学校管理", action = "删除学校", platform = true)
    public R<Void> deleteTenant(@PathVariable Long id) {
        Perm.require("platform:tenant:delete");
        TenantContext.set(0L);
        tenantService.delete(id);
        return R.ok();
    }

    @PostMapping("/tenants/{id}/reset-admin-password")
    @Audit(module = "学校管理", action = "重置管理员密码", platform = true)
    public R<Map<String, Object>> resetAdmin(@PathVariable Long id) {
        Perm.require("platform:tenant:reset");
        TenantContext.set(0L);
        tenantService.resetAdminPassword(id);
        return R.ok(Map.of("message", "已重置为初始口令，首次登录须修改密码，旧会话已失效"));
    }

    @PostMapping("/tenants/{id}/quota")
    @Audit(module = "套餐与配额", action = "调整配额", platform = true)
    public R<Void> adjustQuota(@PathVariable Long id, @RequestBody Map<String, Object> req) {
        Perm.require("platform:plan:manage");
        TenantContext.set(0L);
        tenantService.adjustQuota(id, req);
        return R.ok();
    }

    @PostMapping("/tenants/{id}/readonly")
    @Audit(module = "学校管理", action = "进入只读查看", platform = true)
    public R<Map<String, Object>> enterReadOnly(@PathVariable Long id, HttpServletRequest request) {
        Perm.require("platform:view:readonly");
        TenantContext.set(0L);
        return R.ok(tenantService.enterReadOnly(id, IpUtils.clientIp(request)));
    }

    @PostMapping("/view/exit")
    public R<Void> exitReadOnly() {
        tenantService.exitReadOnly();
        return R.ok();
    }

    // ==================== 套餐 ====================
    @GetMapping("/plans")
    public R<List<PlatformPlan>> plans(@RequestParam(required = false) String keyword) {
        Perm.require("platform:plan:view");
        TenantContext.set(0L);
        return R.ok(planMapper.selectList(new LambdaQueryWrapper<PlatformPlan>()
                .like(keyword != null && !keyword.isBlank(), PlatformPlan::getPlanName, keyword)
                .orderByAsc(PlatformPlan::getId)));
    }

    @PostMapping("/plans")
    @Audit(module = "套餐与配额", action = "新增套餐", platform = true)
    public R<PlatformPlan> createPlan(@RequestBody PlatformPlan plan) {
        Perm.require("platform:plan:manage");
        TenantContext.set(0L);
        validatePlan(plan);
        plan.setId(null);
        plan.setDeleted(0);
        plan.setCreatedAt(LocalDateTime.now());
        plan.setUpdatedAt(LocalDateTime.now());
        planMapper.insert(plan);
        return R.ok(plan);
    }

    @PutMapping("/plans/{id}")
    @Audit(module = "套餐与配额", action = "编辑套餐", platform = true)
    public R<PlatformPlan> updatePlan(@PathVariable Long id, @RequestBody PlatformPlan plan) {
        Perm.require("platform:plan:manage");
        TenantContext.set(0L);
        PlatformPlan db = planMapper.selectById(id);
        if (db == null) {
            throw BizException.notFound("套餐不存在");
        }
        validatePlan(plan);
        plan.setId(id);
        plan.setCreatedAt(db.getCreatedAt());
        plan.setDeleted(db.getDeleted());
        plan.setUpdatedAt(LocalDateTime.now());
        planMapper.updateById(plan);
        return R.ok(plan);
    }

    @DeleteMapping("/plans/{id}")
    @Audit(module = "套餐与配额", action = "删除套餐", platform = true)
    public R<Void> deletePlan(@PathVariable Long id) {
        Perm.require("platform:plan:manage");
        TenantContext.set(0L);
        Long used = tenantMapper.selectCount(new LambdaQueryWrapper<PlatformTenant>().eq(PlatformTenant::getPlanId, id).eq(PlatformTenant::getArchiveStatus, 0));
        if (used != null && used > 0) {
            throw BizException.of("该套餐正在被学校使用，无法删除");
        }
        planMapper.deleteById(id);
        return R.ok();
    }

    private void validatePlan(PlatformPlan plan) {
        if (plan.getPlanName() == null || plan.getPlanName().isBlank()) {
            throw BizException.of("请填写套餐名称");
        }
        if (plan.getPrice() == null || plan.getPrice().compareTo(BigDecimal.ZERO) < 0) {
            throw BizException.of("套餐价格不能小于 0");
        }
        if (plan.getSeatLimit() == null || plan.getSeatLimit() < 1) {
            throw BizException.of("席位上限必须大于 0");
        }
        if (plan.getStorageLimitGb() == null || plan.getStorageLimitGb() < 1) {
            throw BizException.of("存储配额必须大于 0");
        }
        if (plan.getSmsLimit() == null || plan.getSmsLimit() < 0 || plan.getApiLimit() == null || plan.getApiLimit() < 0) {
            throw BizException.of("短信与接口配额不能小于 0");
        }
        if (plan.getBillingCycle() == null || plan.getBillingCycle().isBlank()) {
            plan.setBillingCycle("年");
        }
        if (plan.getStatus() == null) {
            plan.setStatus(1);
        }
        if (plan.getMiniappLimit() == null) {
            plan.setMiniappLimit(1);
        }
        if (plan.getTrialEnabled() == null) {
            plan.setTrialEnabled(1);
        }
    }

    // ==================== 账单 ====================
    @GetMapping("/bills")
    public R<PageResult<Map<String, Object>>> bills(@RequestParam(required = false) Long tenantId,
                                             @RequestParam(required = false) String status,
                                             @RequestParam(required = false) String period,
                                             @RequestParam(defaultValue = "1") int page,
                                             @RequestParam(defaultValue = "20") int size) {
        Perm.require("platform:bill:view");
        TenantContext.set(0L);
        Page<PlatformBill> p = billMapper.selectPage(new Page<>(Math.max(page, 1), Math.min(Math.max(size, 1), 100)),
                new LambdaQueryWrapper<PlatformBill>()
                        .eq(tenantId != null, PlatformBill::getTenantId, tenantId)
                        .eq(status != null && !status.isBlank(), PlatformBill::getStatus, status)
                        .eq(period != null && !period.isBlank(), PlatformBill::getBillPeriod, period)
                        .orderByDesc(PlatformBill::getId));
        Map<Long, String> names = new HashMap<>();
        for (PlatformTenant t : tenantMapper.selectList(new LambdaQueryWrapper<>())) {
            names.put(t.getId(), t.getSchoolName());
        }
        // 用 Map 返回，避免把学校名写进账单表
        List<Map<String, Object>> rows = new ArrayList<>();
        for (PlatformBill b : p.getRecords()) {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("id", b.getId());
            m.put("billNo", b.getBillNo());
            m.put("tenantId", b.getTenantId());
            m.put("schoolName", names.getOrDefault(b.getTenantId(), ""));
            m.put("billPeriod", b.getBillPeriod());
            m.put("billingItem", b.getBillingItem());
            m.put("quantity", b.getQuantity());
            m.put("amount", b.getAmount());
            m.put("status", b.getStatus());
            m.put("paidAt", b.getPaidAt());
            m.put("dueDate", b.getDueDate());
            rows.add(m);
        }
        return R.ok(PageResult.of(rows, p.getTotal(), p.getCurrent(), p.getSize()));
    }

    @PostMapping("/bills/generate")
    @Audit(module = "账单与计费", action = "生成账单", platform = true)
    public R<Map<String, Object>> generateBills(@RequestBody(required = false) Map<String, Object> req) {
        Perm.require("platform:bill:manage");
        TenantContext.set(0L);
        String period = req == null || req.get("period") == null ? java.time.YearMonth.now().toString() : String.valueOf(req.get("period"));
        int count = tenantService.generateBills(period);
        return R.ok(Map.of("count", count, "period", period, "message", "已生成 " + count + " 张账单"));
    }

    @PostMapping("/bills/{id}/pay")
    @Audit(module = "账单与计费", action = "标记已支付", platform = true)
    public R<Void> markBillPaid(@PathVariable Long id, @RequestBody(required = false) Map<String, Object> req) {
        Perm.require("platform:bill:manage");
        TenantContext.set(0L);
        String method = req == null || req.get("method") == null ? "线下转账" : String.valueOf(req.get("method"));
        tenantService.markBillPaid(id, method);
        return R.ok();
    }

    @GetMapping("/bills/export")
    public void exportBills(@RequestParam(required = false) String period, @RequestParam(required = false) String status,
                            HttpServletResponse response) {
        Perm.require("platform:bill:view");
        TenantContext.set(0L);
        List<PlatformBill> bills = billMapper.selectList(new LambdaQueryWrapper<PlatformBill>()
                .eq(period != null && !period.isBlank(), PlatformBill::getBillPeriod, period)
                .eq(status != null && !status.isBlank(), PlatformBill::getStatus, status)
                .orderByDesc(PlatformBill::getId));
        Map<Long, String> names = new HashMap<>();
        for (PlatformTenant t : tenantMapper.selectList(new LambdaQueryWrapper<>())) {
            names.put(t.getId(), t.getSchoolName());
        }
        List<List<Object>> rows = new ArrayList<>();
        for (PlatformBill b : bills) {
            rows.add(List.of(b.getBillNo(), names.getOrDefault(b.getTenantId(), ""), b.getBillPeriod(), b.getBillingItem(),
                    b.getQuantity() == null ? 0 : b.getQuantity(), b.getAmount() == null ? BigDecimal.ZERO : b.getAmount(),
                    b.getStatus(), b.getDueDate() == null ? "" : b.getDueDate().toString(),
                    b.getPaidAt() == null ? "" : b.getPaidAt().toString()));
        }
        exportService.export("平台账单", List.of("账单编号", "学校名称", "账期", "计费项", "数量", "金额", "状态", "到期日", "支付时间"), rows, response);
    }

    // ==================== 全局参数 ====================
    @GetMapping("/params")
    public R<List<Map<String, Object>>> params() {
        Perm.require("platform:param:view");
        TenantContext.set(0L);
        List<PlatformParam> all = platformParamMapper.selectList(new LambdaQueryWrapper<PlatformParam>()
                .orderByAsc(PlatformParam::getParamGroup).orderByAsc(PlatformParam::getId));
        Map<Integer, List<Map<String, Object>>> grouped = new LinkedHashMap<>();
        for (PlatformParam p : all) {
            boolean secret = p.getParamKey() != null && (p.getParamKey().toLowerCase().contains("password") || p.getParamKey().toLowerCase().contains("secret"));
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("id", p.getId());
            m.put("paramGroup", p.getParamGroup());
            m.put("paramGroupName", p.getParamGroupName());
            m.put("paramKey", p.getParamKey());
            m.put("paramValue", secret ? "" : p.getParamValue());
            m.put("masked", secret);
            m.put("valueType", p.getValueType());
            m.put("description", p.getDescription());
            grouped.computeIfAbsent(p.getParamGroup(), k -> new ArrayList<>()).add(m);
        }
        List<Map<String, Object>> out = new ArrayList<>();
        grouped.forEach((g, items) -> {
            Map<String, Object> group = new LinkedHashMap<>();
            group.put("group", g);
            group.put("groupName", items.get(0).get("paramGroupName"));
            group.put("items", items);
            out.add(group);
        });
        return R.ok(out);
    }

    @PutMapping("/params")
    @Audit(module = "平台全局参数", action = "保存参数", platform = true)
    public R<Map<String, Object>> saveParams(@RequestBody Map<String, Object> req, HttpServletRequest request) {
        Perm.require("platform:param:edit");
        TenantContext.set(0L);
        Object itemsObj = req.get("items");
        List<?> items = itemsObj instanceof List<?> l ? l : List.of();
        if (items.isEmpty()) {
            throw BizException.of("请提交需要保存的参数");
        }
        LoginUser operator = AuthContext.require();
        int changed = 0;
        for (Object o : items) {
            if (!(o instanceof Map<?, ?> item)) {
                continue;
            }
            String key = item.get("paramKey") == null ? null : String.valueOf(item.get("paramKey"));
            String value = item.get("paramValue") == null ? null : String.valueOf(item.get("paramValue"));
            if (key == null || key.isBlank()) {
                continue;
            }
            PlatformParam db = platformParamMapper.selectOne(new LambdaQueryWrapper<PlatformParam>().eq(PlatformParam::getParamKey, key).last("LIMIT 1"));
            if (db == null) {
                throw BizException.of("参数项不存在：" + key);
            }
            String lowerKey = key.toLowerCase();
            if (lowerKey.contains("password") || lowerKey.contains("secret")) {
                continue; // 密文项不允许经由参数页改写或回显
            }
            validatePlatformParam(key, value);
            if (Objects.equals(value, db.getParamValue())) {
                continue;
            }
            PlatformAudit audit = new PlatformAudit();
            audit.setOperatorId(operator.getUserId());
            audit.setOperatorName(operator.getUsername());
            audit.setTenantId(0L);
            audit.setModule("平台全局参数");
            audit.setAction("修改参数");
            audit.setDetail("参数 " + key + "：" + db.getParamValue() + " → " + value);
            audit.setResult("成功");
            audit.setIp(IpUtils.clientIp(request));
            platformAuditService.save(audit);
            db.setParamValue(value == null ? "" : value.trim());
            db.setUpdatedAt(LocalDateTime.now());
            platformParamMapper.updateById(db);
            changed++;
        }
        return R.ok(Map.of("changed", changed, "message", "参数已保存，变更已写入平台审计"));
    }

    private void validatePlatformParam(String key, String value) {
        String v = value == null ? "" : value.trim();
        if (key.equals("school.trial_days")) {
            int n = intRange(v, 1, 90, "默认试用天数需在 1 到 90 天之间");
            if (n == 0) throw BizException.of("默认试用天数需在 1 到 90 天之间");
        }
        if (key.equals("billing.grace_days")) intRange(v, 0, 30, "逾期宽限天数需在 0 到 30 天之间");
        if (key.equals("billing.bill_day")) intRange(v, 1, 28, "账单日需在 1 到 28 日之间");
        if (key.equals("billing.expire_remind_days")) intRange(v, 0, 180, "到期提醒提前天数需在 0 到 180 天之间");
        if (key.equals("security.login_fail_max")) intRange(v, 1, 20, "登录失败锁定次数需在 1 到 20 次之间");
        if (key.equals("security.login_lock_minutes")) intRange(v, 1, 1440, "登录锁定时长需在 1 到 1440 分钟之间");
        if (key.equals("security.session_timeout_minutes")) intRange(v, 5, 1440, "会话超时需在 5 到 1440 分钟之间");
        if (key.equals("security.password_min_length")) intRange(v, 8, 32, "密码最小长度需在 8 到 32 位之间");
        if (key.equals("security.password_history_count")) intRange(v, 1, 10, "历史口令不可复用次数需在 1 到 10 次之间");
        if (key.startsWith("security.") && key.endsWith("_enabled") || key.endsWith("_popup") || key.equals("school.self_trial_enabled") || key.equals("school.reuse_initial_password")) {
            if (!List.of("true", "false").contains(v)) throw BizException.of("开关参数只能为 true 或 false");
        }
        if (key.equals("portal.unregistered_domain_policy") && !List.of("提示不阻断", "阻断").contains(v)) {
            throw BizException.of("未备案域名策略只能选择：提示不阻断 或 阻断");
        }
        if (key.equals("channel.default_storage") && !List.of("LOCAL", "MINIO", "S3", "OSS", "COS").contains(v)) {
            throw BizException.of("默认对象存储驱动只能选择 LOCAL、MINIO、S3、OSS、COS");
        }
        if (key.equals("channel.default_sms") && !List.of("LOCAL_LOG", "ALIYUN", "TENCENT", "HUAWEI", "QINIU").contains(v)) {
            throw BizException.of("默认短信渠道不在支持范围内");
        }
        if (key.equals("billing.default_price")) {
            try {
                if (new BigDecimal(v).compareTo(BigDecimal.ZERO) < 0) throw new NumberFormatException();
            } catch (Exception e) {
                throw BizException.of("默认单价不能小于 0");
            }
        }
    }

    private int intRange(String v, int min, int max, String msg) {
        try {
            int n = Integer.parseInt(v);
            if (n < min || n > max) throw BizException.of(msg);
            return n;
        } catch (BizException e) {
            throw e;
        } catch (Exception e) {
            throw BizException.of(msg);
        }
    }

    // ==================== 平台审计 ====================
    @GetMapping("/audits")
    public R<PageResult<PlatformAudit>> audits(@RequestParam(required = false) Long tenantId,
                                               @RequestParam(required = false) String keyword,
                                               @RequestParam(required = false) String startDate,
                                               @RequestParam(required = false) String endDate,
                                               @RequestParam(defaultValue = "1") int page,
                                               @RequestParam(defaultValue = "20") int size) {
        Perm.require("platform:audit:view");
        TenantContext.set(0L);
        LambdaQueryWrapper<PlatformAudit> w = new LambdaQueryWrapper<PlatformAudit>()
                .eq(tenantId != null, PlatformAudit::getTenantId, tenantId)
                .and(keyword != null && !keyword.isBlank(), q -> q.like(PlatformAudit::getOperatorName, keyword).or().like(PlatformAudit::getDetail, keyword))
                .ge(startDate != null && !startDate.isBlank(), PlatformAudit::getCreatedAt, startDate == null ? null : startDate + " 00:00:00")
                .le(endDate != null && !endDate.isBlank(), PlatformAudit::getCreatedAt, endDate == null ? null : endDate + " 23:59:59")
                .orderByDesc(PlatformAudit::getId);
        Page<PlatformAudit> p = platformAuditMapper.selectPage(new Page<>(Math.max(page, 1), Math.min(Math.max(size, 1), 100)), w);
        return R.ok(PageResult.of(p.getRecords(), p.getTotal(), p.getCurrent(), p.getSize()));
    }

    @GetMapping("/audits/export")
    public void exportAudits(@RequestParam(required = false) Long tenantId, HttpServletResponse response) {
        Perm.require("platform:audit:view");
        TenantContext.set(0L);
        List<PlatformAudit> list = platformAuditMapper.selectList(new LambdaQueryWrapper<PlatformAudit>()
                .eq(tenantId != null, PlatformAudit::getTenantId, tenantId).orderByDesc(PlatformAudit::getId).last("LIMIT 5000"));
        List<List<Object>> rows = new ArrayList<>();
        for (PlatformAudit a : list) {
            rows.add(List.of(a.getId(), a.getOperatorName(), a.getTenantId(), a.getModule(), a.getAction(), a.getDetail(),
                    a.getResult(), a.getIp(), a.getCreatedAt() == null ? "" : a.getCreatedAt().toString()));
        }
        exportService.export("平台审计", List.of("编号", "操作人", "学校标识", "模块", "动作", "详情", "结果", "IP", "时间"), rows, response);
    }

    // ==================== 平台账号与角色 ====================
    @GetMapping("/roles")
    public R<List<SysRole>> platformRoles() {
        Perm.require("platform:account:manage");
        TenantContext.set(0L);
        return R.ok(roleMapper.selectList(new LambdaQueryWrapper<SysRole>().eq(SysRole::getRoleSide, "PLATFORM").orderByAsc(SysRole::getId)));
    }

    @GetMapping("/accounts")
    public R<PageResult<Map<String, Object>>> accounts(@RequestParam(required = false) String keyword,
                                                       @RequestParam(defaultValue = "1") int page,
                                                       @RequestParam(defaultValue = "20") int size) {
        Perm.require("platform:account:manage");
        TenantContext.set(0L);
        Page<SysUser> p = userMapper.selectPage(new Page<>(Math.max(page, 1), Math.min(Math.max(size, 1), 100)),
                new LambdaQueryWrapper<SysUser>().like(keyword != null && !keyword.isBlank(), SysUser::getUsername, keyword)
                        .orderByAsc(SysUser::getId));
        Map<Long, String> roleName = new HashMap<>();
        for (SysRole r : roleMapper.selectList(new LambdaQueryWrapper<SysRole>().eq(SysRole::getRoleSide, "PLATFORM"))) {
            roleName.put(r.getId(), r.getRoleName());
        }
        List<Map<String, Object>> rows = new ArrayList<>();
        for (SysUser u : p.getRecords()) {
            rows.add(accountRow(u, roleName));
        }
        return R.ok(PageResult.of(rows, p.getTotal(), p.getCurrent(), p.getSize()));
    }

    private Map<String, Object> accountRow(SysUser u, Map<Long, String> roleNames) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", u.getId());
        m.put("username", u.getUsername());
        m.put("realName", u.getRealName());
        m.put("userType", u.getUserType());
        m.put("phone", MaskUtils.maskPhone(u.getPhone()));
        m.put("status", u.getStatus());
        m.put("mustChangePwd", u.getMustChangePwd());
        m.put("passwordSet", u.getPasswordHash() != null && !u.getPasswordHash().isBlank());
        m.put("lastLoginAt", u.getLastLoginAt());
        List<Long> roleIds = new ArrayList<>();
        List<String> names = new ArrayList<>();
        for (SysUserRole ur : userRoleMapper.selectList(new LambdaQueryWrapper<SysUserRole>().eq(SysUserRole::getUserId, u.getId()))) {
            roleIds.add(ur.getRoleId());
            names.add(roleNames.getOrDefault(ur.getRoleId(), "未知角色"));
        }
        m.put("roleIds", roleIds);
        m.put("roleNames", names);
        m.put("createdAt", u.getCreatedAt());
        return m;
    }

    @PostMapping("/accounts")
    @Audit(module = "平台账号与角色", action = "新增平台账号", platform = true)
    @Transactional
    public R<Map<String, Object>> createAccount(@RequestBody Map<String, Object> req) {
        Perm.require("platform:account:manage");
        TenantContext.set(0L);
        String username = str(req.get("username"));
        if (username == null || !username.matches("^[A-Za-z0-9_]{3,32}$")) {
            throw BizException.of("账号需为 3 到 32 位字母、数字或下划线");
        }
        if (userMapper.selectCount(new LambdaQueryWrapper<SysUser>().eq(SysUser::getUsername, username)) > 0) {
            throw BizException.of("该账号已存在");
        }
        String realName = str(req.get("realName"));
        if (realName == null || realName.isBlank()) {
            throw BizException.of("请填写姓名");
        }
        List<Long> roleIds = longList(req.get("roleIds"));
        if (roleIds.isEmpty()) {
            throw BizException.of("请至少选择一个平台角色");
        }
        String password = str(req.get("password"));
        if (password == null || password.isBlank()) {
            password = passwordPolicy.generateRandom(12);
        }
        passwordPolicy.validate(password, username);
        SysUser u = new SysUser();
        u.setTenantId(0L);
        u.setUsername(username);
        u.setPasswordHash(passwordEncoder.encode(password));
        u.setRealName(realName);
        u.setPhone(str(req.get("phone")));
        u.setEmail(str(req.get("email")));
        u.setUserType("平台运营");
        u.setCertified(1);
        u.setBanned(0);
        u.setStatus(1);
        u.setMustChangePwd(1);
        u.setWorkStatus("在岗");
        u.setCreatedAt(LocalDateTime.now());
        u.setUpdatedAt(LocalDateTime.now());
        userMapper.insert(u);
        bindPlatformRoles(u.getId(), roleIds);
        // 零回显：不返回口令，仅提示已设置
        return R.ok(Map.of("id", u.getId(), "username", u.getUsername(), "message", "平台账号已创建，首次登录须修改密码"));
    }

    @PutMapping("/accounts/{id}")
    @Audit(module = "平台账号与角色", action = "编辑平台账号", platform = true)
    @Transactional
    public R<Void> updateAccount(@PathVariable Long id, @RequestBody Map<String, Object> req) {
        Perm.require("platform:account:manage");
        TenantContext.set(0L);
        SysUser u = userMapper.selectById(id);
        if (u == null) {
            throw BizException.notFound("账号不存在");
        }
        if (req.get("realName") != null) u.setRealName(str(req.get("realName")));
        if (req.get("phone") != null) u.setPhone(str(req.get("phone")));
        if (req.get("email") != null) u.setEmail(str(req.get("email")));
        if (req.get("status") != null) u.setStatus(Integer.parseInt(String.valueOf(req.get("status"))));
        u.setUpdatedAt(LocalDateTime.now());
        userMapper.updateById(u);
        if (req.get("roleIds") != null) {
            List<Long> roleIds = longList(req.get("roleIds"));
            if (roleIds.isEmpty()) {
                throw BizException.of("请至少选择一个平台角色");
            }
            if (Objects.equals(id, AuthContext.require().getUserId()) && u.getStatus() != null && u.getStatus() == 0) {
                throw BizException.of("不能停用当前登录账号");
            }
            userRoleMapper.delete(new LambdaQueryWrapper<SysUserRole>().eq(SysUserRole::getUserId, id));
            bindPlatformRoles(id, roleIds);
        }
        if (u.getStatus() != null && u.getStatus() == 0) {
            sessionService.invalidateUser(0L, id);
        }
        return R.ok();
    }

    @PostMapping("/accounts/{id}/reset-password")
    @Audit(module = "平台账号与角色", action = "重置平台账号密码", platform = true)
    public R<Map<String, Object>> resetAccountPassword(@PathVariable Long id) {
        Perm.require("platform:account:manage");
        TenantContext.set(0L);
        SysUser u = userMapper.selectById(id);
        if (u == null) {
            throw BizException.notFound("账号不存在");
        }
        String random = passwordPolicy.generateRandom(12);
        u.setPasswordHash(passwordEncoder.encode(random));
        u.setMustChangePwd(1);
        u.setUpdatedAt(LocalDateTime.now());
        userMapper.updateById(u);
        sessionService.invalidateUser(0L, id);
        // 零回显：随机口令不通过接口返回，仅提示已重置
        return R.ok(Map.of("message", "已重置为随机口令并强制首次登录修改，旧会话已失效"));
    }

    private void bindPlatformRoles(Long userId, List<Long> roleIds) {
        for (Long roleId : roleIds) {
            SysRole r = roleMapper.selectById(roleId);
            if (r == null || !"PLATFORM".equals(r.getRoleSide())) {
                throw BizException.of("只能分配平台侧角色");
            }
            SysUserRole ur = new SysUserRole();
            ur.setTenantId(0L);
            ur.setUserId(userId);
            ur.setRoleId(roleId);
            ur.setCreatedAt(LocalDateTime.now());
            userRoleMapper.insert(ur);
        }
    }

    // ==================== 平台公告 ====================
    @GetMapping("/notices")
    public R<PageResult<SysNotice>> notices(@RequestParam(required = false) String keyword,
                                            @RequestParam(defaultValue = "1") int page,
                                            @RequestParam(defaultValue = "20") int size) {
        Perm.require("platform:notice:manage");
        TenantContext.set(0L);
        Page<SysNotice> p = noticeMapper.selectPage(new Page<>(Math.max(page, 1), Math.min(Math.max(size, 1), 100)),
                new LambdaQueryWrapper<SysNotice>().like(keyword != null && !keyword.isBlank(), SysNotice::getTitle, keyword).orderByDesc(SysNotice::getId));
        return R.ok(PageResult.of(p.getRecords(), p.getTotal(), p.getCurrent(), p.getSize()));
    }

    @PostMapping("/notices")
    @Audit(module = "平台公告", action = "发布公告", platform = true)
    public R<SysNotice> createNotice(@RequestBody SysNotice n) {
        Perm.require("platform:notice:manage");
        TenantContext.set(0L);
        if (n.getTitle() == null || n.getTitle().isBlank()) {
            throw BizException.of("请填写公告标题");
        }
        n.setId(null);
        n.setTenantId(0L);
        n.setStatus(n.getStatus() == null || n.getStatus().isBlank() ? "已发布" : n.getStatus());
        if (n.getNoticeScope() == null || n.getNoticeScope().isBlank()) {
            n.setNoticeScope("全部学校");
        }
        if ("已发布".equals(n.getStatus()) && n.getPublishAt() == null) {
            n.setPublishAt(LocalDateTime.now());
        }
        n.setDeleted(0);
        n.setCreatedAt(LocalDateTime.now());
        n.setUpdatedAt(LocalDateTime.now());
        noticeMapper.insert(n);
        return R.ok(n);
    }

    @PutMapping("/notices/{id}")
    @Audit(module = "平台公告", action = "编辑公告", platform = true)
    public R<SysNotice> updateNotice(@PathVariable Long id, @RequestBody SysNotice n) {
        Perm.require("platform:notice:manage");
        TenantContext.set(0L);
        SysNotice db = noticeMapper.selectById(id);
        if (db == null) {
            throw BizException.notFound("公告不存在");
        }
        n.setId(id);
        n.setTenantId(0L);
        n.setCreatedAt(db.getCreatedAt());
        n.setUpdatedAt(LocalDateTime.now());
        noticeMapper.updateById(n);
        return R.ok(n);
    }

    @DeleteMapping("/notices/{id}")
    @Audit(module = "平台公告", action = "删除公告", platform = true)
    public R<Void> deleteNotice(@PathVariable Long id) {
        Perm.require("platform:notice:manage");
        TenantContext.set(0L);
        noticeMapper.deleteById(id);
        return R.ok();
    }

    // ==================== 域名管理 ====================
    @GetMapping("/domains")
    public R<List<PlatformTenantDomain>> domains(@RequestParam(required = false) Long tenantId) {
        Perm.require("platform:tenant:view");
        TenantContext.set(0L);
        return R.ok(domainMapper.selectList(new LambdaQueryWrapper<PlatformTenantDomain>()
                .eq(tenantId != null, PlatformTenantDomain::getTenantId, tenantId).orderByDesc(PlatformTenantDomain::getId)));
    }

    @PostMapping("/domains")
    @Audit(module = "门户与域名", action = "登记域名", platform = true)
    public R<PlatformTenantDomain> addDomain(@RequestBody Map<String, Object> req) {
        Perm.require("platform:tenant:manage");
        TenantContext.set(0L);
        Long tenantId = longVal(req.get("tenantId"));
        String domain = str(req.get("domain"));
        if (tenantId == null || tenantMapper.selectById(tenantId) == null) {
            throw BizException.of("请选择所属学校");
        }
        if (domain == null || !domain.matches("^[a-zA-Z0-9]([a-zA-Z0-9-]{0,61}[a-zA-Z0-9])?(\\.[a-zA-Z0-9]([a-zA-Z0-9-]{0,61}[a-zA-Z0-9])?)+$")) {
            throw BizException.of("域名格式不正确");
        }
        domain = domain.toLowerCase(Locale.ROOT);
        // 域名全局唯一：冲突时只提示已被占用，绝不暴露已绑定学校名称
        if (domainMapper.selectCount(new LambdaQueryWrapper<PlatformTenantDomain>().eq(PlatformTenantDomain::getDomain, domain)) > 0) {
            throw BizException.conflict("该域名已被占用，请更换其他域名");
        }
        if (Boolean.TRUE.equals(redis.hasKey("campus:0:domain-cooldown:" + domain))) {
            throw BizException.of("该域名刚解绑，处于 7 天冷却期，暂不可重新绑定");
        }
        PlatformTenantDomain d = new PlatformTenantDomain();
        d.setTenantId(tenantId);
        d.setDomain(domain);
        d.setDomainType(str(req.get("domainType")) == null ? "自定义域名" : str(req.get("domainType")));
        d.setVerifyStatus("待校验");
        d.setVerifyValue("campus-verify=" + UUID.randomUUID().toString().replace("-", ""));
        d.setCertStatus("未签发");
        d.setEnabled(0);
        d.setCreatedAt(LocalDateTime.now());
        d.setUpdatedAt(LocalDateTime.now());
        domainMapper.insert(d);
        return R.ok(d);
    }

    @PostMapping("/domains/{id}/verify")
    @Audit(module = "门户与域名", action = "校验域名", platform = true)
    public R<PlatformTenantDomain> verifyDomain(@PathVariable Long id, @RequestBody(required = false) Map<String, Object> req) {
        Perm.require("platform:tenant:manage");
        TenantContext.set(0L);
        PlatformTenantDomain d = domainMapper.selectById(id);
        if (d == null) {
            throw BizException.notFound("域名记录不存在");
        }
        boolean verified = req != null && Boolean.TRUE.equals(req.get("verified"));
        if (!verified) {
            throw BizException.of("域名解析尚未生效，请按校验值配置 CNAME 或 TXT 记录后重试");
        }
        d.setVerifyStatus("已校验");
        d.setEnabled(1);
        d.setLastVerifiedAt(LocalDateTime.now());
        d.setUpdatedAt(LocalDateTime.now());
        domainMapper.updateById(d);
        return R.ok(d);
    }

    @PostMapping("/domains/{id}/cert")
    @Audit(module = "门户与域名", action = "登记证书到期日", platform = true)
    public R<PlatformTenantDomain> registerCert(@PathVariable Long id, @RequestBody Map<String, Object> req) {
        Perm.require("platform:tenant:manage");
        TenantContext.set(0L);
        PlatformTenantDomain d = domainMapper.selectById(id);
        if (d == null) {
            throw BizException.notFound("域名记录不存在");
        }
        if (!"已校验".equals(d.getVerifyStatus())) {
            throw BizException.of("域名校验通过后才可签发或登记证书");
        }
        String certStatus = str(req.get("certStatus"));
        String expire = str(req.get("certExpireDate"));
        if (certStatus == null || !List.of("未签发", "已签发", "即将到期", "已过期").contains(certStatus)) {
            throw BizException.of("请选择正确的证书状态");
        }
        if (!"未签发".equals(certStatus) && (expire == null || expire.isBlank())) {
            throw BizException.of("请逐域名登记证书到期日");
        }
        if (expire != null && !expire.isBlank()) {
            try {
                d.setCertExpireDate(LocalDate.parse(expire));
            } catch (Exception e) {
                throw BizException.of("证书到期日格式应为 年-月-日");
            }
        }
        d.setCertStatus(certStatus);
        d.setUpdatedAt(LocalDateTime.now());
        domainMapper.updateById(d);
        return R.ok(d);
    }

    @DeleteMapping("/domains/{id}")
    @Audit(module = "门户与域名", action = "解绑域名", platform = true)
    public R<Void> deleteDomain(@PathVariable Long id) {
        Perm.require("platform:tenant:manage");
        TenantContext.set(0L);
        PlatformTenantDomain d = domainMapper.selectById(id);
        if (d == null) {
            throw BizException.notFound("域名记录不存在");
        }
        domainMapper.deleteById(id);
        redis.opsForValue().set("campus:0:domain-cooldown:" + d.getDomain(), "1", Duration.ofDays(7));
        return R.ok();
    }

    // ==================== 门户品牌配置 ====================
    @GetMapping("/portal-config")
    public R<PlatformPortalConfig> portalConfig(@RequestParam(required = false) Long tenantId) {
        Perm.require("platform:tenant:view");
        TenantContext.set(0L);
        PlatformPortalConfig c = portalConfigMapper.selectOne(new LambdaQueryWrapper<PlatformPortalConfig>()
                .eq(PlatformPortalConfig::getTenantId, tenantId == null ? 0L : tenantId).last("LIMIT 1"));
        return R.ok(c);
    }

    @PutMapping("/portal-config")
    @Audit(module = "门户与域名", action = "保存门户品牌配置", platform = true)
    public R<PlatformPortalConfig> savePortalConfig(@RequestBody PlatformPortalConfig cfg) {
        Perm.require("platform:tenant:manage");
        TenantContext.set(0L);
        Long tid = cfg.getTenantId() == null ? 0L : cfg.getTenantId();
        PlatformPortalConfig db = portalConfigMapper.selectOne(new LambdaQueryWrapper<PlatformPortalConfig>()
                .eq(PlatformPortalConfig::getTenantId, tid).last("LIMIT 1"));
        cfg.setTenantId(tid);
        cfg.setOwnerType(tid == 0L ? "PLATFORM" : "SCHOOL");
        if (db == null) {
            cfg.setId(null);
            cfg.setCreatedAt(LocalDateTime.now());
            cfg.setUpdatedAt(LocalDateTime.now());
            portalConfigMapper.insert(cfg);
        } else {
            cfg.setId(db.getId());
            cfg.setCreatedAt(db.getCreatedAt());
            cfg.setUpdatedAt(LocalDateTime.now());
            portalConfigMapper.updateById(cfg);
        }
        return R.ok(cfg);
    }

    private String str(Object o) {
        return o == null ? null : String.valueOf(o).trim();
    }

    private Long longVal(Object o) {
        if (o == null || String.valueOf(o).isBlank()) return null;
        try {
            return Long.parseLong(String.valueOf(o).trim());
        } catch (Exception e) {
            return null;
        }
    }

    private List<Long> longList(Object o) {
        List<Long> out = new ArrayList<>();
        if (o instanceof Collection<?> c) {
            for (Object x : c) {
                Long v = longVal(x);
                if (v != null) out.add(v);
            }
        }
        return out;
    }
}
