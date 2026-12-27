package com.quantaida.campus.module.settlement.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.quantaida.campus.common.*;
import com.quantaida.campus.module.activity.entity.Activity;
import com.quantaida.campus.module.activity.entity.ActivitySignup;
import com.quantaida.campus.module.activity.mapper.ActivityMapper;
import com.quantaida.campus.module.activity.mapper.ActivitySignupMapper;
import com.quantaida.campus.module.errand.entity.ErrandOrder;
import com.quantaida.campus.module.errand.mapper.ErrandOrderMapper;
import com.quantaida.campus.module.feedback.entity.FeedbackOrder;
import com.quantaida.campus.module.feedback.mapper.FeedbackOrderMapper;
import com.quantaida.campus.module.repair.entity.RepairOrder;
import com.quantaida.campus.module.repair.mapper.RepairOrderMapper;
import com.quantaida.campus.module.settlement.entity.Evaluation;
import com.quantaida.campus.module.settlement.entity.PaymentOrder;
import com.quantaida.campus.module.settlement.entity.PaymentRefund;
import com.quantaida.campus.module.settlement.mapper.EvaluationMapper;
import com.quantaida.campus.module.settlement.mapper.PaymentOrderMapper;
import com.quantaida.campus.module.settlement.mapper.PaymentRefundMapper;
import com.quantaida.campus.module.system.entity.SysUser;
import com.quantaida.campus.module.system.mapper.SysUserMapper;
import com.quantaida.campus.module.system.service.NotificationService;
import com.quantaida.campus.module.system.service.ParamService;
import com.quantaida.campus.module.venue.entity.Venue;
import com.quantaida.campus.module.venue.entity.VenueBooking;
import com.quantaida.campus.module.venue.entity.VenueSlot;
import com.quantaida.campus.module.venue.mapper.VenueBookingMapper;
import com.quantaida.campus.module.venue.mapper.VenueMapper;
import com.quantaida.campus.module.venue.mapper.VenueSlotMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.util.*;

@Service
@RequiredArgsConstructor
public class SettlementService {
    private final PaymentOrderMapper paymentMapper;
    private final PaymentRefundMapper refundMapper;
    private final EvaluationMapper evaluationMapper;
    private final VenueBookingMapper bookingMapper;
    private final VenueSlotMapper slotMapper;
    private final VenueMapper venueMapper;
    private final ActivityMapper activityMapper;
    private final ActivitySignupMapper signupMapper;
    private final RepairOrderMapper repairMapper;
    private final ErrandOrderMapper errandMapper;
    private final FeedbackOrderMapper feedbackMapper;
    private final SysUserMapper userMapper;
    private final NotificationService notificationService;
    private final ParamService paramService;

    private boolean isAdmin(LoginUser u) {
        return "学校管理员".equals(u.getUserType()) || "平台运营".equals(u.getUserType());
    }

    public boolean hasOpenOrder(String bizType, Long bizId) {
        return paymentMapper.selectCount(new LambdaQueryWrapper<PaymentOrder>().eq(PaymentOrder::getBizType, bizType)
                .eq(PaymentOrder::getBizId, bizId).in(PaymentOrder::getStatus, List.of("待支付", "已支付"))) > 0;
    }

    public List<PaymentOrder> createOrder(String bizType, Long bizId, String bizNo, String feeType, Long userId, String userName, BigDecimal amount) {
        List<PaymentOrder> out = new ArrayList<>();
        if (amount == null || amount.compareTo(BigDecimal.ZERO) <= 0) return out;
        PaymentOrder p = new PaymentOrder();
        p.setTenantId(TenantContext.get());
        p.setPaymentNo(BizNo.gen("PAY"));
        p.setBizType(bizType);
        p.setBizId(bizId);
        p.setBizNo(bizNo);
        p.setFeeType(feeType);
        p.setUserId(userId);
        p.setUserName(userName);
        p.setAmount(amount.setScale(2, RoundingMode.HALF_UP));
        p.setPaidAmount(BigDecimal.ZERO);
        p.setRefundAmount(BigDecimal.ZERO);
        p.setStatus("待支付");
        p.setExpireAt(LocalDateTime.now().plusHours(paramService.getInt("business.payment.timeoutHours", 24)));
        p.setCreatedAt(LocalDateTime.now());
        p.setUpdatedAt(LocalDateTime.now());
        p.setDeleted(0);
        paymentMapper.insert(p);
        out.add(p);
        return out;
    }

