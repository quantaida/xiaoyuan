package com.quantaida.campus.module.system.controller;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.quantaida.campus.common.AuthContext;
import com.quantaida.campus.common.LoginUser;
import com.quantaida.campus.common.R;
import com.quantaida.campus.module.activity.entity.Activity;
import com.quantaida.campus.module.activity.entity.ActivitySignup;
import com.quantaida.campus.module.activity.mapper.ActivityMapper;
import com.quantaida.campus.module.activity.mapper.ActivitySignupMapper;
import com.quantaida.campus.module.errand.entity.ErrandOrder;
import com.quantaida.campus.module.errand.mapper.ErrandOrderMapper;
import com.quantaida.campus.module.feedback.entity.FeedbackOrder;
import com.quantaida.campus.module.feedback.mapper.FeedbackOrderMapper;
import com.quantaida.campus.module.flea.entity.FleaItem;
import com.quantaida.campus.module.flea.mapper.FleaItemMapper;
import com.quantaida.campus.module.lost.entity.LostItem;
import com.quantaida.campus.module.lost.mapper.LostItemMapper;
import com.quantaida.campus.module.repair.entity.RepairOrder;
import com.quantaida.campus.module.repair.mapper.RepairOrderMapper;
import com.quantaida.campus.module.settlement.entity.Evaluation;
import com.quantaida.campus.module.settlement.mapper.EvaluationMapper;
import com.quantaida.campus.module.venue.entity.VenueBooking;
import com.quantaida.campus.module.venue.mapper.VenueBookingMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.*;

/**
 * 学校后台工作台：今日待办、超时告警、服务质量看板（按数据范围最小化：普通用户仅返回本人待办）。
 */
@RestController
@RequestMapping("/api/tenant/dashboard")
@RequiredArgsConstructor
public class SchoolDashboardController {
    private final RepairOrderMapper repairMapper;
    private final VenueBookingMapper bookingMapper;
    private final ActivityMapper activityMapper;
    private final ActivitySignupMapper signupMapper;
    private final LostItemMapper lostMapper;
    private final FleaItemMapper fleaMapper;
    private final ErrandOrderMapper errandMapper;
    private final FeedbackOrderMapper feedbackMapper;
    private final EvaluationMapper evaluationMapper;

    private boolean isStaff(LoginUser u) {
        return u.isReadOnly() || List.of("学校管理员", "平台运营", "学校领导").contains(u.getUserType()) || u.isPlatform();
    }

    private long countRepair(String status) {
        return repairMapper.selectCount(new LambdaQueryWrapper<RepairOrder>().eq(RepairOrder::getStatus, status));
    }

