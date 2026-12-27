package com.quantaida.campus.module.activity.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.quantaida.campus.common.*;
import com.quantaida.campus.framework.redis.RedisLock;
import com.quantaida.campus.module.activity.entity.Activity;
import com.quantaida.campus.module.activity.entity.ActivitySignup;
import com.quantaida.campus.module.activity.mapper.ActivityMapper;
import com.quantaida.campus.module.activity.mapper.ActivitySignupMapper;
import com.quantaida.campus.module.settlement.entity.PaymentOrder;
import com.quantaida.campus.module.settlement.mapper.PaymentOrderMapper;
import com.quantaida.campus.module.settlement.service.SettlementService;
import com.quantaida.campus.module.system.entity.SysUser;
import com.quantaida.campus.module.system.mapper.SysUserMapper;
import com.quantaida.campus.module.system.service.NotificationService;
import com.quantaida.campus.module.system.service.ParamService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.*;

@Service
@RequiredArgsConstructor
public class ActivityService {
    private final ActivityMapper activityMapper;
    private final ActivitySignupMapper signupMapper;
    private final PaymentOrderMapper paymentMapper;
    private final SettlementService settlementService;
    private final SysUserMapper userMapper;
    private final NotificationService notificationService;
    private final ParamService paramService;
    private final RedisLock redisLock;

    private boolean isSchoolAdmin(LoginUser u) {
        return List.of("学校管理员", "平台运营").contains(u.getUserType());
    }

    private boolean isOrganizer(LoginUser u, Activity a) {
        return isSchoolAdmin(u) || Objects.equals(a.getOrganizerId(), u.getUserId()) || u.getRoleNames().contains("活动主办方");
    }

    private void notifyPlatform(String node, String title, String content, String bizNo) {
        List<SysUser> admins = userMapper.selectList(new LambdaQueryWrapper<SysUser>().in(SysUser::getUserType, List.of("学校管理员", "平台运营")).eq(SysUser::getStatus, 1));
        notificationService.notify(node, title, admins.stream().map(SysUser::getId).toList(), Map.of("内容", content), bizNo);
    }

    // ==================== 活动维护 ====================
    @Transactional
    public Activity saveActivity(Map<String, Object> req) {
        LoginUser u = AuthContext.require();
        if (!u.getRoleNames().contains("活动主办方") && !isSchoolAdmin(u)) throw BizException.forbidden("仅活动主办方可以创建活动");
        Long id = lng(req.get("id"));
        Activity a;
        if (id != null) {
            a = activityMapper.selectById(id);
            if (a == null) throw BizException.notFound("活动不存在");
            if (!isOrganizer(u, a)) throw BizException.forbidden("仅活动主办方可以编辑该活动");
            if (!List.of("草稿", "已驳回").contains(a.getStatus())) throw BizException.of("活动当前状态为「" + a.getStatus() + "」，不能编辑");
        } else {
            a = new Activity();
            a.setTenantId(TenantContext.get());
            a.setOrganizerId(u.getUserId());
            a.setOrganizerName(u.getRealName());
            a.setStatus("草稿");
            a.setSignupCount(0);
            a.setWaitlistCount(0);
            a.setCreatedAt(LocalDateTime.now());
            a.setDeleted(0);
        }
        String name = str(req.get("activityName"));
        if (name == null || name.isBlank()) throw BizException.of("请填写活动名称");
        if (name.length() > 100) throw BizException.of("活动名称不能超过 100 字");
        String location = str(req.get("location"));
        if (location == null || location.isBlank()) throw BizException.of("请填写活动地点");
        LocalDateTime start = dt(req.get("startTime")), end = dt(req.get("endTime")), deadline = dt(req.get("signupDeadline"));
        if (start == null || end == null) throw BizException.of("请选择活动开始与结束时间");
        if (!end.isAfter(start)) throw BizException.of("活动结束时间必须晚于开始时间");
        if (deadline == null) throw BizException.of("请选择报名截止时间");
        if (!deadline.isBefore(start)) throw BizException.of("报名截止时间必须早于活动开始时间");
        Long quota = lng(req.get("quota"));
        if (quota == null || quota <= 0) throw BizException.of("活动名额必须大于 0");
        Integer expected = req.get("expectedPeople") == null ? quota.intValue() : lng(req.get("expectedPeople")).intValue();
        int threshold = paramService.getInt("business.activity.largeThreshold", 300);
        if (expected > threshold) {
            String plan = str(req.get("safetyPlanUrl"));
            if (plan == null || plan.isBlank()) throw BizException.of("预计参与人数超过 " + threshold + " 人，必须上传安全预案");
        }
        a.setActivityName(name);
        a.setCoverImage(str(req.get("coverImage")));
        a.setLocation(location);
        a.setStartTime(start);
        a.setEndTime(end);
        a.setSignupDeadline(deadline);
        a.setQuota(quota.intValue());
        a.setExpectedPeople(expected);
        a.setNeedReview(Integer.valueOf(1).equals(intVal(req.get("needReview"))) ? 1 : 0);
        BigDecimal fee = req.get("fee") == null || String.valueOf(req.get("fee")).isBlank() ? BigDecimal.ZERO : decimal(req.get("fee"));
        if (fee.compareTo(BigDecimal.ZERO) < 0) throw BizException.of("活动费用不能小于 0");
        a.setFee(fee);
        a.setAllowCompanion(Integer.valueOf(1).equals(intVal(req.get("allowCompanion"))) ? 1 : 0);
        a.setMaxCompanion(req.get("maxCompanion") == null ? 0 : intVal(req.get("maxCompanion")));
        a.setCheckinMode(strOr(req.get("checkinMode"), "名单点名"));
        a.setDescription(str(req.get("description")));
        a.setSafetyPlanUrl(str(req.get("safetyPlanUrl")));
        a.setUpdatedAt(LocalDateTime.now());
        if (id == null) activityMapper.insert(a); else activityMapper.updateById(a);
        return a;
    }