    @Transactional
    public void paySuccess(Long paymentId, String paymentMethod, String transactionNo) {
        PaymentOrder p = paymentMapper.selectById(paymentId);
        if (p == null) throw BizException.notFound("缴费单不存在");
        if ("已支付".equals(p.getStatus()) || "已退款".equals(p.getStatus())) return; // 幂等
        if (!"待支付".equals(p.getStatus())) throw BizException.of("缴费单已关闭，无法支付");
        if (paymentMethod == null || paymentMethod.isBlank()) paymentMethod = "微信支付";
        if (!List.of("微信支付", "线下缴纳", "学校代扣").contains(paymentMethod)) throw BizException.of("不支持的支付方式");
        p.setStatus("已支付");
        p.setPaidAmount(p.getAmount());
        p.setPaymentMethod(paymentMethod);
        p.setPaidAt(LocalDateTime.now());
        p.setTransactionNo(transactionNo != null ? transactionNo : BizNo.gen("TX"));
        p.setUpdatedAt(LocalDateTime.now());
        paymentMapper.updateById(p);
        onPaid(p);
    }

    private void onPaid(PaymentOrder p) {
        if ("场馆预约".equals(p.getBizType())) {
            VenueBooking b = bookingMapper.selectById(p.getBizId());
            if (b == null) return;
            List<PaymentOrder> orders = paymentMapper.selectList(new LambdaQueryWrapper<PaymentOrder>()
                    .eq(PaymentOrder::getBizType, "场馆预约").eq(PaymentOrder::getBizId, b.getId()).in(PaymentOrder::getStatus, List.of("待支付", "已支付")));
            boolean allPaid = orders.stream().allMatch(o -> "已支付".equals(o.getStatus()) || "已退款".equals(o.getStatus()));
            if (allPaid) {
                b.setPaid(1);
                if ("待审核".equals(b.getStatus()) && paramService.getBool("business.venue.internalAutoApprove", true) && !"校外访客".equals(b.getUserType())) {
                    b.setStatus("已预约");
                    notifyVenueAdmins("venue-auto-approved", "场馆预约已通过", b, "预约单 " + b.getBookingNo() + " 已自动审核通过，核销码 " + b.getVerifyCode());
                }
                b.setUpdatedAt(LocalDateTime.now());
                bookingMapper.updateById(b);
            }
            if (!"取消".equals(p.getFeeType())) {
                notifyVenueAdmins("venue-paid", "场馆预约已支付", b, "预约单 " + b.getBookingNo() + " 已支付" + p.getFeeType() + " " + p.getAmount() + " 元");
            }
        } else if ("活动报名".equals(p.getBizType())) {
            ActivitySignup s = signupMapper.selectById(p.getBizId());
            if (s != null) {
                s.setPayStatus("已支付");
                s.setFeePaid(s.getFeePaid() == null ? p.getAmount() : s.getFeePaid().add(p.getAmount()));
                s.setUpdatedAt(LocalDateTime.now());
                signupMapper.updateById(s);
            }
        } else if ("跑腿".equals(p.getBizType())) {
            ErrandOrder o = errandMapper.selectById(p.getBizId());
            if (o != null && "待接单".equals(o.getStatus())) {
                notificationService.notify("errand-paid", "跑腿订单已支付", List.of(o.getUserId()), Map.of("单号", o.getOrderNo()), o.getOrderNo() + "PAID");
            }
        }
    }

    private void notifyVenueAdmins(String node, String title, VenueBooking b, String content) {
        List<SysUser> admins = userMapper.selectList(new LambdaQueryWrapper<SysUser>().in(SysUser::getUserType, List.of("学校管理员", "平台运营")).eq(SysUser::getStatus, 1));
        notificationService.notify(node, title, admins.stream().map(SysUser::getId).toList(),
                Map.of("单号", b.getBookingNo()), b.getBookingNo() + node);
        if (b.getUserId() != null) {
            notificationService.notify(node + "-user", "场馆预约进展", List.of(b.getUserId()), Map.of("单号", b.getBookingNo(), "状态", b.getStatus()), b.getBookingNo() + node + "U");
        }
    }