    @GetMapping("/todo")
    public R<Map<String, Object>> todo() {
        LoginUser u = AuthContext.require();
        Map<String, Object> m = new LinkedHashMap<>();
        LocalDateTime now = LocalDateTime.now();
        if (isStaff(u)) {
            m.put("scope", "全校");
            m.put("pendingDispatch", countRepair("待派单"));
            m.put("pendingAccept", countRepair("已派单"));
            m.put("pendingFinishAccept", countRepair("待验收"));
            m.put("pendingVenueReview", bookingMapper.selectCount(new LambdaQueryWrapper<VenueBooking>().eq(VenueBooking::getStatus, "待审核")));
            m.put("pendingVenueCheckin", bookingMapper.selectCount(new LambdaQueryWrapper<VenueBooking>().eq(VenueBooking::getStatus, "已预约").le(VenueBooking::getSlotDate, LocalDate.now())));
            m.put("pendingActivityReview", activityMapper.selectCount(new LambdaQueryWrapper<Activity>().eq(Activity::getStatus, "待审核")));
            m.put("pendingSignupReview", signupMapper.selectCount(new LambdaQueryWrapper<ActivitySignup>().eq(ActivitySignup::getStatus, "待审核")));
            m.put("pendingFleaReview", fleaMapper.selectCount(new LambdaQueryWrapper<FleaItem>().eq(FleaItem::getStatus, "待审核")));
            m.put("pendingLostReview", lostMapper.selectCount(new LambdaQueryWrapper<LostItem>().eq(LostItem::getStatus, "待审核")));
            m.put("pendingFeedbackAccept", feedbackMapper.selectCount(new LambdaQueryWrapper<FeedbackOrder>().eq(FeedbackOrder::getStatus, "待受理")));
            m.put("pendingFeedbackReply", feedbackMapper.selectCount(new LambdaQueryWrapper<FeedbackOrder>().eq(FeedbackOrder::getStatus, "处理中")));
            m.put("pendingErrandAppeal", errandMapper.selectCount(new LambdaQueryWrapper<ErrandOrder>().eq(ErrandOrder::getStatus, "已送达")));
            long overdueFeedback = feedbackMapper.selectCount(new LambdaQueryWrapper<FeedbackOrder>().eq(FeedbackOrder::getOverdueFlag, 1).ne(FeedbackOrder::getStatus, "已关闭"));
            long timeoutRepair = repairMapper.selectCount(new LambdaQueryWrapper<RepairOrder>().eq(RepairOrder::getTimeoutFlag, 1).notIn(RepairOrder::getStatus, List.of("已完成", "已取消")));
            long timeoutPayments = 0;
            m.put("overdueFeedback", overdueFeedback);
            m.put("timeoutRepair", timeoutRepair);
            m.put("timeoutAlerts", overdueFeedback + timeoutRepair + timeoutPayments);
        } else {
            m.put("scope", "本人");
            m.put("myRepairToAccept", repairMapper.selectCount(new LambdaQueryWrapper<RepairOrder>().eq(RepairOrder::getReporterId, u.getUserId()).eq(RepairOrder::getStatus, "待验收")));
            m.put("myRepairOngoing", repairMapper.selectCount(new LambdaQueryWrapper<RepairOrder>().eq(RepairOrder::getReporterId, u.getUserId()).in(RepairOrder::getStatus, List.of("待派单", "已派单", "已接单", "维修中", "待料"))));
            m.put("myVenueUpcoming", bookingMapper.selectCount(new LambdaQueryWrapper<VenueBooking>().eq(VenueBooking::getUserId, u.getUserId()).in(VenueBooking::getStatus, List.of("已预约", "使用中")).ge(VenueBooking::getSlotDate, LocalDate.now())));
            m.put("myActivityUpcoming", signupMapper.selectCount(new LambdaQueryWrapper<ActivitySignup>().eq(ActivitySignup::getUserId, u.getUserId()).in(ActivitySignup::getStatus, List.of("报名成功", "已签到", "未签到"))));
            m.put("myErrandOngoing", errandMapper.selectCount(new LambdaQueryWrapper<ErrandOrder>().eq(ErrandOrder::getUserId, u.getUserId()).in(ErrandOrder::getStatus, List.of("待接单", "已接单", "已取件", "已送达"))));
            m.put("myCourierOngoing", errandMapper.selectCount(new LambdaQueryWrapper<ErrandOrder>().eq(ErrandOrder::getCourierId, u.getUserId()).in(ErrandOrder::getStatus, List.of("已接单", "已取件", "已送达"))));
            m.put("workerPending", repairMapper.selectCount(new LambdaQueryWrapper<RepairOrder>().eq(RepairOrder::getWorkerId, u.getUserId()).in(RepairOrder::getStatus, List.of("已派单", "已接单", "维修中", "待料", "待验收"))));
            m.put("pendingVenueReview", bookingMapper.selectCount(new LambdaQueryWrapper<VenueBooking>().eq(VenueBooking::getStatus, "待审核")));
            m.put("pendingFeedbackAccept", feedbackMapper.selectCount(new LambdaQueryWrapper<FeedbackOrder>().eq(FeedbackOrder::getStatus, "待受理")));
            m.put("timeoutAlerts", 0);
        }
        m.put("serverTime", now);
        return R.ok(m);
    }

    private double avg(List<Evaluation> list) {
        if (list == null || list.isEmpty()) return 0;
        double v = list.stream().filter(e -> e.getScore() != null).mapToInt(Evaluation::getScore).average().orElse(0);
        return BigDecimal.valueOf(v).setScale(2, RoundingMode.HALF_UP).doubleValue();
    }

    private long countBetween(String key, LocalDateTime start, LocalDateTime end) {
        return switch (key) {
            case "repair" -> repairMapper.selectCount(new LambdaQueryWrapper<RepairOrder>().ge(RepairOrder::getCreatedAt, start).lt(RepairOrder::getCreatedAt, end));
            case "venue" -> bookingMapper.selectCount(new LambdaQueryWrapper<VenueBooking>().ge(VenueBooking::getCreatedAt, start).lt(VenueBooking::getCreatedAt, end));
            case "activity" -> signupMapper.selectCount(new LambdaQueryWrapper<ActivitySignup>().ge(ActivitySignup::getCreatedAt, start).lt(ActivitySignup::getCreatedAt, end));
            case "errand" -> errandMapper.selectCount(new LambdaQueryWrapper<ErrandOrder>().ge(ErrandOrder::getCreatedAt, start).lt(ErrandOrder::getCreatedAt, end));
            case "feedback" -> feedbackMapper.selectCount(new LambdaQueryWrapper<FeedbackOrder>().ge(FeedbackOrder::getCreatedAt, start).lt(FeedbackOrder::getCreatedAt, end));
            default -> 0L;
        };
    }

