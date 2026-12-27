package com.quantaida.campus.module.portal.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.quantaida.campus.common.BizException;
import com.quantaida.campus.common.MaskUtils;
import com.quantaida.campus.common.TenantContext;
import com.quantaida.campus.framework.security.CaptchaService;
import com.quantaida.campus.module.feedback.service.FeedbackService;
import com.quantaida.campus.module.portal.entity.CmsLead;
import com.quantaida.campus.module.portal.mapper.CmsLeadMapper;
import com.quantaida.campus.module.system.entity.SysUser;
import com.quantaida.campus.module.system.mapper.SysUserMapper;
import com.quantaida.campus.module.system.service.NotificationService;
import lombok.RequiredArgsConstructor;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 门户在线留言 / 线索：验证码 + 60 秒限频 + 生成线索并同步进意见反馈单 + 通知负责人。
 */
@Service
@RequiredArgsConstructor
public class PortalLeadService {
    public static final String CAPTCHA_SCOPE_PREFIX = "portal-";
    private static final List<String> LEAD_TYPES = List.of("咨询", "建议", "投诉", "报修", "表扬", "其他");

    private final CmsLeadMapper leadMapper;
    private final FeedbackService feedbackService;
    private final NotificationService notificationService;
    private final SysUserMapper userMapper;
    private final CaptchaService captchaService;
    private final StringRedisTemplate redis;

    public String captchaScope(Long tenantId) {
        return CAPTCHA_SCOPE_PREFIX + (tenantId == null ? 0L : tenantId);
    }

    public void verifyCaptcha(Long tenantId, String captchaId, String captchaCode) {
        if (!captchaService.verify(captchaScope(tenantId), captchaId, captchaCode)) {
            throw BizException.of("图形验证码错误或已过期，请刷新后重试");
        }
    }

    /** 同手机号 60 秒 1 次；超限抛出业务提示。 */
    public void checkRate(String phone) {
        String key = "campus:" + TenantContext.get() + ":portal:lead:" + phone;
        Boolean ok = redis.opsForValue().setIfAbsent(key, String.valueOf(System.currentTimeMillis()), Duration.ofSeconds(60));
        if (ok == null || !ok) {
            throw BizException.of("留言提交过于频繁，请 60 秒后再试");
        }
    }

    public Map<String, Object> submit(String leadName, String phone, String leadType, String content, String sourcePage) {
        String name = leadName == null ? "" : leadName.trim();
        String mobile = phone == null ? "" : phone.trim();
        String type = leadType == null || leadType.isBlank() ? "咨询" : leadType.trim();
        String body = content == null ? "" : content.trim();
        if (name.isBlank()) throw BizException.of("请填写姓名");
        if (name.length() > 32) throw BizException.of("姓名不能超过 32 个字");
        if (!mobile.matches("1\\d{10}")) throw BizException.of("请填写正确的 11 位手机号");
        if (!LEAD_TYPES.contains(type)) throw BizException.of("请选择留言类型");
        if (body.length() < 5) throw BizException.of("留言内容至少填写 5 个字");
        if (body.length() > 1000) throw BizException.of("留言内容不能超过 1000 个字");
        checkRate(mobile);

        Long tenantId = TenantContext.get();
        LocalDateTime now = LocalDateTime.now();
        CmsLead lead = new CmsLead();
        lead.setTenantId(tenantId);
        lead.setLeadName(name);
        lead.setPhone(mobile);
        lead.setLeadType(type);
        lead.setContent(body);
        lead.setSourcePage(sourcePage == null ? "" : sourcePage);
        lead.setStatus("待跟进");
        lead.setHandlerName("");
        lead.setHandleRemark("");
        lead.setCreatedAt(now);
        lead.setUpdatedAt(now);
        lead.setDeleted(0);
        leadMapper.insert(lead);

        // 同步进入意见反馈单（24 小时同手机号上限以反馈模块为准，超出时仅保留线索）
        String feedbackNo = "";
        String queryCode = "";
        try {
            Map<String, Object> fb = new LinkedHashMap<>();
            fb.put("feedbackType", "报修".equals(type) ? "设施报修类意见" : ("建议".equals(type) || "表扬".equals(type) ? "其他" : "其他"));
            fb.put("contactName", name);
            fb.put("contactPhone", mobile);
            fb.put("content", "【门户留言·" + type + "】" + body);
            fb.put("involvedDept", "不确定");
            fb.put("anonymous", 0);
            Map<String, Object> result = feedbackService.publicSubmit(tenantId, fb);
            if (result != null) {
                Object fid = result.get("id") != null ? result.get("id") : result.get("feedbackId");
                if (fid != null) lead.setFeedbackId(Long.valueOf(String.valueOf(fid)));
                feedbackNo = String.valueOf(result.getOrDefault("feedbackNo", ""));
                queryCode = String.valueOf(result.getOrDefault("queryCode", ""));
            }
        } catch (BizException e) {
            // 线索已落库，不阻断提交
        }
        if (lead.getFeedbackId() != null) {
            lead.setUpdatedAt(LocalDateTime.now());
            leadMapper.updateById(lead);
        }

        // 站内信通知负责人（学校管理员 / 平台运营）
        try {
            List<SysUser> handlers = userMapper.selectList(new LambdaQueryWrapper<SysUser>()
                    .in(SysUser::getUserType, List.of("学校管理员", "平台运营")).eq(SysUser::getStatus, 1));
            List<Long> receiverIds = handlers.stream().map(SysUser::getId).toList();
            if (!receiverIds.isEmpty()) {
                notificationService.notify("portal-lead", "门户新留言", receiverIds,
                        Map.of("姓名", MaskUtils.maskName(name), "类型", type, "内容", body.length() > 60 ? body.substring(0, 60) + "…" : body),
                        "LEAD" + lead.getId());
            }
        } catch (Exception ignored) {
        }

        Map<String, Object> out = new LinkedHashMap<>();
        out.put("leadId", lead.getId());
        out.put("feedbackNo", feedbackNo);
        out.put("queryCode", queryCode);
        out.put("message", "留言已提交，我们会尽快与您联系");
        return out;
    }
}