    public Activity require(Long id) {
        Activity a = activityMapper.selectById(id);
        if (a == null) throw BizException.notFound("活动不存在");
        return a;
    }

    @Transactional
    public void submitReview(Long id) {
        LoginUser u = AuthContext.require();
        Activity a = require(id);
        if (!isOrganizer(u, a)) throw BizException.forbidden("仅活动主办方可以提交审核");
        if (!List.of("草稿", "已驳回").contains(a.getStatus())) throw BizException.of("活动当前状态为「" + a.getStatus() + "」，不能提交审核");
        if (a.getSignupDeadline() == null || !a.getSignupDeadline().isBefore(a.getStartTime())) throw BizException.of("报名截止时间必须早于活动开始时间");
        if (a.getExpectedPeople() != null && a.getExpectedPeople() > paramService.getInt("business.activity.largeThreshold", 300)
                && (a.getSafetyPlanUrl() == null || a.getSafetyPlanUrl().isBlank())) throw BizException.of("预计参与人数超过大活动阈值，必须上传安全预案");
        a.setStatus("待审核");
        a.setRejectReason(null);
        a.setUpdatedAt(LocalDateTime.now());
        activityMapper.updateById(a);
        notifyPlatform("activity-submitted", "活动待审核", "活动「" + a.getActivityName() + "」已提交审核", "ACT" + a.getId() + System.currentTimeMillis());
    }

    @Transactional
    public void reviewActivity(Long id, Map<String, Object> req) {
        LoginUser u = AuthContext.require();
        if (!isSchoolAdmin(u)) throw BizException.forbidden("仅平台运营可以审核活动");
        Activity a = require(id);
        if (!"待审核".equals(a.getStatus())) throw BizException.of("活动当前状态为「" + a.getStatus() + "」，不能审核");
        boolean pass = Boolean.TRUE.equals(req.get("pass")) || "通过".equals(String.valueOf(req.get("pass")));
        if (pass) {
            a.setStatus("报名中");
            a.setRejectReason(null);
            notificationService.notify("activity-approved", "活动审核通过", List.of(a.getOrganizerId()), Map.of("活动", a.getActivityName()), "ACT" + a.getId() + "OK");
        } else {
            String reason = req.get("reason") == null ? null : String.valueOf(req.get("reason"));
            if (reason == null || reason.isBlank()) throw BizException.of("驳回必须填写原因");
            a.setStatus("已驳回");
            a.setRejectReason(reason);
            notificationService.notify("activity-rejected", "活动审核驳回", List.of(a.getOrganizerId()), Map.of("活动", a.getActivityName(), "原因", reason), "ACT" + a.getId() + "RJ" + System.currentTimeMillis());
        }
        a.setUpdatedAt(LocalDateTime.now());
        activityMapper.updateById(a);
    }

