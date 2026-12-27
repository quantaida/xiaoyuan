package com.quantaida.campus.module.activity.controller;

import com.quantaida.campus.common.*;
import com.quantaida.campus.framework.audit.Audit;
import com.quantaida.campus.module.activity.entity.Activity;
import com.quantaida.campus.module.activity.entity.ActivitySignup;
import com.quantaida.campus.module.activity.service.ActivityService;
import com.quantaida.campus.module.system.service.ExportService;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/tenant/activity")
@RequiredArgsConstructor
public class ActivityController {
    private final ActivityService activityService;
    private final ExportService exportService;

    @GetMapping("/list")
    public R<PageResult<Map<String, Object>>> list(@RequestParam(required = false) String keyword, @RequestParam(required = false) String status,
                                                   @RequestParam(required = false) Boolean mine, @RequestParam(required = false) Boolean publicOnly,
                                                   @RequestParam(defaultValue = "1") int page, @RequestParam(defaultValue = "20") int size) {
        return R.ok(activityService.listActivities(keyword, status, mine, publicOnly, page, size));
    }

    @GetMapping("/{id}")
    public R<Map<String, Object>> detail(@PathVariable Long id) {
        return R.ok(activityService.activityDetail(id));
    }

    @PostMapping("/save")
    @Audit(module = "活动管理", action = "保存活动")
    public R<Activity> save(@RequestBody Map<String, Object> req) {
        return R.ok(activityService.saveActivity(req));
    }

    @PostMapping("/{id}/submit")
    @Audit(module = "活动管理", action = "提交审核")
    public R<Void> submit(@PathVariable Long id) {
        activityService.submitReview(id);
        return R.ok();
    }

    @PostMapping("/{id}/review")
    @Audit(module = "活动管理", action = "审核活动")
    public R<Void> review(@PathVariable Long id, @RequestBody Map<String, Object> req) {
        activityService.reviewActivity(id, req);
        return R.ok();
    }

    @PostMapping("/{id}/cancel-apply")
    @Audit(module = "活动管理", action = "申请取消活动")
    public R<Void> cancelApply(@PathVariable Long id, @RequestBody Map<String, Object> req) {
        activityService.applyCancel(id, req);
        return R.ok();
    }

    @PostMapping("/{id}/cancel-review")
    @Audit(module = "活动管理", action = "审核取消活动")
    public R<Void> cancelReview(@PathVariable Long id, @RequestBody Map<String, Object> req) {
        activityService.reviewCancel(id, req);
        return R.ok();
    }

    @PostMapping("/{id}/cancel")
    @Audit(module = "活动管理", action = "取消活动")
    public R<Void> cancel(@PathVariable Long id, @RequestBody(required = false) Map<String, Object> req) {
        activityService.cancelDirect(id, req);
        return R.ok();
    }

    @PostMapping("/{id}/signup")
    @Idempotent("activity-signup")
    @Audit(module = "活动管理", action = "报名活动")
    public R<Map<String, Object>> signup(@PathVariable Long id, @RequestBody(required = false) Map<String, Object> req) {
        return R.ok(activityService.signup(id, req));
    }

    @GetMapping("/signups")
    public R<PageResult<Map<String, Object>>> signups(@RequestParam(required = false) Long activityId, @RequestParam(required = false) String status,
                                                      @RequestParam(required = false) String keyword, @RequestParam(required = false) Boolean mine,
                                                      @RequestParam(defaultValue = "1") int page, @RequestParam(defaultValue = "20") int size) {
        return R.ok(activityService.signups(activityId, status, keyword, mine, page, size));
    }

    @PostMapping("/signups/{id}/review")
    @Audit(module = "活动管理", action = "审核报名")
    public R<Void> reviewSignup(@PathVariable Long id, @RequestBody Map<String, Object> req) {
        activityService.reviewSignup(id, req);
        return R.ok();
    }

    @PostMapping("/signups/batch-review")
    @Audit(module = "活动管理", action = "批量审核报名")
    public R<Map<String, Object>> batchReview(@RequestBody Map<String, Object> req) {
        return R.ok(activityService.batchReview(req));
    }

    @PostMapping("/signups/{id}/cancel")
    @Audit(module = "活动管理", action = "取消报名")
    public R<Void> cancelSignup(@PathVariable Long id, @RequestBody(required = false) Map<String, Object> req) {
        activityService.cancelSignup(id, req, false);
        return R.ok();
    }

    @PostMapping("/signups/{id}/organizer-cancel")
    @Audit(module = "活动管理", action = "主办方取消报名")
    public R<Void> organizerCancel(@PathVariable Long id, @RequestBody(required = false) Map<String, Object> req) {
        activityService.cancelSignup(id, req, true);
        return R.ok();
    }

    @PostMapping("/signups/{id}/checkin")
    @Idempotent("activity-checkin")
    @Audit(module = "活动管理", action = "活动签到")
    public R<Void> checkin(@PathVariable Long id, @RequestBody(required = false) Map<String, Object> req) {
        activityService.checkin(id, req);
        return R.ok();
    }

    @PostMapping("/checkin-by-code")
    @Audit(module = "活动管理", action = "扫码签到")
    public R<Map<String, Object>> checkinByCode(@RequestBody Map<String, Object> req) {
        return R.ok(activityService.checkinByCode(req));
    }

    @PostMapping("/{id}/print-signup-sheet")
    @Audit(module = "活动管理", action = "打印签到表")
    public R<Map<String, Object>> printSignupSheet(@PathVariable Long id) {
        return R.ok(Map.of("activity", activityService.activityDetail(id), "rows", activityService.printSignups(id)));
    }

    @GetMapping("/{id}/signups/export")
    @Audit(module = "活动管理", action = "导出名单")
    public Map<String, Object> export(@PathVariable Long id, @RequestParam(required = false) String status, HttpServletResponse response) {
        List<ActivitySignup> list = activityService.exportSignups(id, status);
        List<List<Object>> rows = new ArrayList<>();
        for (ActivitySignup s : list) {
            String sno = s.getStudentNo();
            rows.add(List.of(s.getSignupNo(), MaskUtils.maskName(s.getUserName()), sno == null ? "" : (sno.length() <= 4 ? sno : sno.substring(sno.length() - 4)),
                    MaskUtils.maskPhone(s.getUserPhone()), s.getCompanionCount() == null ? 0 : s.getCompanionCount(), s.getStatus(),
                    s.getPayStatus() == null ? "" : s.getPayStatus(), s.getFeePaid() == null ? "0" : s.getFeePaid().toString(),
                    s.getCreatedAt() == null ? "" : s.getCreatedAt().toString(), s.getCheckinTime() == null ? "" : s.getCheckinTime().toString()));
        }
        return exportService.export("活动报名名单", List.of("报名单号", "报名人", "学号后四位", "手机号", "随行人数", "报名状态", "缴费状态", "已缴金额", "报名时间", "签到时间"), rows, response);
    }
}
