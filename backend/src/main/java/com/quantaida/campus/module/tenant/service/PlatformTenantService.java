package com.quantaida.campus.module.tenant.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.quantaida.campus.common.*;
import com.quantaida.campus.framework.security.SessionService;
import com.quantaida.campus.module.system.entity.SysLoginLog;
import com.quantaida.campus.module.system.entity.SysRole;
import com.quantaida.campus.module.system.entity.SysUser;
import com.quantaida.campus.module.system.mapper.SysLoginLogMapper;
import com.quantaida.campus.module.system.mapper.SysRoleMapper;
import com.quantaida.campus.module.system.mapper.SysUserMapper;
import com.quantaida.campus.module.tenant.entity.*;
import com.quantaida.campus.module.tenant.mapper.*;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.util.*;

@Service
@RequiredArgsConstructor
public class PlatformTenantService {
    private final PlatformTenantMapper tenantMapper;
    private final PlatformPlanMapper planMapper;
    private final PlatformTenantQuotaUsageMapper usageMapper;
    private final PlatformBillMapper billMapper;
    private final PlatformAuditMapper auditMapper;
    private final PlatformParamMapper platformParamMapper;
    private final SysUserMapper userMapper;
    private final SysRoleMapper roleMapper;
    private final SysLoginLogMapper loginLogMapper;
    private final TenantInitService initService;
    private final SessionService sessionService;
    private final PlatformAuditService platformAuditService;

    /** 列表（筛选状态 / 搜索名称） */
    public PageResult<Map<String, Object>> list(String keyword, String status, int page, int size) {
        Page<PlatformTenant> p = tenantMapper.selectPage(new Page<>(Math.max(page, 1), Math.min(Math.max(size, 1), 100)),
                new LambdaQueryWrapper<PlatformTenant>()
                        .eq(PlatformTenant::getArchiveStatus, 0)
                        .eq(status != null && !status.isBlank(), PlatformTenant::getStatus, status)
                        .and(keyword != null && !keyword.isBlank(), w -> w.like(PlatformTenant::getSchoolName, keyword)
                                .or().like(PlatformTenant::getCity, keyword))
                        .orderByDesc(PlatformTenant::getId));
        List<Map<String, Object>> rows = new ArrayList<>();
        for (PlatformTenant t : p.getRecords()) {
            rows.add(toRow(t));
        }
        return PageResult.of(rows, p.getTotal(), p.getCurrent(), p.getSize());
    }

