package com.quantaida.campus.module.feedback.controller;

import com.quantaida.campus.common.*;
import com.quantaida.campus.framework.audit.Audit;
import com.quantaida.campus.module.feedback.entity.FeedbackOrder;
import com.quantaida.campus.module.feedback.service.FeedbackService;
import com.quantaida.campus.module.system.service.ExportService;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/tenant/feedback")
@RequiredArgsConstructor
public class FeedbackController {
    private final FeedbackService feedbackService;
    private final ExportService exportService;

    @GetMapping("/list")
    public R<PageResult<Map<String, Object>>> list(@RequestParam(required = false) String keyword, @RequestParam(required = false) String feedbackType,
                                                   @RequestParam(required = false) String involvedDept, @RequestParam(required = false) String status,
                                                   @RequestParam(required = false) Integer overdue, @RequestParam(required = false) Boolean mine,
                                                   @RequestParam(required = false) Boolean myDept,
                                                   @RequestParam(defaultValue = "1") int page, @RequestParam(defaultValue = "20") int size) {
        return R.ok(feedbackService.list(keyword, feedbackType, involvedDept, status, overdue, mine, myDept, page, size));
    }

    @GetMapping("/{id}")
    public R<Map<String, Object>> detail(@PathVariable Long id) {
        return R.ok(feedbackService.detail(id));
    }

    @PostMapping("/submit")
    @Idempotent("feedback-submit")
    @Audit(module = "意见反馈", action = "提交反馈")
    public R<Map<String, Object>> submit(@RequestBody Map<String, Object> req) {
        return R.ok(feedbackService.submit(req));
    }

    @PostMapping("/{id}/accept")
    @Audit(module = "意见反馈", action = "受理反馈")
    public R<Void> accept(@PathVariable Long id, @RequestBody(required = false) Map<String, Object> req) {
        feedbackService.accept(id, req);
        return R.ok();
    }

    @PostMapping("/{id}/close")
    @Audit(module = "意见反馈", action = "关闭反馈")
    public R<Void> close(@PathVariable Long id, @RequestBody Map<String, Object> req) {
        feedbackService.close(id, req);
        return R.ok();
    }

    @PostMapping("/{id}/transfer")
    @Audit(module = "意见反馈", action = "转办反馈")
    public R<Void> transfer(@PathVariable Long id, @RequestBody Map<String, Object> req) {
        feedbackService.transfer(id, req);
        return R.ok();
    }

    @PostMapping("/batch-transfer")
    @Audit(module = "意见反馈", action = "批量转办")
    public R<Map<String, Object>> batchTransfer(@RequestBody Map<String, Object> req) {
        return R.ok(feedbackService.batchTransfer(req));
    }

    @PostMapping("/{id}/reply")
    @Audit(module = "意见反馈", action = "回复反馈")
    public R<Void> reply(@PathVariable Long id, @RequestBody Map<String, Object> req) {
        feedbackService.reply(id, req);
        return R.ok();
    }

    @PostMapping("/{id}/revisit")
    @Audit(module = "意见反馈", action = "回访反馈")
    public R<Void> revisit(@PathVariable Long id, @RequestBody Map<String, Object> req) {
        feedbackService.revisit(id, req);
        return R.ok();
    }

    @PostMapping("/{id}/anonymous-apply")
    @Audit(module = "意见反馈", action = "申请调取匿名身份")
    public R<Map<String, Object>> anonymousApply(@PathVariable Long id, @RequestBody Map<String, Object> req) {
        return R.ok(feedbackService.applyAnonymous(id, req));
    }

    @PostMapping("/anonymous-access/{accessId}/school-approve")
    @Audit(module = "意见反馈", action = "学校确认调取匿名身份")
    public R<Map<String, Object>> schoolApprove(@PathVariable Long accessId, @RequestBody(required = false) Map<String, Object> req) {
        return R.ok(feedbackService.schoolApprove(accessId, req));
    }

    @GetMapping("/export")
    @Audit(module = "意见反馈", action = "导出分析")
    public Map<String, Object> export(@RequestParam(required = false) String feedbackType, @RequestParam(required = false) String status,
                                      @RequestParam(required = false) String startDate, @RequestParam(required = false) String endDate,
                                      HttpServletResponse response) {
        List<FeedbackOrder> list = feedbackService.exportList(feedbackType, status, startDate, endDate);
        List<List<Object>> rows = new ArrayList<>();
        for (FeedbackOrder o : list) {
            boolean anon = o.getAnonymous() != null && o.getAnonymous() == 1;
            rows.add(List.of(o.getFeedbackNo(), o.getFeedbackType(), o.getInvolvedDept() == null ? "" : o.getInvolvedDept(),
                    o.getContent().length() > 40 ? o.getContent().substring(0, 40) + "…" : o.getContent(),
                    o.getStatus(), anon ? "匿名" : MaskUtils.maskName(o.getSubmitterName()),
                    o.getAssignDept() == null ? "" : o.getAssignDept(),
                    o.getReplyTime() == null ? "" : o.getReplyTime().toString(),
                    o.getRevisitSatisfaction() == null ? "" : o.getRevisitSatisfaction(),
                    o.getCreatedAt() == null ? "" : o.getCreatedAt().toString()));
        }
        return exportService.export("意见反馈台账", List.of("反馈单号", "类型", "涉及部门", "内容摘要", "状态", "提交人", "承办部门", "回复时间", "满意度", "提交时间"), rows, response);
    }
}