    @Transactional
    public void applyCancel(Long id, Map<String, Object> req) {
        LoginUser u = AuthContext.require();
        Activity a = require(id);
        if (!isOrganizer(u, a)) throw BizException.forbidden("仅活动主办方可以申请取消活动");
        if (!List.of("报名中", "报名截止").contains(a.getStatus())) throw BizException.of("活动当前状态为「" + a.getStatus() + "」，不能申请取消");
        String reason = req == null || req.get("reason") == null ? null : String.valueOf(req.get("reason"));
        if (reason == null || reason.isBlank()) throw BizException.of("请填写取消原因");
        a.setCancelApplyReason(reason);
        a.setCancelApplicantId(u.getUserId());
        a.setUpdatedAt(LocalDateTime.now());
        activityMapper.updateById(a);
        notifyPlatform("activity-cancel-apply", "活动取消申请", "活动「" + a.getActivityName() + "」申请取消，原因：" + reason, "ACTC" + a.getId() + System.currentTimeMillis());
    }

    @Transactional
    public void reviewCancel(Long id, Map<String, Object> req) {
        LoginUser u = AuthContext.require();
        if (!isSchoolAdmin(u)) throw BizException.forbidden("仅平台运营可以审核取消活动");
        Activity a = require(id);
        if (!List.of("报名中", "报名截止").contains(a.getStatus())) throw BizException.of("活动当前状态为「" + a.getStatus() + "」，不能取消");
        boolean pass = Boolean.TRUE.equals(req.get("pass")) || "通过".equals(String.valueOf(req.get("pass")));
        if (!pass) {
            String reason = req == null || req.get("reason") == null ? "不同意取消" : String.valueOf(req.get("reason"));
            a.setCancelApplyReason(null);
            a.setCancelApplicantId(null);
            a.setUpdatedAt(LocalDateTime.now());
            activityMapper.updateById(a);
            notificationService.notify("activity-cancel-denied", "取消活动申请未通过", List.of(a.getOrganizerId()), Map.of("活动", a.getActivityName(), "原因", reason), "ACTCD" + a.getId() + System.currentTimeMillis());
            return;
        }
        String reason = a.getCancelApplyReason() == null ? "学校安排取消" : a.getCancelApplyReason();
        doCancel(a, reason, u);
    }

    @Transactional
    public void cancelDirect(Long id, Map<String, Object> req) {
        LoginUser u = AuthContext.require();
        if (!isSchoolAdmin(u)) throw BizException.forbidden("仅平台运营可以取消活动");
        Activity a = require(id);
        if (!List.of("草稿", "待审核", "已驳回", "报名中", "报名截止").contains(a.getStatus())) throw BizException.of("活动当前状态为「" + a.getStatus() + "」，不能取消");
        String reason = req == null || req.get("reason") == null ? "学校安排取消" : String.valueOf(req.get("reason"));
        if (reason.isBlank()) reason = "学校安排取消";
        doCancel(a, reason, u);
    }

    private void doCancel(Activity a, String reason, LoginUser operator) {
        a.setStatus("已取消");
        a.setCancelReason(reason);
        a.setUpdatedAt(LocalDateTime.now());
        activityMapper.updateById(a);
        List<ActivitySignup> signups = signupMapper.selectList(new LambdaQueryWrapper<ActivitySignup>().eq(ActivitySignup::getActivityId, a.getId())
                .in(ActivitySignup::getStatus, List.of("待审核", "候补中", "报名成功")));
        for (ActivitySignup s : signups) {
            s.setStatus("已取消");
            s.setReviewReason("活动取消：" + reason);
            s.setUpdatedAt(LocalDateTime.now());
            signupMapper.updateById(s);
            List<PaymentOrder> paid = paymentMapper.selectList(new LambdaQueryWrapper<PaymentOrder>().eq(PaymentOrder::getBizType, "活动报名")
                    .eq(PaymentOrder::getBizId, s.getId()).eq(PaymentOrder::getStatus, "已支付"));
            for (PaymentOrder p : paid) settlementService.refund(p, "活动取消", null, operator);
            List<PaymentOrder> unpaid = paymentMapper.selectList(new LambdaQueryWrapper<PaymentOrder>().eq(PaymentOrder::getBizType, "活动报名")
                    .eq(PaymentOrder::getBizId, s.getId()).eq(PaymentOrder::getStatus, "待支付"));
            for (PaymentOrder p : unpaid) {
                p.setStatus("已关闭");
                p.setCloseReason("活动取消");
                p.setUpdatedAt(LocalDateTime.now());
                paymentMapper.updateById(p);
            }
            notificationService.notify("activity-cancelled", "活动已取消", List.of(s.getUserId()),
                    Map.of("活动", a.getActivityName(), "原因", reason), s.getSignupNo() + "CANCEL");
        }
        notificationService.notify("activity-cancelled-organizer", "活动已取消", List.of(a.getOrganizerId()),
                Map.of("活动", a.getActivityName(), "原因", reason), "ACTO" + a.getId() + "CANCEL");
    }