    private Map<String, Object> toRow(PlatformTenant t) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", t.getId());
        m.put("schoolName", t.getSchoolName());
        m.put("schoolType", t.getSchoolType());
        m.put("city", t.getCity());
        m.put("contactName", t.getContactName());
        m.put("contactPhone", MaskUtils.maskPhone(t.getContactPhone()));
        m.put("planId", t.getPlanId());
        PlatformPlan plan = t.getPlanId() == null ? null : planMapper.selectById(t.getPlanId());
        m.put("planName", plan == null ? "" : plan.getPlanName());
        m.put("status", t.getStatus());
        m.put("trialEndDate", t.getTrialEndDate());
        m.put("expireDate", t.getExpireDate());
        m.put("seatLimit", t.getSeatLimit());
        m.put("miniappLimit", t.getMiniappLimit());
        m.put("storageLimitGb", t.getStorageLimitGb());
        m.put("smsLimit", t.getSmsLimit());
        m.put("apiLimit", t.getApiLimit());
        m.put("usedSeats", countUsers(t.getId()));
        PlatformTenantQuotaUsage usage = latestUsage(t.getId());
        m.put("usedStorageMb", usage == null ? 0 : usage.getUsedStorageMb());
        m.put("usedSms", usage == null ? 0 : usage.getUsedSms());
        m.put("usedApi", usage == null ? 0 : usage.getUsedApi());
        m.put("createdAt", t.getCreatedAt());
        return m;
    }

    private long countUsers(Long tenantId) {
        Long prev = TenantContext.get();
        TenantContext.set(tenantId);
        try {
            return userMapper.selectCount(new LambdaQueryWrapper<>());
        } finally {
            TenantContext.set(prev);
        }
    }

    private PlatformTenantQuotaUsage latestUsage(Long tenantId) {
        return usageMapper.selectOne(new LambdaQueryWrapper<PlatformTenantQuotaUsage>()
                .eq(PlatformTenantQuotaUsage::getTenantId, tenantId).orderByDesc(PlatformTenantQuotaUsage::getId).last("LIMIT 1"));
    }

    public Map<String, Object> detail(Long id) {
        PlatformTenant t = requireTenant(id);
        Map<String, Object> m = toRow(t);
        m.put("remark", t.getRemark());
        m.put("archiveStatus", t.getArchiveStatus());
        m.put("accountCount", countUsers(id));
        m.put("usage", latestUsage(id));
        m.put("bills", billMapper.selectList(new LambdaQueryWrapper<PlatformBill>().eq(PlatformBill::getTenantId, id).orderByDesc(PlatformBill::getId).last("LIMIT 10")));
        m.put("recentAudits", auditMapper.selectList(new LambdaQueryWrapper<PlatformAudit>().eq(PlatformAudit::getTenantId, id).orderByDesc(PlatformAudit::getId).last("LIMIT 10")));
        Long prev = TenantContext.get();
        TenantContext.set(id);
        try {
            m.put("recentLogins", loginLogMapper.selectList(new LambdaQueryWrapper<SysLoginLog>().orderByDesc(SysLoginLog::getId).last("LIMIT 10")));
        } finally {
            TenantContext.set(prev);
        }
        return m;
    }

    public PlatformTenant requireTenant(Long id) {
        PlatformTenant t = tenantMapper.selectById(id);
        if (t == null) {
            throw BizException.notFound("学校不存在");
        }
        return t;
    }

    @Transactional
    public Map<String, Object> onboard(Map<String, Object> req) {
        String schoolName = str(req.get("schoolName"));
        if (schoolName == null || schoolName.isBlank()) {
            throw BizException.of("请填写学校名称");
        }
        Long dup = tenantMapper.selectCount(new LambdaQueryWrapper<PlatformTenant>().eq(PlatformTenant::getSchoolName, schoolName.trim()));
        if (dup != null && dup > 0) {
            throw BizException.of("该学校已开通，请勿重复开通");
        }
        Long planId = longVal(req.get("planId"));
        PlatformPlan plan = planId == null ? null : planMapper.selectById(planId);
        if (plan != null && plan.getStatus() != null && plan.getStatus() != 1) {
            throw BizException.of("所选套餐已停用，请选择其他套餐");
        }
        PlatformTenant t = new PlatformTenant();
        t.setTenantCode("t" + UUID.randomUUID().toString().replace("-", "").substring(0, 16));
        t.setSchoolName(schoolName.trim());
        t.setSchoolType(strOr(req.get("schoolType"), "本科院校"));
        t.setCity(str(req.get("city")));
        t.setContactName(str(req.get("contactName")));
        t.setContactPhone(str(req.get("contactPhone")));
        t.setPlanId(planId);
        String planName = str(req.get("planName"));
        if (plan != null) {
            t.setSeatLimit(plan.getSeatLimit());
            t.setMiniappLimit(plan.getMiniappLimit());
            t.setStorageLimitGb(plan.getStorageLimitGb());
            t.setSmsLimit(plan.getSmsLimit());
            t.setApiLimit(plan.getApiLimit());
        }
        int trialDays = intParam("school.trial_days", 14);
        if (trialDays < 1 || trialDays > 90) {
            trialDays = 14;
        }
        LocalDate today = LocalDate.now();
        t.setTrialEndDate(today.plusDays(trialDays));
        t.setExpireDate(today.plusDays(trialDays));
        t.setStatus("试用");
        t.setArchiveStatus(0);
        t.setSeatLimit(intOr(req.get("seatLimit"), t.getSeatLimit() == null ? 500 : t.getSeatLimit()));
        t.setMiniappLimit(intOr(req.get("miniappLimit"), t.getMiniappLimit() == null ? 1 : t.getMiniappLimit()));
        t.setStorageLimitGb(intOr(req.get("storageLimitGb"), t.getStorageLimitGb() == null ? 20 : t.getStorageLimitGb()));
        t.setSmsLimit(intOr(req.get("smsLimit"), t.getSmsLimit() == null ? 1000 : t.getSmsLimit()));
        t.setApiLimit(longOr(req.get("apiLimit"), t.getApiLimit() == null ? 100000L : t.getApiLimit()));
        t.setRemark(str(req.get("remark")));
        t.setCreatedAt(LocalDateTime.now());
        t.setUpdatedAt(LocalDateTime.now());
        tenantMapper.insert(t);
        initService.initializeTenant(t.getId(), t.getSchoolName());
        recordPlatformAudit("学校管理", "开通学校", "开通学校：" + t.getSchoolName(), t.getId(), null, true);

        Map<String, Object> out = new LinkedHashMap<>();
        out.put("id", t.getId());
        out.put("schoolName", t.getSchoolName());
        out.put("status", t.getStatus());
        out.put("trialEndDate", t.getTrialEndDate());
        out.put("message", "学校开通成功，学校管理员账号已生成，首次登录须修改初始密码");
        return out;
    }

    @Transactional
    public Map<String, Object> update(Long id, Map<String, Object> req) {
        PlatformTenant t = requireTenant(id);
        if (t.getArchiveStatus() != null && t.getArchiveStatus() == 1) {
            throw BizException.of("该学校已归档，无法编辑");
        }
        if (req.get("schoolName") != null) {
            String name = str(req.get("schoolName"));
            if (name == null || name.isBlank()) {
                throw BizException.of("请填写学校名称");
            }
            Long dup = tenantMapper.selectCount(new LambdaQueryWrapper<PlatformTenant>()
                    .eq(PlatformTenant::getSchoolName, name.trim()).ne(PlatformTenant::getId, id));
            if (dup != null && dup > 0) {
                throw BizException.of("学校名称已存在");
            }
            t.setSchoolName(name.trim());
        }
        if (req.get("schoolType") != null) t.setSchoolType(str(req.get("schoolType")));
        if (req.get("city") != null) t.setCity(str(req.get("city")));
        if (req.get("contactName") != null) t.setContactName(str(req.get("contactName")));
        if (req.get("contactPhone") != null) t.setContactPhone(str(req.get("contactPhone")));
        if (req.get("remark") != null) t.setRemark(str(req.get("remark")));
        if (req.get("planId") != null) {
            PlatformPlan plan = planMapper.selectById(longVal(req.get("planId")));
            if (plan == null) throw BizException.of("所选套餐不存在");
            t.setPlanId(plan.getId());
            t.setSeatLimit(plan.getSeatLimit());
            t.setMiniappLimit(plan.getMiniappLimit());
            t.setStorageLimitGb(plan.getStorageLimitGb());
            t.setSmsLimit(plan.getSmsLimit());
            t.setApiLimit(plan.getApiLimit());
        }
        t.setUpdatedAt(LocalDateTime.now());
        tenantMapper.updateById(t);
        recordPlatformAudit("学校管理", "编辑学校", "编辑学校：" + t.getSchoolName(), id, null, true);
        return toRow(t);
    }

    @Transactional
    public void changeStatus(Long id, String action, Map<String, Object> req) {
        PlatformTenant t = requireTenant(id);
        if (t.getArchiveStatus() != null && t.getArchiveStatus() == 1) {
            throw BizException.of("该学校已归档，无法操作");
        }
        String before = t.getStatus();
        String after;
        switch (action) {
            case "disable" -> {
                if ("停用".equals(before)) throw BizException.of("该学校已停用，无需重复操作");
                after = "停用";
            }
            case "enable", "restore" -> {
                LocalDate expire = "trial".equals(str(req == null ? null : req.get("mode")))
                        ? t.getTrialEndDate() : t.getExpireDate();
                if (expire != null && expire.isBefore(LocalDate.now())) {
                    throw BizException.of("该学校服务已到期，请先续期");
                }
                after = "正常";
                if ("试用".equals(req == null ? null : req.get("mode")) && t.getTrialEndDate() != null
                        && !t.getTrialEndDate().isBefore(LocalDate.now())) {
                    after = "试用";
                }
            }
            case "renew" -> {
                int months = req == null ? 12 : intOr(req.get("months"), 12);
                if (months < 1 || months > 36) {
                    throw BizException.of("续期月数需在 1 到 36 个月之间");
                }
                LocalDate base = t.getExpireDate() == null || t.getExpireDate().isBefore(LocalDate.now())
                        ? LocalDate.now() : t.getExpireDate();
                t.setExpireDate(base.plusMonths(months));
                after = "正常";
                recordPlatformAudit("学校管理", "续期", "学校 " + t.getSchoolName() + " 续期 " + months + " 个月，到期日 " + t.getExpireDate(), id, before + "→" + after, true);
            }
            default -> throw BizException.of("不支持的学校状态操作");
        }
        t.setStatus(after);
        t.setUpdatedAt(LocalDateTime.now());
        tenantMapper.updateById(t);
        if ("disable".equals(action) || "enable".equals(action) || "restore".equals(action)) {
            recordPlatformAudit("学校管理", "disable".equals(action) ? "停用学校" : "恢复学校",
                    "学校 " + t.getSchoolName() + " 状态变更：" + before + " → " + after, id, before + "→" + after, true);
        }
    }

    @Transactional
    public void delete(Long id) {
        PlatformTenant t = requireTenant(id);
        if (t.getArchiveStatus() != null && t.getArchiveStatus() == 1) {
            throw BizException.of("该学校已归档");
        }
        String before = t.getStatus();
        t.setArchiveStatus(1);
        t.setStatus("停用");
        t.setUpdatedAt(LocalDateTime.now());
        tenantMapper.updateById(t);
        recordPlatformAudit("学校管理", "删除学校", "学校 " + t.getSchoolName() + " 已归档，业务数据保留且不影响其他学校", id, before + "→已归档", true);
    }

    @Transactional
    public void resetAdminPassword(Long id) {
        PlatformTenant t = requireTenant(id);
        if (t.getArchiveStatus() != null && t.getArchiveStatus() == 1) {
            throw BizException.of("该学校已归档，无法操作");
        }
        Long prev = TenantContext.get();
        TenantContext.set(id);
        try {
            SysUser admin = userMapper.selectOne(new LambdaQueryWrapper<SysUser>().eq(SysUser::getUsername, "admin").last("LIMIT 1"));
            if (admin == null) {
                throw BizException.of("该学校管理员账号不存在");
            }
            admin.setPasswordHash(initService.adminInitialHash());
            admin.setMustChangePwd(1);
            admin.setUpdatedAt(LocalDateTime.now());
            userMapper.updateById(admin);
            sessionService.invalidateUser(id, admin.getId());
        } finally {
            TenantContext.set(prev);
        }
        recordPlatformAudit("学校管理", "重置管理员密码", "重置学校 " + t.getSchoolName() + " 管理员密码，旧会话已失效，首登强制改密", id, null, true);
    }

    @Transactional
    public void adjustQuota(Long id, Map<String, Object> req) {
        PlatformTenant t = requireTenant(id);
        if (t.getArchiveStatus() != null && t.getArchiveStatus() == 1) {
            throw BizException.of("该学校已归档，无法调整配额");
        }
        String before = quotaText(t);
        if (req.get("seatLimit") != null) t.setSeatLimit(nonNegativeInt(req.get("seatLimit"), "席位上限"));
        if (req.get("miniappLimit") != null) t.setMiniappLimit(nonNegativeInt(req.get("miniappLimit"), "小程序数上限"));
        if (req.get("storageLimitGb") != null) t.setStorageLimitGb(nonNegativeInt(req.get("storageLimitGb"), "存储配额"));
        if (req.get("smsLimit") != null) t.setSmsLimit(nonNegativeInt(req.get("smsLimit"), "短信配额"));
        if (req.get("apiLimit") != null) t.setApiLimit(nonNegativeLong(req.get("apiLimit"), "接口调用配额"));
        String after = quotaText(t);
        if (before.equals(after)) {
            throw BizException.of("配额未发生变化");
        }
        t.setUpdatedAt(LocalDateTime.now());
        tenantMapper.updateById(t);
        recordPlatformAudit("套餐与配额", "调整配额", "调整学校 " + t.getSchoolName() + " 配额：" + before + " → " + after, id, before, true);
    }

    private String quotaText(PlatformTenant t) {
        return "席位" + t.getSeatLimit() + "/小程序" + t.getMiniappLimit() + "/存储" + t.getStorageLimitGb() + "GB/短信" + t.getSmsLimit() + "条/接口" + t.getApiLimit();
    }

    /** 平台端切换学校：签发只读会话，复用学校后台查询接口 */
    public Map<String, Object> enterReadOnly(Long tenantId, String ip) {
        LoginUser current = AuthContext.require();
        PlatformTenant t = requireTenant(tenantId);
        LoginUser ro = new LoginUser();
        ro.setUserId(current.getUserId());
        ro.setTenantId(tenantId);
        ro.setHomeTenantId(0L);
        ro.setTenantName(t.getSchoolName());
        ro.setUsername(current.getUsername());
        ro.setRealName(current.getRealName());
        ro.setUserType(current.getUserType());
        ro.setPlatform(true);
        ro.setReadOnly(true);
        ro.setMustChangePwd(false);
        ro.setRoleNames(new LinkedHashSet<>(current.getRoleNames()));
        ro.setPermissions(new LinkedHashSet<>(current.getPermissions()));
        String token = SessionService.newToken(0L);
        ro.setToken(token);
        sessionService.save(ro);
        PlatformAudit audit = audit(current, "学校管理", "进入只读查看", "进入学校只读查看：" + t.getSchoolName(), tenantId, true);
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("token", token);
        out.put("readOnly", true);
        out.put("tenantId", tenantId);
        out.put("tenantName", t.getSchoolName());
        out.put("banner", "当前为平台只读查看 · 学校：" + t.getSchoolName() + " · 不可操作");
        return out;
    }

    public void exitReadOnly() {
        LoginUser current = AuthContext.require();
        String token = current.getToken();
        if (token != null) {
            sessionService.removeByToken(token);
        }
        audit(current, "学校管理", "退出只读查看", "退出学校只读查看：" + current.getTenantName(), current.getTenantId(), true);
    }

    private PlatformAudit audit(LoginUser user, String module, String action, String detail, Long targetTenant, boolean ok) {
        PlatformAudit a = new PlatformAudit();
        a.setOperatorId(user == null ? 0L : user.getUserId());
        a.setOperatorName(user == null ? "系统" : user.getUsername());
        a.setTenantId(targetTenant == null ? 0L : targetTenant);
        a.setModule(module);
        a.setAction(action);
        a.setDetail(detail);
        a.setResult(ok ? "成功" : "失败");
        platformAuditService.save(a);
        return a;
    }

    private void recordPlatformAudit(String module, String action, String detail, Long targetTenant, String ignored, boolean ok) {
        LoginUser user = AuthContext.get();
        PlatformAudit a = new PlatformAudit();
        a.setOperatorId(user == null ? 0L : user.getUserId());
        a.setOperatorName(user == null ? "系统" : user.getUsername());
        a.setTenantId(targetTenant == null ? 0L : targetTenant);
        a.setModule(module);
        a.setAction(action);
        a.setDetail(detail);
        a.setResult(ok ? "成功" : "失败");
        platformAuditService.save(a);
    }

    public Map<String, Object> dashboard() {
        List<PlatformTenant> all = tenantMapper.selectList(new LambdaQueryWrapper<PlatformTenant>().eq(PlatformTenant::getArchiveStatus, 0));
        LocalDate today = LocalDate.now();
        long trial = all.stream().filter(t -> "试用".equals(t.getStatus())).count();
        long normal = all.stream().filter(t -> "正常".equals(t.getStatus())).count();
        long arrears = all.stream().filter(t -> "欠费".equals(t.getStatus())).count();
        long disabled = all.stream().filter(t -> "停用".equals(t.getStatus())).count();
        long expired = all.stream().filter(t -> "到期".equals(t.getStatus())).count();
        List<Map<String, Object>> expiring = new ArrayList<>();
        for (PlatformTenant t : all) {
            LocalDate d = t.getExpireDate() != null ? t.getExpireDate() : t.getTrialEndDate();
            if (d != null && !d.isBefore(today) && !d.isAfter(today.plusDays(30))) {
                Map<String, Object> row = new LinkedHashMap<>();
                row.put("id", t.getId());
                row.put("schoolName", t.getSchoolName());
                row.put("status", t.getStatus());
                row.put("expireDate", d);
                expiring.add(row);
            }
        }
        List<PlatformBill> bills = billMapper.selectList(new LambdaQueryWrapper<PlatformBill>());
        BigDecimal paidTotal = bills.stream().filter(b -> "已支付".equals(b.getStatus()) && b.getPaidAt() != null
                        && b.getPaidAt().isAfter(LocalDateTime.now().minusDays(30)))
                .map(PlatformBill::getAmount).filter(Objects::nonNull).reduce(BigDecimal.ZERO, BigDecimal::add);
        long unpaid = bills.stream().filter(b -> "待支付".equals(b.getStatus()) || "已逾期".equals(b.getStatus())).count();
        long overdue = bills.stream().filter(b -> "已逾期".equals(b.getStatus())).count();
        List<Map<String, Object>> trend = new ArrayList<>();
        for (int i = 5; i >= 0; i--) {
            YearMonth ym = YearMonth.now().minusMonths(i);
            BigDecimal sum = bills.stream().filter(b -> "已支付".equals(b.getStatus()) && b.getPaidAt() != null
                            && YearMonth.from(b.getPaidAt()).equals(ym))
                    .map(PlatformBill::getAmount).filter(Objects::nonNull).reduce(BigDecimal.ZERO, BigDecimal::add);
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("month", ym.getYear() + "年" + ym.getMonthValue() + "月");
            row.put("amount", sum);
            trend.add(row);
        }
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("totalTenants", all.size());
        m.put("activeTenants", trial + normal + arrears);
        m.put("trialTenants", trial);
        m.put("normalTenants", normal);
        m.put("arrearsTenants", arrears);
        m.put("disabledTenants", disabled);
        m.put("expiredTenants", expired);
        m.put("trialConversionRate", trial + normal + arrears == 0 ? 0 : Math.round(normal * 1000.0 / (trial + normal + arrears)) / 10.0);
        m.put("recentRevenue", paidTotal);
        m.put("unpaidBills", unpaid);
        m.put("overdueBills", overdue);
        m.put("expiringTenants", expiring);
        m.put("revenueTrend", trend);
        return m;
    }

    public int generateBills(String period) {
        YearMonth ym;
        try {
            ym = YearMonth.parse(period);
        } catch (Exception e) {
            throw BizException.of("账期格式应为 年-月，例如 2026-12");
        }
        List<PlatformTenant> tenants = tenantMapper.selectList(new LambdaQueryWrapper<PlatformTenant>().eq(PlatformTenant::getArchiveStatus, 0));
        int generated = 0;
        for (PlatformTenant t : tenants) {
            Long exists = billMapper.selectCount(new LambdaQueryWrapper<PlatformBill>()
                    .eq(PlatformBill::getTenantId, t.getId()).eq(PlatformBill::getBillPeriod, period).eq(PlatformBill::getBillingItem, "平台年费"));
            if (exists != null && exists > 0) {
                continue;
            }
            PlatformPlan plan = t.getPlanId() == null ? null : planMapper.selectById(t.getPlanId());
            BigDecimal amount = plan == null || plan.getPrice() == null ? BigDecimal.ZERO : plan.getPrice();
            if (plan != null && !"月".equals(plan.getBillingCycle())) {
                amount = amount.divide(BigDecimal.valueOf(12), 2, RoundingMode.HALF_UP);
            }
            PlatformBill bill = new PlatformBill();
            bill.setTenantId(t.getId());
            bill.setBillNo("BL" + ym.format(java.time.format.DateTimeFormatter.ofPattern("yyyyMM")) + String.format("%05d", t.getId()));
            bill.setBillPeriod(period);
            bill.setBillingItem("平台年费");
            bill.setQuantity(1);
            bill.setAmount(amount);
            bill.setStatus("待支付");
            bill.setDueDate(ym.plusMonths(1).atDay(10));
            bill.setCreatedAt(LocalDateTime.now());
            bill.setUpdatedAt(LocalDateTime.now());
            billMapper.insert(bill);
            generated++;
        }
        recordPlatformAudit("账单与计费", "生成账单", "账期 " + period + " 生成账单 " + generated + " 张", 0L, null, true);
        return generated;
    }

    public void markBillPaid(Long billId, String method) {
        PlatformBill bill = billMapper.selectById(billId);
        if (bill == null) throw BizException.notFound("账单不存在");
        if (!"待支付".equals(bill.getStatus()) && !"已逾期".equals(bill.getStatus())) {
            throw BizException.of("该账单当前状态不可标记为已支付");
        }
        bill.setStatus("已支付");
        bill.setPaidAt(LocalDateTime.now());
        bill.setUpdatedAt(LocalDateTime.now());
        billMapper.updateById(bill);
        PlatformTenant t = tenantMapper.selectById(bill.getTenantId());
        if (t != null && "欠费".equals(t.getStatus())) {
            boolean hasOverdue = billMapper.selectCount(new LambdaQueryWrapper<PlatformBill>()
                    .eq(PlatformBill::getTenantId, t.getId()).in(PlatformBill::getStatus, List.of("待支付", "已逾期"))) > 0;
            if (!hasOverdue) {
                t.setStatus("正常");
                t.setUpdatedAt(LocalDateTime.now());
                tenantMapper.updateById(t);
            }
        }
        recordPlatformAudit("账单与计费", "标记已支付", "账单 " + bill.getBillNo() + " 标记为已支付", bill.getTenantId(), null, true);
    }

    /** 定时任务：逾期账单标记并联动学校欠费限写 */
    public void processOverdueBills() {
        LocalDate today = LocalDate.now();
        List<PlatformBill> bills = billMapper.selectList(new LambdaQueryWrapper<PlatformBill>()
                .in(PlatformBill::getStatus, List.of("待支付", "已逾期")));
        for (PlatformBill b : bills) {
            if (b.getDueDate() != null && b.getDueDate().isBefore(today) && "待支付".equals(b.getStatus())) {
                b.setStatus("已逾期");
                b.setUpdatedAt(LocalDateTime.now());
                billMapper.updateById(b);
                PlatformTenant t = tenantMapper.selectById(b.getTenantId());
                if (t != null && ("正常".equals(t.getStatus()) || "试用".equals(t.getStatus()))) {
                    t.setStatus("欠费");
                    t.setUpdatedAt(LocalDateTime.now());
                    tenantMapper.updateById(t);
                }
            }
        }
    }

    private int intParam(String key, int def) {
        PlatformParam p = platformParamMapper.selectOne(new LambdaQueryWrapper<PlatformParam>().eq(PlatformParam::getParamKey, key).last("LIMIT 1"));
        if (p == null || p.getParamValue() == null) return def;
        try {
            return Integer.parseInt(p.getParamValue().trim());
        } catch (Exception e) {
            return def;
        }
    }

    private int nonNegativeInt(Object v, String field) {
        int n = intOr(v, -1);
        if (n < 0) throw BizException.of(field + "不能小于 0");
        return n;
    }

    private long nonNegativeLong(Object v, String field) {
        long n = longOr(v, -1L);
        if (n < 0) throw BizException.of(field + "不能小于 0");
        return n;
    }

    private String str(Object o) {
        return o == null ? null : String.valueOf(o).trim();
    }

    private String strOr(Object o, String def) {
        String s = str(o);
        return s == null || s.isBlank() ? def : s;
    }

    private Long longVal(Object o) {
        if (o == null || String.valueOf(o).isBlank()) return null;
        try {
            return Long.parseLong(String.valueOf(o).trim());
        } catch (Exception e) {
            return null;
        }
    }

    private int intOr(Object o, int def) {
        if (o == null || String.valueOf(o).isBlank()) return def;
        try {
            return Integer.parseInt(String.valueOf(o).trim());
        } catch (Exception e) {
            return def;
        }
    }

    private long longOr(Object o, long def) {
        if (o == null || String.valueOf(o).isBlank()) return def;
        try {
            return Long.parseLong(String.valueOf(o).trim());
        } catch (Exception e) {
            return def;
        }
    }
}