    @Transactional
    public PaymentRefund refund(PaymentOrder p, String reason, BigDecimal amount, LoginUser operator) {
        if (!"已支付".equals(p.getStatus())) throw BizException.of("仅已支付的缴费单可以退款");
        String[] allow = {"用户取消", "场馆闭馆", "活动取消", "服务不到位", "重复支付"};
        if (reason == null || !Arrays.asList(allow).contains(reason)) throw BizException.of("退款原因须为：用户取消、场馆闭馆、活动取消、服务不到位、重复支付");
        BigDecimal paid = p.getPaidAmount() == null ? p.getAmount() : p.getPaidAmount();
        BigDecimal remain = paid.subtract(p.getRefundAmount() == null ? BigDecimal.ZERO : p.getRefundAmount());
        BigDecimal amt = amount == null ? remain : amount;
        if (amt.compareTo(BigDecimal.ZERO) <= 0) throw BizException.of("退款金额必须大于 0");
        if (amt.compareTo(remain) > 0) throw BizException.of("退款金额不能超过已收未退金额 " + remain + " 元");
        p.setRefundAmount((p.getRefundAmount() == null ? BigDecimal.ZERO : p.getRefundAmount()).add(amt));
        p.setStatus("已退款");
        p.setRefundedAt(LocalDateTime.now());
        p.setUpdatedAt(LocalDateTime.now());
        paymentMapper.updateById(p);
        PaymentRefund r = new PaymentRefund();
        r.setTenantId(TenantContext.get());
        r.setRefundNo(BizNo.gen("RF"));
        r.setPaymentId(p.getId());
        r.setPaymentNo(p.getPaymentNo());
        r.setUserId(p.getUserId());
        r.setAmount(amt);
        r.setReason(reason);
        r.setStatus("已退款");
        r.setApplyBy(operator == null ? 0L : operator.getUserId());
        r.setApproveBy(operator == null ? 0L : operator.getUserId());
        r.setApproveTime(LocalDateTime.now());
        r.setExecutedAt(LocalDateTime.now());
        r.setTransactionNo(BizNo.gen("RTX"));
        r.setCreatedAt(LocalDateTime.now());
        r.setUpdatedAt(LocalDateTime.now());
        refundMapper.insert(r);
        if (p.getUserId() != null) {
            notificationService.notify("refund-success", "退款已到账", List.of(p.getUserId()),
                    Map.of("单号", p.getPaymentNo(), "金额", amt.toPlainString(), "原因", reason), r.getRefundNo());
        }
        return r;
    }

    @Transactional
    public PaymentRefund refundById(Long id, Map<String, Object> req) {
        LoginUser operator = AuthContext.require();
        if (!isAdmin(operator) && !"平台财务".equals(operator.getUserType())) throw BizException.forbidden("仅平台运营或平台财务可以执行退款");
        PaymentOrder p = paymentMapper.selectById(id);
        if (p == null) throw BizException.notFound("缴费单不存在");
        BigDecimal amount = null;
        if (req != null && req.get("amount") != null && !String.valueOf(req.get("amount")).isBlank()) {
            try {
                amount = new BigDecimal(String.valueOf(req.get("amount")));
            } catch (Exception e) {
                throw BizException.of("退款金额格式不正确");
            }
        }
        return refund(p, req == null ? null : String.valueOf(req.get("reason")), amount, operator);
    }

    public PageResult<Map<String, Object>> listPayments(String keyword, String status, String feeType, String bizType, Boolean mine, int page, int size) {
        LoginUser u = AuthContext.require();
        LambdaQueryWrapper<PaymentOrder> w = new LambdaQueryWrapper<>();
        if (Boolean.TRUE.equals(mine) || (!isAdmin(u) && !"学校领导".equals(u.getUserType()) && !"平台财务".equals(u.getUserType()))) {
            w.eq(PaymentOrder::getUserId, u.getUserId());
        }
        w.and(keyword != null && !keyword.isBlank(), q -> q.like(PaymentOrder::getPaymentNo, keyword).or().like(PaymentOrder::getBizNo, keyword).or().like(PaymentOrder::getUserName, keyword))
                .eq(status != null && !status.isBlank(), PaymentOrder::getStatus, status)
                .eq(feeType != null && !feeType.isBlank(), PaymentOrder::getFeeType, feeType)
                .eq(bizType != null && !bizType.isBlank(), PaymentOrder::getBizType, bizType)
                .orderByDesc(PaymentOrder::getId);
        Page<PaymentOrder> p = paymentMapper.selectPage(new Page<>(Math.max(page, 1), Math.min(Math.max(size, 1), 100)), w);
        List<Map<String, Object>> rows = new ArrayList<>();
        for (PaymentOrder o : p.getRecords()) rows.add(toRow(o));
        return PageResult.of(rows, p.getTotal(), p.getCurrent(), p.getSize());
    }