    // ==================== 报名 ====================
    @Transactional
    public Map<String, Object> signup(Long activityId, Map<String, Object> req) {
        LoginUser u = AuthContext.require();
        if (List.of("学校管理员", "平台运营").contains(u.getUserType())) throw BizException.of("管理员账号不参与活动报名");
        SysUser user = userMapper.selectById(u.getUserId());
        if (user == null) throw BizException.of("用户不存在");
        String lockKey = "campus:" + TenantContext.get() + ":activity:signup:" + activityId + ":" + u.getUserId();
        String token = redisLock.tryLock(lockKey, 10);
        if (token == null) throw BizException.of("报名处理中，请勿重复提交");
        try {
            Activity a = require(activityId);
            if (!"报名中".equals(a.getStatus())) throw BizException.of("活动当前状态为「" + a.getStatus() + "」，无法报名");
            LocalDateTime now = LocalDateTime.now();
            if (a.getSignupDeadline() != null && now.isAfter(a.getSignupDeadline())) throw BizException.of("报名已截止");
            if (signupMapper.selectCount(new LambdaQueryWrapper<ActivitySignup>().eq(ActivitySignup::getActivityId, activityId)
                    .eq(ActivitySignup::getUserId, u.getUserId()).ne(ActivitySignup::getStatus, "已取消")) > 0) {
                throw BizException.of("您已报名该活动，请勿重复报名");
            }
            int companion = req == null || req.get("companionCount") == null ? 0 : lng(req.get("companionCount")).intValue();
            int maxCompanion = a.getAllowCompanion() != null && a.getAllowCompanion() == 1 ? (a.getMaxCompanion() == null ? 0 : a.getMaxCompanion()) : 0;
            if (companion < 0) throw BizException.of("随行人数不能小于 0");
            if (companion > maxCompanion) throw BizException.of("随行人数不能超过 " + maxCompanion + " 人");
            int quota = a.getQuota() == null ? 0 : a.getQuota();
            long taken = signupMapper.selectCount(new LambdaQueryWrapper<ActivitySignup>().eq(ActivitySignup::getActivityId, activityId)
                    .in(ActivitySignup::getStatus, List.of("报名成功", "已签到", "未签到", "待审核")));
            ActivitySignup s = new ActivitySignup();
            s.setTenantId(TenantContext.get());
            s.setActivityId(activityId);
            s.setActivityName(a.getActivityName());
            s.setSignupNo(BizNo.gen("BM"));
            s.setUserId(u.getUserId());
            s.setUserName(user.getRealName() == null ? u.getRealName() : user.getRealName());
            s.setUserPhone(user.getPhone());
            s.setStudentNo(user.getStudentNo());
            s.setCompanionCount(companion);
            s.setRemark(req == null || req.get("remark") == null ? null : String.valueOf(req.get("remark")));
            s.setFeePaid(BigDecimal.ZERO);
            s.setCreatedAt(now);
            s.setUpdatedAt(now);
            String message;
            if (taken >= quota) {
                long waitCount = signupMapper.selectCount(new LambdaQueryWrapper<ActivitySignup>().eq(ActivitySignup::getActivityId, activityId).eq(ActivitySignup::getStatus, "候补中"));
                s.setStatus("候补中");
                s.setWaitlistNo((int) waitCount + 1);
                s.setPayStatus("未支付");
                message = "名额已满，已进入候补队列，候补序号 " + s.getWaitlistNo();
            } else if (a.getNeedReview() != null && a.getNeedReview() == 1) {
                s.setStatus("待审核");
                s.setPayStatus("未支付");
                message = "报名已提交，请等待主办方审核";
            } else {
                s.setStatus("报名成功");
                s.setPayStatus("未支付");
                message = "报名成功";
            }
            signupMapper.insert(s);
            if ("报名成功".equals(s.getStatus())) {
                afterSignupSuccess(a, s);
            }
            refreshCounts(a);
            notificationService.notify("activity-signup", "活动报名进展", List.of(u.getUserId()),
                    Map.of("活动", a.getActivityName(), "状态", s.getStatus()), s.getSignupNo() + "SUB");
            Map<String, Object> out = new LinkedHashMap<>();
            out.put("id", s.getId());
            out.put("signupNo", s.getSignupNo());
            out.put("status", s.getStatus());
            out.put("waitlistNo", s.getWaitlistNo());
            out.put("fee", s.getFeePaid());
            out.put("message", message);
            return out;
        } finally {
            redisLock.unlock(lockKey, token);
        }
    }

