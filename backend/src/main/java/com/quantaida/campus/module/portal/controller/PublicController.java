package com.quantaida.campus.module.portal.controller;

import com.quantaida.campus.common.BizException;
import com.quantaida.campus.common.R;
import com.quantaida.campus.common.TenantContext;
import com.quantaida.campus.framework.security.CaptchaService;
import com.quantaida.campus.module.feedback.service.FeedbackService;
import com.quantaida.campus.module.portal.service.PortalLeadService;
import com.quantaida.campus.module.portal.service.PortalSiteService;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.web.bind.annotation.*;

import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 门户公共接口（无需登录）：站点信息、图形验证码、在线留言/反馈提交、反馈进度查询。
 * 租户由 Host 解析，不信任前端传入的 tenantId。
 */
@RestController
@RequestMapping("/api/public")
@RequiredArgsConstructor
public class PublicController {
    private final PortalSiteService siteService;
    private final PortalLeadService leadService;
    private final FeedbackService feedbackService;
    private final CaptchaService captchaService;
    private final StringRedisTemplate redis;

    private PortalSiteService.Site site(HttpServletRequest req) {
        PortalSiteService.Site site = siteService.resolve(req);
        if (site.isBlocked()) throw BizException.notFound("页面不存在");
        if (site.isPaused()) throw BizException.of("该校服务已暂停");
        return site;
    }

    @GetMapping("/site")
    public R<Map<String, Object>> siteInfo(HttpServletRequest req) {
        PortalSiteService.Site s = siteService.resolve(req);
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("tenantId", s.getTenantId());
        m.put("schoolName", s.getSchoolName());
        m.put("logo", s.getLogo());
        m.put("brandColor", s.getBrandColor());
        m.put("contactPhone", s.getContactPhone());
        m.put("contactEmail", s.getContactEmail());
        m.put("address", s.getAddress());
        m.put("icpNo", s.getIcpNo());
        m.put("seoTitle", s.getSeoTitle());
        m.put("seoKeywords", s.getSeoKeywords());
        m.put("seoDescription", s.getSeoDescription());
        m.put("paused", s.isPaused());
        m.put("platform", s.isPlatform());
        return R.ok(m);
    }

    @GetMapping("/captcha")
    public R<Map<String, Object>> captcha(HttpServletRequest req) {
        PortalSiteService.Site s = site(req);
        CaptchaService.Captcha c = captchaService.create(leadService.captchaScope(s.getTenantId()));
        return R.ok(Map.of("captchaId", c.captchaId(), "image", c.image()));
    }

    @PostMapping("/leads")
    public R<Map<String, Object>> submitLead(@RequestBody Map<String, Object> req, HttpServletRequest request) {
        PortalSiteService.Site s = site(request);
        try {
            TenantContext.set(s.getTenantId());
            leadService.verifyCaptcha(s.getTenantId(), str(req.get("captchaId")), str(req.get("captchaCode")));
            String source = req.get("sourcePage") == null ? "/message" : str(req.get("sourcePage"));
            Map<String, Object> result = leadService.submit(str(req.get("leadName")), str(req.get("phone")),
                    req.get("leadType") == null ? "咨询" : str(req.get("leadType")), str(req.get("content")), source);
            return R.ok(result);
        } finally {
            TenantContext.clear();
        }
    }

    /** 门户直接提交意见反馈（验证码 + 60 秒限频 + 24 小时 5 条上限）。 */
    @PostMapping("/feedback")
    public R<Map<String, Object>> submitFeedback(@RequestBody Map<String, Object> req, HttpServletRequest request) {
        PortalSiteService.Site s = site(request);
        String phone = str(req.get("contactPhone"));
        if (phone == null || !phone.trim().matches("1\\d{10}")) throw BizException.of("请填写正确的 11 位手机号");
        phone = phone.trim();
        try {
            TenantContext.set(s.getTenantId());
            leadService.verifyCaptcha(s.getTenantId(), str(req.get("captchaId")), str(req.get("captchaCode")));
            String rlKey = "campus:" + s.getTenantId() + ":portal:fb:" + phone;
            Boolean first = redis.opsForValue().setIfAbsent(rlKey, "1", Duration.ofSeconds(60));
            if (first == null || !first) throw BizException.of("反馈提交过于频繁，请 60 秒后再试");
            Map<String, Object> result = feedbackService.publicSubmit(s.getTenantId(), req);
            return R.ok(result);
        } finally {
            TenantContext.clear();
        }
    }

    @GetMapping("/feedback/query")
    public R<Map<String, Object>> queryFeedback(@RequestParam String feedbackNo, @RequestParam String queryCode,
                                                @RequestParam(required = false) String phoneTail, HttpServletRequest request) {
        PortalSiteService.Site s = site(request);
        try {
            TenantContext.set(s.getTenantId());
            return R.ok(feedbackService.queryByCode(s.getTenantId(), feedbackNo.trim(), queryCode.trim(), phoneTail == null ? "" : phoneTail.trim()));
        } finally {
            TenantContext.clear();
        }
    }

    private String str(Object o) {
        return o == null ? null : String.valueOf(o);
    }
}