    @GetMapping("/quality")
    public R<Map<String, Object>> quality(@RequestParam(defaultValue = "7") int days) {
        AuthContext.require();
        int d = Math.max(1, Math.min(days, 90));
        LocalDateTime now = LocalDateTime.now();
        LocalDateTime start = LocalDate.now().minusDays(d - 1L).atStartOfDay();
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("days", d);
        m.put("startDate", start.toLocalDate().toString());
        m.put("endDate", LocalDate.now().toString());

        // 报修
        long repairTotal = repairMapper.selectCount(new LambdaQueryWrapper<RepairOrder>().ge(RepairOrder::getCreatedAt, start));
        long repairDone = repairMapper.selectCount(new LambdaQueryWrapper<RepairOrder>().ge(RepairOrder::getCreatedAt, start).eq(RepairOrder::getStatus, "已完成"));
        long repairTimeout = repairMapper.selectCount(new LambdaQueryWrapper<RepairOrder>().ge(RepairOrder::getCreatedAt, start).eq(RepairOrder::getTimeoutFlag, 1));
        Map<String, Object> repair = new LinkedHashMap<>();
        repair.put("total", repairTotal);
        repair.put("done", repairDone);
        repair.put("timeout", repairTimeout);
        repair.put("timeoutRate", repairTotal == 0 ? 0 : BigDecimal.valueOf(repairTimeout * 100.0 / repairTotal).setScale(1, RoundingMode.HALF_UP).doubleValue());
        m.put("repair", repair);

        // 场馆
        long venueTotal = bookingMapper.selectCount(new LambdaQueryWrapper<VenueBooking>().ge(VenueBooking::getCreatedAt, start));
        long venueChecked = bookingMapper.selectCount(new LambdaQueryWrapper<VenueBooking>().ge(VenueBooking::getCreatedAt, start).in(VenueBooking::getStatus, List.of("使用中", "已完成")));
        long venueNoShow = bookingMapper.selectCount(new LambdaQueryWrapper<VenueBooking>().ge(VenueBooking::getCreatedAt, start).eq(VenueBooking::getStatus, "已爽约"));
        Map<String, Object> venue = new LinkedHashMap<>();
        venue.put("total", venueTotal);
        venue.put("checkedIn", venueChecked);
        venue.put("noShow", venueNoShow);
        m.put("venue", venue);

        // 活动
        long actTotal = activityMapper.selectCount(new LambdaQueryWrapper<Activity>().ge(Activity::getCreatedAt, start));
        long signupTotal = signupMapper.selectCount(new LambdaQueryWrapper<ActivitySignup>().ge(ActivitySignup::getCreatedAt, start).in(ActivitySignup::getStatus, List.of("报名成功", "已签到", "未签到")));
        long signupChecked = signupMapper.selectCount(new LambdaQueryWrapper<ActivitySignup>().ge(ActivitySignup::getCreatedAt, start).eq(ActivitySignup::getStatus, "已签到"));
        Map<String, Object> activity = new LinkedHashMap<>();
        activity.put("total", actTotal);
        activity.put("signups", signupTotal);
        activity.put("checkedIn", signupChecked);
        activity.put("checkinRate", signupTotal == 0 ? 0 : BigDecimal.valueOf(signupChecked * 100.0 / signupTotal).setScale(1, RoundingMode.HALF_UP).doubleValue());
        m.put("activity", activity);

        // 跑腿
        long errandTotal = errandMapper.selectCount(new LambdaQueryWrapper<ErrandOrder>().ge(ErrandOrder::getCreatedAt, start));
        long errandDone = errandMapper.selectCount(new LambdaQueryWrapper<ErrandOrder>().ge(ErrandOrder::getCreatedAt, start).eq(ErrandOrder::getStatus, "已完成"));
        Map<String, Object> errand = new LinkedHashMap<>();
        errand.put("total", errandTotal);
        errand.put("done", errandDone);
        m.put("errand", errand);

        // 反馈
        long fbTotal = feedbackMapper.selectCount(new LambdaQueryWrapper<FeedbackOrder>().ge(FeedbackOrder::getCreatedAt, start));
        long fbReplied = feedbackMapper.selectCount(new LambdaQueryWrapper<FeedbackOrder>().ge(FeedbackOrder::getCreatedAt, start).in(FeedbackOrder::getStatus, List.of("已回复", "已回访", "已关闭")));
        long fbOverdue = feedbackMapper.selectCount(new LambdaQueryWrapper<FeedbackOrder>().ge(FeedbackOrder::getCreatedAt, start).eq(FeedbackOrder::getOverdueFlag, 1));
        long fbEscalated = feedbackMapper.selectCount(new LambdaQueryWrapper<FeedbackOrder>().ge(FeedbackOrder::getCreatedAt, start).eq(FeedbackOrder::getEscalateFlag, 1));
        Map<String, Object> feedback = new LinkedHashMap<>();
        feedback.put("total", fbTotal);
        feedback.put("replied", fbReplied);
        feedback.put("overdue", fbOverdue);
        feedback.put("escalated", fbEscalated);
        m.put("feedback", feedback);

        // 评价与满意度
        List<Evaluation> evals = evaluationMapper.selectList(new LambdaQueryWrapper<Evaluation>()
                .eq(Evaluation::getStatus, "已展示").ge(Evaluation::getCreatedAt, start));
        long evalCount = evals.size();
        double avgScore = avg(evals);
        long good = evals.stream().filter(e -> e.getScore() != null && e.getScore() >= 4).count();
        Map<String, Object> evaluation = new LinkedHashMap<>();
        evaluation.put("count", evalCount);
        evaluation.put("avgScore", avgScore);
        evaluation.put("satisfactionRate", evalCount == 0 ? 0 : BigDecimal.valueOf(good * 100.0 / evalCount).setScale(1, RoundingMode.HALF_UP).doubleValue());
        m.put("evaluation", evaluation);

        // 近 7 天趋势（不随 days 改变，固定 7 天）
        List<Map<String, Object>> trend = new ArrayList<>();
        for (int i = 6; i >= 0; i--) {
            LocalDate day = LocalDate.now().minusDays(i);
            LocalDateTime ds = day.atStartOfDay();
            LocalDateTime de = day.plusDays(1).atStartOfDay();
            Map<String, Object> x = new LinkedHashMap<>();
            x.put("date", day.toString().substring(5));
            x.put("repair", countBetween("repair", ds, de));
            x.put("venue", countBetween("venue", ds, de));
            x.put("activity", countBetween("activity", ds, de));
            x.put("errand", countBetween("errand", ds, de));
            x.put("feedback", countBetween("feedback", ds, de));
            trend.add(x);
        }
        m.put("trend", trend);

        // 超时/升级清单（看板标红）
        List<Map<String, Object>> alerts = new ArrayList<>();
        for (FeedbackOrder f : feedbackMapper.selectList(new LambdaQueryWrapper<FeedbackOrder>()
                .in(FeedbackOrder::getStatus, List.of("待受理", "处理中")).and(q -> q.eq(FeedbackOrder::getEscalateFlag, 1).or().eq(FeedbackOrder::getOverdueFlag, 1))
                .orderByDesc(FeedbackOrder::getId).last("LIMIT 10"))) {
            Map<String, Object> x = new LinkedHashMap<>();
            x.put("type", "意见反馈");
            x.put("bizNo", f.getFeedbackNo());
            x.put("title", f.getFeedbackType() + " · " + (f.getStatus()));
            x.put("level", "严重");
            x.put("time", f.getCreatedAt());
            alerts.add(x);
        }
        for (RepairOrder r : repairMapper.selectList(new LambdaQueryWrapper<RepairOrder>()
                .eq(RepairOrder::getTimeoutFlag, 1).notIn(RepairOrder::getStatus, List.of("已完成", "已取消"))
                .orderByDesc(RepairOrder::getId).last("LIMIT 10"))) {
            Map<String, Object> x = new LinkedHashMap<>();
            x.put("type", "报修服务");
            x.put("bizNo", r.getOrderNo());
            x.put("title", r.getFaultType() + " · " + r.getStatus());
            x.put("level", "超时");
            x.put("time", r.getCreatedAt());
            alerts.add(x);
        }
        m.put("alerts", alerts);
        m.put("generatedAt", now);
        return R.ok(m);
    }
}