    private void afterSignupSuccess(Activity a, ActivitySignup s) {
        if (a.getFee() != null && a.getFee().compareTo(BigDecimal.ZERO) > 0) {
            s.setPayStatus("待支付");
            settlementService.createOrder("活动报名", s.getId(), s.getSignupNo(), "活动费", s.getUserId(), s.getUserName(), a.getFee());
        } else {
            s.setPayStatus("无需支付");
        }
    }

    private void refreshCounts(Activity a) {
        long ok = signupMapper.selectCount(new LambdaQueryWrapper<ActivitySignup>().eq(ActivitySignup::getActivityId, a.getId())
                .in(ActivitySignup::getStatus, List.of("报名成功", "已签到", "未签到")));
        long waiting = signupMapper.selectCount(new LambdaQueryWrapper<ActivitySignup>().eq(ActivitySignup::getActivityId, a.getId()).eq(ActivitySignup::getStatus, "候补中"));
        a.setSignupCount((int) ok);
        a.setWaitlistCount((int) waiting);
        activityMapper.updateById(a);
    }

    @Transactional
    public void reviewSignup(Long id, Map<String, Object> req) {
        LoginUser u = AuthContext.require();
        ActivitySignup s = signupMapper.selectById(id);
        if (s == null) throw BizException.notFound("报名单不存在");
        Activity a = require(s.getActivityId());
        if (!isOrganizer(u, a)) throw BizException.forbidden("仅活动主办方可以审核报名");
        if (!"待审核".equals(s.getStatus())) throw BizException.of("报名单当前状态为「" + s.getStatus() + "」，不能审核");
        boolean pass = Boolean.TRUE.equals(req.get("pass")) || "通过".equals(String.valueOf(req.get("pass")));
        if (pass) {
            int quota = a.getQuota() == null ? 0 : a.getQuota();
            long ok = signupMapper.selectCount(new LambdaQueryWrapper<ActivitySignup>().eq(ActivitySignup::getActivityId, a.getId()).in(ActivitySignup::getStatus, List.of("报名成功", "已签到", "未签到")));
            if (ok >= quota) throw BizException.of("名额已满，可将报名转为候补或未通过");
            s.setStatus("报名成功");
            afterSignupSuccess(a, s);
            notificationService.notify("activity-signup-approved", "报名审核通过", List.of(s.getUserId()), Map.of("活动", a.getActivityName()), s.getSignupNo() + "OK");
        } else {
            String reason = req.get("reason") == null ? "未通过审核" : String.valueOf(req.get("reason"));
            s.setStatus("未通过");
            s.setReviewReason(reason);
            notificationService.notify("activity-signup-rejected", "报名未通过", List.of(s.getUserId()), Map.of("活动", a.getActivityName(), "原因", reason), s.getSignupNo() + "RJ" + System.currentTimeMillis());
        }
        s.setUpdatedAt(LocalDateTime.now());
        signupMapper.updateById(s);
        refreshCounts(a);
    }

    @Transactional
    public Map<String, Object> batchReview(Map<String, Object> req) {
        Object idsObj = req.get("ids");
        if (!(idsObj instanceof Collection<?> ids) || ids.isEmpty()) throw BizException.of("请选择要审核的报名单");
        boolean pass = Boolean.TRUE.equals(req.get("pass")) || "通过".equals(String.valueOf(req.get("pass")));
        int ok = 0, fail = 0;
        List<String> failures = new ArrayList<>();
        for (Object idObj : ids) {
            try {
                reviewSignup(Long.valueOf(String.valueOf(idObj)), req);
                ok++;
            } catch (BizException e) {
                fail++;
                failures.add(idObj + "：" + e.getMessage());
            }
        }
        return Map.of("success", ok, "failed", fail, "failures", failures);
    }

