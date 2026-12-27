package com.quantaida.campus.module.tenant.controller;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.quantaida.campus.common.*;
import com.quantaida.campus.framework.audit.Audit;
import com.quantaida.campus.module.feedback.entity.AnonymousAccess;
import com.quantaida.campus.module.feedback.entity.FeedbackOrder;
import com.quantaida.campus.module.feedback.mapper.AnonymousAccessMapper;
import com.quantaida.campus.module.feedback.mapper.FeedbackOrderMapper;
import com.quantaida.campus.module.feedback.service.FeedbackService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 平台端补充接口：匿名反馈身份调取的双审批（平台超管确认）。
 * 调用时临时切换到目标学校租户上下文，结束后恢复平台上下文（tenant 0）。
 */
@RestController
@RequestMapping("/api/platform")
@RequiredArgsConstructor
public class PlatformExtraController {
    private final AnonymousAccessMapper accessMapper;
    private final FeedbackOrderMapper feedbackMapper;
    private final FeedbackService feedbackService;

    @GetMapping("/tenants/{tenantId}/anonymous-access")
    public R<List<Map<String, Object>>> list(@PathVariable Long tenantId, @RequestParam(required = false) String status) {
        Perm.require("platform:tenant:view");
        TenantContext.set(tenantId);
        try {
            List<AnonymousAccess> list = accessMapper.selectList(new LambdaQueryWrapper<AnonymousAccess>()
                    .eq(status != null && !status.isBlank(), AnonymousAccess::getStatus, status)
                    .orderByDesc(AnonymousAccess::getId));
            List<Map<String, Object>> out = new ArrayList<>();
            for (AnonymousAccess a : list) {
                Map<String, Object> m = new LinkedHashMap<>();
                m.put("id", a.getId());
                m.put("feedbackId", a.getFeedbackId());
                m.put("applicantName", a.getApplicantName());
                m.put("reason", a.getReason());
                m.put("status", a.getStatus());
                m.put("platformApproved", a.getPlatformApproverId() != null);
                m.put("schoolApproved", a.getSchoolApproverId() != null);
                m.put("platformApproveTime", a.getPlatformApproveTime());
                m.put("schoolApproveTime", a.getSchoolApproveTime());
                m.put("createdAt", a.getCreatedAt());
                FeedbackOrder f = feedbackMapper.selectById(a.getFeedbackId());
                m.put("feedbackNo", f == null ? "" : f.getFeedbackNo());
                m.put("feedbackType", f == null ? "" : f.getFeedbackType());
                out.add(m);
            }
            return R.ok(out);
        } finally {
            TenantContext.set(0L);
        }
    }

    @PostMapping("/tenants/{tenantId}/anonymous-access/{accessId}/approve")
    @Audit(module = "匿名反馈调取", action = "平台超管确认调取", platform = true)
    public R<Map<String, Object>> approve(@PathVariable Long tenantId, @PathVariable Long accessId,
                                          @RequestBody(required = false) Map<String, Object> req) {
        Perm.require("platform:anonymous:approve");
        TenantContext.set(tenantId);
        try {
            return R.ok(feedbackService.platformApprove(tenantId, accessId, req == null ? new LinkedHashMap<>() : req));
        } finally {
            TenantContext.set(0L);
        }
    }
}