    public Map<String, Object> paymentDetail(Long id) {
        PaymentOrder o = paymentMapper.selectById(id);
        if (o == null) throw BizException.notFound("缴费单不存在");
        LoginUser u = AuthContext.require();
        if (!isAdmin(u) && !"学校领导".equals(u.getUserType()) && !"平台财务".equals(u.getUserType()) && !Objects.equals(o.getUserId(), u.getUserId())) {
            throw BizException.forbidden("无权查看该缴费单");
        }
        Map<String, Object> m = toRow(o);
        List<PaymentRefund> refunds = refundMapper.selectList(new LambdaQueryWrapper<PaymentRefund>().eq(PaymentRefund::getPaymentId, id).orderByDesc(PaymentRefund::getId));
        m.put("refunds", refunds);
        return m;
    }

    private Map<String, Object> toRow(PaymentOrder o) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", o.getId());
        m.put("paymentNo", o.getPaymentNo());
        m.put("bizType", o.getBizType());
        m.put("bizId", o.getBizId());
        m.put("bizNo", o.getBizNo());
        m.put("feeType", o.getFeeType());
        m.put("userId", o.getUserId());
        m.put("userName", o.getUserName());
        m.put("amount", o.getAmount());
        m.put("paidAmount", o.getPaidAmount());
        m.put("refundAmount", o.getRefundAmount());
        m.put("paymentMethod", o.getPaymentMethod());
        m.put("status", o.getStatus());
        m.put("transactionNo", o.getTransactionNo());
        m.put("paidAt", o.getPaidAt());
        m.put("refundedAt", o.getRefundedAt());
        m.put("expireAt", o.getExpireAt());
        m.put("closeReason", o.getCloseReason());
        m.put("createdAt", o.getCreatedAt());
        return m;
    }

    public List<PaymentOrder> exportPayments(String status, String feeType) {
        LoginUser u = AuthContext.require();
        if (!isAdmin(u) && !"平台财务".equals(u.getUserType()) && !"学校领导".equals(u.getUserType())) throw BizException.forbidden("无权导出缴费对账单");
        return paymentMapper.selectList(new LambdaQueryWrapper<PaymentOrder>()
                .eq(status != null && !status.isBlank(), PaymentOrder::getStatus, status)
                .eq(feeType != null && !feeType.isBlank(), PaymentOrder::getFeeType, feeType)
                .orderByDesc(PaymentOrder::getId).last("LIMIT 5001"));
    }

    @Transactional
    public void close(Long id) {
        LoginUser operator = AuthContext.require();
        if (!isAdmin(operator) && !"平台财务".equals(operator.getUserType())) throw BizException.forbidden("仅平台运营或平台财务可以关闭缴费单");
        PaymentOrder p = paymentMapper.selectById(id);
        if (p == null) throw BizException.notFound("缴费单不存在");
        if (!"待支付".equals(p.getStatus())) throw BizException.of("仅待支付的缴费单可以关闭");
        closeOrder(p, "管理员手动关闭");
    }

    private void closeOrder(PaymentOrder p, String reason) {
        p.setStatus("已关闭");
        p.setCloseReason(reason);
        p.setUpdatedAt(LocalDateTime.now());
        paymentMapper.updateById(p);
        if ("场馆预约".equals(p.getBizType())) {
            VenueBooking b = bookingMapper.selectById(p.getBizId());
            if (b != null && ("待审核".equals(b.getStatus()) || "已预约".equals(b.getStatus())) && !hasPaidOrder("场馆预约", b.getId())) {
                b.setStatus("已取消");
                b.setCancelReason("超时未支付自动关闭");
                b.setUpdatedAt(LocalDateTime.now());
                bookingMapper.updateById(b);
                if (b.getSlotId() != null) slotMapper.releaseSlot(b.getSlotId());
                if (b.getUserId() != null) notificationService.notify("venue-pay-timeout", "预约超时未支付已关闭", List.of(b.getUserId()),
                        Map.of("单号", b.getBookingNo()), b.getBookingNo() + "CLOSE");
            }
        } else if ("活动报名".equals(p.getBizType())) {
            ActivitySignup s = signupMapper.selectById(p.getBizId());
            if (s != null && "待支付".equals(s.getPayStatus()) && List.of("待审核", "报名成功").contains(s.getStatus())) {
                s.setStatus("已取消");
                s.setPayStatus("已关闭");
                s.setReviewReason("超时未支付自动关闭");
                s.setUpdatedAt(LocalDateTime.now());
                signupMapper.updateById(s);
                promoteWaitlist(s.getActivityId());
            }
        }
    }

    private boolean hasPaidOrder(String bizType, Long bizId) {
        return paymentMapper.selectCount(new LambdaQueryWrapper<PaymentOrder>().eq(PaymentOrder::getBizType, bizType)
                .eq(PaymentOrder::getBizId, bizId).eq(PaymentOrder::getStatus, "已支付")) > 0;
    }

    /** 活动名额释放后候补自动顶上（与 ActivityService 同口径）。 */
    public void promoteWaitlist(Long activityId) {
        Activity a = activityMapper.selectById(activityId);
        if (a == null || !"报名中".equals(a.getStatus())) return;
        int quota = a.getQuota() == null ? 0 : a.getQuota();
        int success = (int) (long) signupMapper.selectCount(new LambdaQueryWrapper<ActivitySignup>()
                .eq(ActivitySignup::getActivityId, activityId).in(ActivitySignup::getStatus, List.of("报名成功", "已签到", "未签到")));
        while (success < quota) {
            List<ActivitySignup> wait = signupMapper.selectList(new LambdaQueryWrapper<ActivitySignup>()
                    .eq(ActivitySignup::getActivityId, activityId).eq(ActivitySignup::getStatus, "候补中")
                    .orderByAsc(ActivitySignup::getWaitlistNo).last("LIMIT 1"));
            if (wait.isEmpty()) break;
            ActivitySignup w = wait.get(0);
            w.setStatus("报名成功");
            w.setWaitlistNo(null);
            w.setUpdatedAt(LocalDateTime.now());
            signupMapper.updateById(w);
            success++;
            notificationService.notify("activity-waitlist-promoted", "候补转正通知", List.of(w.getUserId()),
                    Map.of("活动", a.getActivityName()), w.getSignupNo() + "P" + System.currentTimeMillis());
        }
        long waiting = signupMapper.selectCount(new LambdaQueryWrapper<ActivitySignup>().eq(ActivitySignup::getActivityId, activityId).eq(ActivitySignup::getStatus, "候补中"));
        long ok = signupMapper.selectCount(new LambdaQueryWrapper<ActivitySignup>().eq(ActivitySignup::getActivityId, activityId).in(ActivitySignup::getStatus, List.of("报名成功", "已签到", "未签到")));
        a.setSignupCount((int) ok);
        a.setWaitlistCount((int) waiting);
        if (ok < quota && "报名截止".equals(a.getStatus())) a.setStatus("报名中");
        a.setUpdatedAt(LocalDateTime.now());
        activityMapper.updateById(a);
    }

    @Transactional
    public Map<String, Integer> closeTimeoutPayments() {
        int closed = 0, refunds = 0;
        LocalDateTime now = LocalDateTime.now();
        List<PaymentOrder> list = paymentMapper.selectList(new LambdaQueryWrapper<PaymentOrder>()
                .eq(PaymentOrder::getStatus, "待支付").lt(PaymentOrder::getExpireAt, now).last("LIMIT 500"));
        for (PaymentOrder p : list) {
            closeOrder(p, "超时未支付自动关闭");
            closed++;
        }
        // 退款失败单（待退款）自动重试
        List<PaymentRefund> pending = refundMapper.selectList(new LambdaQueryWrapper<PaymentRefund>().eq(PaymentRefund::getStatus, "待退款").last("LIMIT 100"));
        for (PaymentRefund r : pending) {
            r.setStatus("已退款");
            r.setExecutedAt(now);
            r.setTransactionNo(BizNo.gen("RTX"));
            r.setUpdatedAt(now);
            refundMapper.updateById(r);
            refunds++;
        }
        return Map.of("closed", closed, "refunds", refunds);
    }

    // ==================== 评价 ====================
    @Transactional
    public Map<String, Object> submitEvaluation(Map<String, Object> req) {
        LoginUser u = AuthContext.require();
        String bizType = req.get("bizType") == null ? null : String.valueOf(req.get("bizType"));
        Long bizId = req.get("bizId") == null ? null : Long.valueOf(String.valueOf(req.get("bizId")));
        Object scoreObj = req.get("score");
        if (bizType == null || bizId == null) throw BizException.of("请指定要评价的单据");
        if (!List.of("报修", "场馆预约", "活动报名", "跑腿", "意见反馈").contains(bizType)) throw BizException.of("不支持的评价单据类型");
        int score;
        try {
            score = Integer.parseInt(String.valueOf(scoreObj));
        } catch (Exception e) {
            throw BizException.of("请选择评分");
        }
        if (score < 1 || score > 5) throw BizException.of("评分须在 1 到 5 星之间");
        String content = req.get("content") == null ? null : String.valueOf(req.get("content"));
        if (content != null && content.length() > 200) throw BizException.of("评价内容不能超过 200 字");
        String bizNo = checkEvaluable(bizType, bizId, u);
        if (evaluationMapper.selectCount(new LambdaQueryWrapper<Evaluation>().eq(Evaluation::getBizType, bizType).eq(Evaluation::getBizId, bizId)) > 0) {
            throw BizException.of("该单据已评价过，一条单据只能评一次");
        }
        Evaluation e = new Evaluation();
        e.setTenantId(TenantContext.get());
        e.setBizType(bizType);
        e.setBizId(bizId);
        e.setBizNo(bizNo);
        e.setEvaluatorId(u.getUserId());
        e.setEvaluatorName(u.getRealName());
        e.setScore(score);
        e.setSatisfaction(satisfactionOf(score));
        Object tags = req.get("tags");
        if (tags != null) {
            try {
                e.setTags(tags instanceof String ? (String) tags : new com.fasterxml.jackson.databind.ObjectMapper().writeValueAsString(tags));
            } catch (Exception ex) {
                e.setTags(String.valueOf(tags));
            }
        }
        e.setContent(content);
        e.setAnonymous(Integer.valueOf(1).equals(req.get("anonymous") == null ? null : Integer.valueOf(String.valueOf(req.get("anonymous")))) ? 1 : 0);
        e.setStatus("已展示");
        e.setCreatedAt(LocalDateTime.now());
        e.setUpdatedAt(LocalDateTime.now());
        evaluationMapper.insert(e);
        if (score <= 2) notifyAdmins("evaluation-low", "差评跟进待办", "单据 " + bizNo + " 收到 " + e.getSatisfaction() + " 评价，请及时跟进", "EVAL" + e.getId());
        return Map.of("id", e.getId(), "message", "感谢评价", "satisfaction", e.getSatisfaction());
    }

    private String satisfactionOf(int score) {
        return switch (score) {
            case 5 -> "非常满意";
            case 4 -> "满意";
            case 3 -> "一般";
            case 2 -> "不满意";
            default -> "很不满意";
        };
    }

    private String checkEvaluable(String bizType, Long bizId, LoginUser u) {
        switch (bizType) {
            case "报修" -> {
                RepairOrder o = repairMapper.selectById(bizId);
                if (o == null) throw BizException.notFound("报修单不存在");
                if (!Objects.equals(o.getReporterId(), u.getUserId())) throw BizException.forbidden("仅报修人可评价");
                if (!"已完成".equals(o.getStatus())) throw BizException.of("报修单完成后才能评价");
                return o.getOrderNo();
            }
            case "场馆预约" -> {
                VenueBooking b = bookingMapper.selectById(bizId);
                if (b == null) throw BizException.notFound("预约单不存在");
                if (!Objects.equals(b.getUserId(), u.getUserId())) throw BizException.forbidden("仅预约人可评价");
                if (!"已完成".equals(b.getStatus())) throw BizException.of("预约使用完成后才能评价");
                return b.getBookingNo();
            }
            case "活动报名" -> {
                ActivitySignup s = signupMapper.selectById(bizId);
                if (s == null) throw BizException.notFound("报名单不存在");
                if (!Objects.equals(s.getUserId(), u.getUserId())) throw BizException.forbidden("仅报名人可评价");
                if (!List.of("已签到", "未签到").contains(s.getStatus()) && !"已结束".equals(activityStatus(s.getActivityId()))) {
                    throw BizException.of("活动结束后才能评价");
                }
                return s.getSignupNo();
            }
            case "跑腿" -> {
                ErrandOrder o = errandMapper.selectById(bizId);
                if (o == null) throw BizException.notFound("跑腿订单不存在");
                if (!Objects.equals(o.getUserId(), u.getUserId())) throw BizException.forbidden("仅下单人可评价");
                if (!"已完成".equals(o.getStatus())) throw BizException.of("跑腿订单完成后才能评价");
                return o.getOrderNo();
            }
            default -> {
                FeedbackOrder f = feedbackMapper.selectById(bizId);
                if (f == null) throw BizException.notFound("反馈单不存在");
                if (!Objects.equals(f.getSubmitterId(), u.getUserId())) throw BizException.forbidden("仅反馈人可评价");
                if (!"已回访".equals(f.getStatus())) throw BizException.of("反馈回访后才能评价");
                return f.getFeedbackNo();
            }
        }
    }

    private String activityStatus(Long id) {
        Activity a = activityMapper.selectById(id);
        return a == null ? "" : a.getStatus();
    }

    private void notifyAdmins(String node, String title, String content, String bizNo) {
        List<SysUser> admins = userMapper.selectList(new LambdaQueryWrapper<SysUser>().in(SysUser::getUserType, List.of("学校管理员", "平台运营")).eq(SysUser::getStatus, 1));
        notificationService.notify(node, title, admins.stream().map(SysUser::getId).toList(), Map.of("内容", content), bizNo);
    }

    @Transactional
    public void hideEvaluation(Long id, Map<String, Object> req) {
        LoginUser u = AuthContext.require();
        if (!isAdmin(u)) throw BizException.forbidden("仅平台运营可以隐藏评价");
        Evaluation e = evaluationMapper.selectById(id);
        if (e == null) throw BizException.notFound("评价不存在");
        String reason = req == null || req.get("reason") == null ? null : String.valueOf(req.get("reason"));
        if (reason == null || reason.isBlank()) throw BizException.of("请填写隐藏原因");
        if (!"已展示".equals(e.getStatus())) throw BizException.of("该评价当前不是展示状态");
        e.setStatus("已隐藏");
        e.setHideReason(reason);
        e.setHiddenBy(u.getUsername());
        e.setHiddenAt(LocalDateTime.now());
        e.setUpdatedAt(LocalDateTime.now());
        evaluationMapper.updateById(e);
        notificationService.notify("evaluation-hidden", "评价已隐藏", List.of(e.getEvaluatorId()), Map.of("单据", e.getBizNo() == null ? "" : e.getBizNo(), "原因", reason), "EVALHIDE" + e.getId());
    }

    public PageResult<Map<String, Object>> listEvaluations(String bizType, String status, String keyword, int page, int size) {
        LambdaQueryWrapper<Evaluation> w = new LambdaQueryWrapper<Evaluation>()
                .eq(bizType != null && !bizType.isBlank(), Evaluation::getBizType, bizType)
                .eq(status != null && !status.isBlank(), Evaluation::getStatus, status)
                .like(keyword != null && !keyword.isBlank(), Evaluation::getBizNo, keyword)
                .orderByDesc(Evaluation::getId);
        Page<Evaluation> p = evaluationMapper.selectPage(new Page<>(Math.max(page, 1), Math.min(Math.max(size, 1), 100)), w);
        List<Map<String, Object>> rows = new ArrayList<>();
        for (Evaluation e : p.getRecords()) {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("id", e.getId());
            m.put("bizType", e.getBizType());
            m.put("bizId", e.getBizId());
            m.put("bizNo", e.getBizNo());
            m.put("evaluatorName", e.getAnonymous() != null && e.getAnonymous() == 1 ? "匿名用户" : MaskUtils.maskName(e.getEvaluatorName()));
            m.put("score", e.getScore());
            m.put("satisfaction", e.getSatisfaction());
            m.put("tags", e.getTags());
            m.put("content", e.getContent());
            m.put("anonymous", e.getAnonymous());
            m.put("status", e.getStatus());
            m.put("hideReason", e.getHideReason());
            m.put("createdAt", e.getCreatedAt());
            rows.add(m);
        }
        return PageResult.of(rows, p.getTotal(), p.getCurrent(), p.getSize());
    }
}