    @Transactional
    public void cancelSignup(Long id, Map<String, Object> req, boolean byOrganizer) {
        LoginUser u = AuthContext.require();
        ActivitySignup s = signupMapper.selectById(id);
        if (s == null) throw BizException.notFound("报名单不存在");
        Activity a = require(s.getActivityId());
        if (byOrganizer) {
            if (!isOrganizer(u, a)) throw BizException.forbidden("仅活动主办方可以取消报名");
        } else {
            if (!Objects.equals(s.getUserId(), u.getUserId())) throw BizException.forbidden("仅报名人本人可以取消报名");
            if (!List.of("待审核", "报名成功", "候补中").contains(s.getStatus())) throw BizException.of("报名单当前状态为「" + s.getStatus() + "」，不能取消");
            if ("报名成功".equals(s.getStatus()) && a.getSignupDeadline() != null && LocalDateTime.now().isAfter(a.getSignupDeadline())) {
                throw BizException.of("报名截止后取消需主办方同意，请联系活动主办方");
            }
        }
        if (!List.of("待审核", "候补中", "报名成功").contains(s.getStatus())) throw BizException.of("报名单当前状态为「" + s.getStatus() + "」，不能取消");
        String reason = req == null || req.get("reason") == null ? "用户取消" : String.valueOf(req.get("reason"));
        s.setStatus("已取消");
        s.setReviewReason(reason);
        s.setUpdatedAt(LocalDateTime.now());
        signupMapper.updateById(s);
        // 已支付报名费全额退费
        List<PaymentOrder> paid = paymentMapper.selectList(new LambdaQueryWrapper<PaymentOrder>().eq(PaymentOrder::getBizType, "活动报名").eq(PaymentOrder::getBizId, s.getId()).eq(PaymentOrder::getStatus, "已支付"));
        for (PaymentOrder p : paid) settlementService.refund(p, "用户取消", null, u);
        List<PaymentOrder> unpaid = paymentMapper.selectList(new LambdaQueryWrapper<PaymentOrder>().eq(PaymentOrder::getBizType, "活动报名").eq(PaymentOrder::getBizId, s.getId()).eq(PaymentOrder::getStatus, "待支付"));
        for (PaymentOrder p : unpaid) {
            p.setStatus("已关闭");
            p.setCloseReason("报名已取消");
            p.setUpdatedAt(LocalDateTime.now());
            paymentMapper.updateById(p);
        }
        settlementService.promoteWaitlist(a.getId());
    }

    @Transactional
    public void checkin(Long id, Map<String, Object> req) {
        LoginUser u = AuthContext.require();
        ActivitySignup s = signupMapper.selectById(id);
        if (s == null) throw BizException.notFound("报名单不存在");
        Activity a = require(s.getActivityId());
        if (!isOrganizer(u, a)) throw BizException.forbidden("仅活动主办方可以签到");
        if (!"报名成功".equals(s.getStatus())) throw BizException.of("报名单当前状态为「" + s.getStatus() + "」，不能签到");
        if ("待支付".equals(s.getPayStatus())) throw BizException.of("报名费未支付，无法签到");
        if ("已取消".equals(a.getStatus())) throw BizException.of("活动已取消，无法签到");
        LocalDateTime now = LocalDateTime.now();
        if (now.isBefore(a.getStartTime().minusMinutes(30))) throw BizException.of("未到签到时间（活动开始前 30 分钟开放签到）");
        if (now.isAfter(a.getEndTime())) throw BizException.of("活动已结束，无法签到");
        s.setStatus("已签到");
        s.setCheckinTime(now);
        s.setUpdatedAt(now);
        signupMapper.updateById(s);
    }

    @Transactional
    public Map<String, Object> checkinByCode(Map<String, Object> req) {
        Long activityId = lng(req.get("activityId"));
        String code = req.get("code") == null ? null : String.valueOf(req.get("code")).trim();
        if (activityId == null || code == null || code.isBlank()) throw BizException.of("请扫描或输入签到码");
        ActivitySignup s = signupMapper.selectOne(new LambdaQueryWrapper<ActivitySignup>().eq(ActivitySignup::getActivityId, activityId)
                .and(q -> q.eq(ActivitySignup::getSignupNo, code).or().eq(ActivitySignup::getStudentNo, code)).last("LIMIT 1"));
        if (s == null) throw BizException.of("未找到对应的报名单");
        checkin(s.getId(), req);
        return Map.of("id", s.getId(), "userName", s.getUserName(), "message", "签到成功");
    }

    public PageResult<Map<String, Object>> listActivities(String keyword, String status, Boolean mine, Boolean publicOnly, int page, int size) {
        LoginUser u = AuthContext.require();
        LambdaQueryWrapper<Activity> w = new LambdaQueryWrapper<>();
        if (Boolean.TRUE.equals(mine)) w.eq(Activity::getOrganizerId, u.getUserId());
        if (Boolean.TRUE.equals(publicOnly)) w.in(Activity::getStatus, List.of("报名中", "报名截止", "进行中", "已结束"));
        else if (!isSchoolAdmin(u) && !u.getRoleNames().contains("活动主办方") && !"学校领导".equals(u.getUserType())) w.in(Activity::getStatus, List.of("报名中", "报名截止", "进行中", "已结束"));
        w.like(keyword != null && !keyword.isBlank(), Activity::getActivityName, keyword)
                .eq(status != null && !status.isBlank(), Activity::getStatus, status)
                .orderByDesc(Activity::getId);
        Page<Activity> p = activityMapper.selectPage(new Page<>(Math.max(page, 1), Math.min(Math.max(size, 1), 100)), w);
        List<Map<String, Object>> rows = new ArrayList<>();
        for (Activity a : p.getRecords()) rows.add(toRow(a));
        return PageResult.of(rows, p.getTotal(), p.getCurrent(), p.getSize());
    }

    public Map<String, Object> activityDetail(Long id) {
        Activity a = require(id);
        Map<String, Object> m = toRow(a);
        m.put("description", a.getDescription());
        m.put("safetyPlanUrl", a.getSafetyPlanUrl());
        m.put("rejectReason", a.getRejectReason());
        m.put("cancelReason", a.getCancelReason());
        m.put("cancelApplyReason", a.getCancelApplyReason());
        return m;
    }

    private Map<String, Object> toRow(Activity a) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", a.getId());
        m.put("activityName", a.getActivityName());
        m.put("organizerId", a.getOrganizerId());
        m.put("organizerName", a.getOrganizerName());
        m.put("coverImage", a.getCoverImage());
        m.put("location", a.getLocation());
        m.put("startTime", a.getStartTime());
        m.put("endTime", a.getEndTime());
        m.put("signupDeadline", a.getSignupDeadline());
        m.put("quota", a.getQuota());
        m.put("needReview", a.getNeedReview());
        m.put("fee", a.getFee());
        m.put("allowCompanion", a.getAllowCompanion());
        m.put("maxCompanion", a.getMaxCompanion());
        m.put("signupCount", a.getSignupCount());
        m.put("waitlistCount", a.getWaitlistCount());
        m.put("checkinMode", a.getCheckinMode());
        m.put("expectedPeople", a.getExpectedPeople());
        m.put("status", a.getStatus());
        m.put("createdAt", a.getCreatedAt());
        return m;
    }

    public PageResult<Map<String, Object>> signups(Long activityId, String status, String keyword, Boolean mine, int page, int size) {
        LoginUser u = AuthContext.require();
        LambdaQueryWrapper<ActivitySignup> w = new LambdaQueryWrapper<ActivitySignup>().eq(activityId != null, ActivitySignup::getActivityId, activityId);
        if (Boolean.TRUE.equals(mine)) {
            w.eq(ActivitySignup::getUserId, u.getUserId());
        } else if (!isSchoolAdmin(u) && !u.getRoleNames().contains("活动主办方") && !"学校领导".equals(u.getUserType())) {
            w.eq(ActivitySignup::getUserId, u.getUserId());
        } else if (activityId != null) {
            Activity a = require(activityId);
            if (!isOrganizer(u, a)) throw BizException.forbidden("仅活动主办方可以查看报名名单");
        }
        w.eq(status != null && !status.isBlank(), ActivitySignup::getStatus, status)
                .and(keyword != null && !keyword.isBlank(), q -> q.like(ActivitySignup::getUserName, keyword).or().like(ActivitySignup::getSignupNo, keyword))
                .orderByDesc(ActivitySignup::getId);
        Page<ActivitySignup> p = signupMapper.selectPage(new Page<>(Math.max(page, 1), Math.min(Math.max(size, 1), 100)), w);
        List<Map<String, Object>> rows = new ArrayList<>();
        for (ActivitySignup s : p.getRecords()) rows.add(toSignupRow(s));
        return PageResult.of(rows, p.getTotal(), p.getCurrent(), p.getSize());
    }

    private Map<String, Object> toSignupRow(ActivitySignup s) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", s.getId());
        m.put("activityId", s.getActivityId());
        m.put("activityName", s.getActivityName());
        m.put("signupNo", s.getSignupNo());
        m.put("userId", s.getUserId());
        m.put("userName", MaskUtils.maskName(s.getUserName()));
        m.put("userPhone", MaskUtils.maskPhone(s.getUserPhone()));
        String sno = s.getStudentNo();
        m.put("studentNoTail", sno == null ? "" : (sno.length() <= 4 ? sno : sno.substring(sno.length() - 4)));
        m.put("companionCount", s.getCompanionCount());
        m.put("remark", s.getRemark());
        m.put("status", s.getStatus());
        m.put("waitlistNo", s.getWaitlistNo());
        m.put("feePaid", s.getFeePaid());
        m.put("payStatus", s.getPayStatus());
        m.put("checkinTime", s.getCheckinTime());
        m.put("reviewReason", s.getReviewReason());
        m.put("createdAt", s.getCreatedAt());
        return m;
    }

    public List<ActivitySignup> exportSignups(Long activityId, String status) {
        Perm.require("activity:export");
        LoginUser u = AuthContext.require();
        Activity a = require(activityId);
        if (!isOrganizer(u, a)) throw BizException.forbidden("仅活动主办方可以导出名单");
        return signupMapper.selectList(new LambdaQueryWrapper<ActivitySignup>().eq(ActivitySignup::getActivityId, activityId)
                .eq(status != null && !status.isBlank(), ActivitySignup::getStatus, status).orderByAsc(ActivitySignup::getId).last("LIMIT 5001"));
    }

    public List<Map<String, Object>> printSignups(Long activityId) {
        LoginUser u = AuthContext.require();
        Activity a = require(activityId);
        if (!isOrganizer(u, a)) throw BizException.forbidden("仅活动主办方可以打印签到表");
        List<ActivitySignup> list = signupMapper.selectList(new LambdaQueryWrapper<ActivitySignup>().eq(ActivitySignup::getActivityId, activityId)
                .in(ActivitySignup::getStatus, List.of("报名成功", "已签到", "未签到")).orderByAsc(ActivitySignup::getSignupNo));
        List<Map<String, Object>> rows = new ArrayList<>();
        for (ActivitySignup s : list) {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("userName", s.getUserName());
            String sno = s.getStudentNo();
            m.put("studentNoTail", sno == null ? "" : (sno.length() <= 4 ? sno : sno.substring(sno.length() - 4)));
            m.put("status", s.getStatus());
            m.put("checkinTime", s.getCheckinTime() == null ? "" : s.getCheckinTime().toString());
            rows.add(m);
        }
        return rows;
    }

    // ==================== 定时任务：状态推进 ====================
    @Transactional
    public Map<String, Integer> processStatus() {
        int started = 0, closed = 0, ended = 0, noShow = 0;
        LocalDateTime now = LocalDateTime.now();
        for (Activity a : activityMapper.selectList(new LambdaQueryWrapper<Activity>().in(Activity::getStatus, List.of("报名中", "报名截止", "进行中")))) {
            String from = a.getStatus();
            if ("报名中".equals(from) && a.getSignupDeadline() != null && now.isAfter(a.getSignupDeadline()) && now.isBefore(a.getStartTime())) {
                a.setStatus("报名截止");
                closed++;
            }
            if (List.of("报名中", "报名截止").contains(a.getStatus()) && !now.isBefore(a.getStartTime()) && now.isBefore(a.getEndTime())) {
                a.setStatus("进行中");
                started++;
            }
            if ("进行中".equals(a.getStatus()) && !now.isBefore(a.getEndTime())) {
                a.setStatus("已结束");
                ended++;
                int afterHours = paramService.getInt("business.activity.checkinAfterHours", 2);
                if (now.isAfter(a.getEndTime().plusHours(afterHours))) {
                    List<ActivitySignup> missed = signupMapper.selectList(new LambdaQueryWrapper<ActivitySignup>().eq(ActivitySignup::getActivityId, a.getId()).eq(ActivitySignup::getStatus, "报名成功"));
                    for (ActivitySignup s : missed) {
                        s.setStatus("未签到");
                        s.setUpdatedAt(now);
                        signupMapper.updateById(s);
                        noShow++;
                    }
                }
            }
            if (!from.equals(a.getStatus())) {
                a.setUpdatedAt(now);
                activityMapper.updateById(a);
            }
        }
        return Map.of("started", started, "closed", closed, "ended", ended, "noShow", noShow);
    }

    private String str(Object o) {
        return o == null ? null : String.valueOf(o);
    }

    private String strOr(Object o, String def) {
        if (o == null) return def;
        String s = String.valueOf(o);
        return s.isBlank() ? def : s;
    }

    private Long lng(Object o) {
        if (o == null || String.valueOf(o).isBlank()) return null;
        try {
            return Long.valueOf(String.valueOf(o));
        } catch (Exception e) {
            throw BizException.of("数字格式不正确");
        }
    }

    private Integer intVal(Object o) {
        Long l = lng(o);
        return l == null ? null : l.intValue();
    }

    private BigDecimal decimal(Object o) {
        try {
            return new BigDecimal(String.valueOf(o));
        } catch (Exception e) {
            throw BizException.of("金额格式不正确");
        }
    }

    private LocalDateTime dt(Object o) {
        if (o == null || String.valueOf(o).isBlank()) return null;
        String s = String.valueOf(o).replace(' ', 'T');
        try {
            return LocalDateTime.parse(s);
        } catch (Exception e) {
            try {
                return LocalDateTime.parse(s + "T00:00:00");
            } catch (Exception ex) {
                throw BizException.of("时间格式不正确");
            }
        }
    }
}
