package com.quantaida.campus.module.feedback.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.quantaida.campus.common.*;
import com.quantaida.campus.module.feedback.entity.AnonymousAccess;
import com.quantaida.campus.module.feedback.entity.FeedbackLog;
import com.quantaida.campus.module.feedback.entity.FeedbackOrder;
import com.quantaida.campus.module.feedback.mapper.AnonymousAccessMapper;
import com.quantaida.campus.module.feedback.mapper.FeedbackLogMapper;
import com.quantaida.campus.module.feedback.mapper.FeedbackOrderMapper;
import com.quantaida.campus.module.system.entity.SysAuditLog;
import com.quantaida.campus.module.system.entity.SysOrgUnit;
import com.quantaida.campus.module.system.entity.SysUser;
import com.quantaida.campus.module.system.mapper.SysOrgUnitMapper;
import com.quantaida.campus.module.system.mapper.SysUserMapper;
import com.quantaida.campus.module.system.service.AuditLogService;
import com.quantaida.campus.module.system.service.NotificationService;
import com.quantaida.campus.module.system.service.ParamService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.security.SecureRandom;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.*;

@Service
@RequiredArgsConstructor
public class FeedbackService {
    private static final List<String> TYPES = List.of("设施报修类意见", "食堂餐饮", "宿舍管理", "教学服务", "校园环境", "其他");
    private static final List<String> SATISFACTION = List.of("非常满意", "满意", "一般", "不满意", "很不满意");
    private final FeedbackOrderMapper mapper;
    private final FeedbackLogMapper logMapper;
    private final AnonymousAccessMapper accessMapper;
    private final SysUserMapper userMapper;
    private final SysOrgUnitMapper orgMapper;
    private final NotificationService notificationService;
    private final ParamService paramService;
    private final AuditLogService auditLogService;

    private boolean isOps(LoginUser u) {
        return List.of("学校管理员", "平台运营").contains(u.getUserType());
    }

    private void notifyOps(String node, String title, String content, String bizNo, String surname) {
        List<SysUser> admins = userMapper.selectList(new LambdaQueryWrapper<SysUser>().in(SysUser::getUserType, List.of("学校管理员", "平台运营")).eq(SysUser::getStatus, 1));
        notificationService.notify(node, title, admins.stream().map(SysUser::getId).toList(), Map.of("内容", content), bizNo);
        if (surname != null && !surname.isBlank()) {
            List<SysUser> leaders = userMapper.selectList(new LambdaQueryWrapper<SysUser>().eq(SysUser::getRealName, surname).eq(SysUser::getStatus, 1));
            notificationService.notify(node + "-leader", title, leaders.stream().map(SysUser::getId).toList(), Map.of("内容", content), bizNo + "L");
        }
    }

    public FeedbackOrder require(Long id) {
        FeedbackOrder o = mapper.selectById(id);
        if (o == null) throw BizException.notFound("反馈单不存在");
        return o;
    }

    private String genQueryCode() {
        String chars = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";
        SecureRandom r = new SecureRandom();
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < 8; i++) sb.append(chars.charAt(r.nextInt(chars.length())));
        return sb.toString();
    }

    // ==================== 提交 ====================
    @Transactional
    public Map<String, Object> submit(Map<String, Object> req) {
        LoginUser u = AuthContext.require();
        SysUser me = userMapper.selectById(u.getUserId());
        String contactName = req.get("contactName") == null ? (me == null ? u.getRealName() : me.getRealName()) : String.valueOf(req.get("contactName"));
        String contactPhone = req.get("contactPhone") == null ? (me == null ? "" : me.getPhone()) : String.valueOf(req.get("contactPhone"));
        long mine = mapper.selectCount(new LambdaQueryWrapper<FeedbackOrder>().eq(FeedbackOrder::getSubmitterId, u.getUserId()).ge(FeedbackOrder::getCreatedAt, LocalDateTime.now().minusHours(24)));
        int limit = paramService.getInt("business.feedback.dailyLimit", 5);
        if (mine >= limit) throw BizException.of("24 小时内提交反馈已达上限（" + limit + " 条）");
        return doSubmit(req, u.getUserId(), u.getRealName(), contactName, contactPhone);
    }

    /** 门户在线留言（未登录）：按租户提交，生成反馈单并进入待受理。 */
    @Transactional
    public Map<String, Object> publicSubmit(Long tenantId, Map<String, Object> req) {
        String phone = req.get("contactPhone") == null ? null : String.valueOf(req.get("contactPhone")).trim();
        if (phone == null || !phone.matches("1\\d{10}")) throw BizException.of("请填写正确的 11 位手机号");
        long recent = mapper.selectCount(new LambdaQueryWrapper<FeedbackOrder>().eq(FeedbackOrder::getContactPhone, phone).ge(FeedbackOrder::getCreatedAt, LocalDateTime.now().minusHours(24)));
        int limit = paramService.getInt("business.feedback.dailyLimit", 5);
        if (recent >= limit) throw BizException.of("24 小时内提交反馈已达上限（" + limit + " 条）");
        TenantContext.set(tenantId);
        Map<String, Object> copy = new HashMap<>(req);
        copy.put("anonymous", 0);
        copy.putIfAbsent("feedbackType", "其他");
        copy.put("contactPhone", phone);
        copy.putIfAbsent("contactName", "门户访客");
        return doSubmit(copy, null, req.get("contactName") == null ? "门户访客" : String.valueOf(req.get("contactName")), String.valueOf(copy.get("contactName")), phone);
    }

    private Map<String, Object> doSubmit(Map<String, Object> req, Long submitterId, String submitterName, String contactName, String contactPhone) {
        String type = str(req.get("feedbackType"));
        if (type == null || !TYPES.contains(type)) throw BizException.of("请选择反馈类型");
        String content = str(req.get("content"));
        if (content == null || content.trim().length() < 5) throw BizException.of("反馈内容至少填写 5 个字");
        if (content.length() > 1000) throw BizException.of("反馈内容不能超过 1000 字");
        boolean anonymous = Boolean.TRUE.equals(req.get("anonymous")) || Integer.valueOf(1).equals(iv(req.get("anonymous")));
        if (!anonymous && (contactPhone == null || contactPhone.isBlank())) throw BizException.of("非匿名反馈必须填写联系方式");
        String phone = contactPhone == null ? "" : contactPhone.trim();
        String photos = json(req.get("photos"));
        if (req.get("photos") instanceof Collection<?> c && c.size() > 6) throw BizException.of("照片最多上传 6 张");
        FeedbackOrder o = new FeedbackOrder();
        o.setTenantId(TenantContext.get());
        o.setFeedbackNo(BizNo.gen("FK"));
        o.setQueryCode(genQueryCode());
        o.setFeedbackType(type);
        o.setInvolvedDept(strOr(req.get("involvedDept"), "不确定"));
        o.setContent(content.trim());
        o.setPhotos(photos);
        o.setAnonymous(anonymous ? 1 : 0);
        o.setContactPhone(anonymous ? "" : phone);
        o.setContactName(anonymous ? "匿名用户" : contactName);
        o.setSubmitterId(submitterId);
        o.setSubmitterName(anonymous ? "匿名用户" : submitterName);
        o.setStatus("待受理");
        o.setOverdueFlag(0);
        o.setEscalateFlag(0);
        o.setReminded(0);
        o.setCreatedAt(LocalDateTime.now());
        o.setUpdatedAt(LocalDateTime.now());
        o.setDeleted(0);
        mapper.insert(o);
        addLog(o.getId(), anonymous ? "匿名提交反馈" : "提交反馈", null, "待受理", submitterId, anonymous ? "匿名用户" : submitterName, "提交" + type + "反馈");
        notifyOps("feedback-submitted", "意见反馈待受理", "反馈单 " + o.getFeedbackNo() + "（" + type + "）待受理", o.getFeedbackNo(), "校长");
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("id", o.getId());
        out.put("feedbackNo", o.getFeedbackNo());
        out.put("queryCode", o.getQueryCode());
        out.put("message", "反馈已提交，请妥善保存查询码 " + o.getQueryCode());
        return out;
    }

    /** 凭查询码查询进度（门户使用，需校验手机号后四位）。 */
    public Map<String, Object> queryByCode(Long tenantId, String feedbackNo, String queryCode, String phoneTail) {
        TenantContext.set(tenantId);
        FeedbackOrder o = mapper.selectOne(new LambdaQueryWrapper<FeedbackOrder>().eq(FeedbackOrder::getFeedbackNo, feedbackNo).eq(FeedbackOrder::getQueryCode, queryCode).last("LIMIT 1"));
        if (o == null) throw BizException.of("反馈单号或查询码不正确");
        String phone = o.getContactPhone();
        if (phone != null && phone.length() >= 4) {
            String tail = phone.substring(phone.length() - 4);
            if (phoneTail == null || !tail.equals(phoneTail.trim())) throw BizException.of("手机号后四位不正确");
        }
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("feedbackNo", o.getFeedbackNo());
        m.put("feedbackType", o.getFeedbackType());
        m.put("content", o.getContent());
        m.put("status", o.getStatus());
        m.put("replyContent", o.getReplyContent());
        m.put("replyTime", o.getReplyTime());
        m.put("createdAt", o.getCreatedAt());
        List<Map<String, Object>> logs = new ArrayList<>();
        for (FeedbackLog l : logMapper.selectList(new LambdaQueryWrapper<FeedbackLog>().eq(FeedbackLog::getFeedbackId, o.getId()).orderByAsc(FeedbackLog::getId))) {
            Map<String, Object> lm = new LinkedHashMap<>();
            lm.put("action", l.getAction());
            lm.put("toStatus", l.getToStatus());
            lm.put("content", l.getAction().contains("回复") ? l.getContent() : null);
            lm.put("createdAt", l.getCreatedAt());
            logs.add(lm);
        }
        m.put("logs", logs);
        return m;
    }

    // ==================== 受理 / 转办 / 回复 / 回访 / 关闭 ====================
    @Transactional
    public void accept(Long id, Map<String, Object> req) {
        requireOpsPerm();
        FeedbackOrder o = require(id);
        if (!"待受理".equals(o.getStatus())) throw BizException.of("反馈单当前状态为「" + o.getStatus() + "」，不能受理");
        LoginUser u = AuthContext.require();
        if (req != null && req.get("assigneeId") != null && !String.valueOf(req.get("assigneeId")).isBlank()) {
            SysUser a = userMapper.selectById(Long.valueOf(String.valueOf(req.get("assigneeId"))));
            if (a == null) throw BizException.of("受理人不存在");
            o.setAccepterId(a.getId());
            o.setAccepterName(a.getRealName());
        } else {
            o.setAccepterId(u.getUserId());
            o.setAccepterName(u.getRealName());
        }
        o.setAcceptTime(LocalDateTime.now());
        o.setStatus("处理中");
        o.setUpdatedAt(LocalDateTime.now());
        mapper.updateById(o);
        addLog(o.getId(), "受理", "待受理", "处理中", u.getUserId(), u.getRealName(), "受理人：" + o.getAccepterName());
        if (o.getSubmitterId() != null) {
            notificationService.notify("feedback-accepted", "反馈已受理", List.of(o.getSubmitterId()), Map.of("单号", o.getFeedbackNo()), o.getFeedbackNo() + "ACC");
        }
    }

    @Transactional
    public void close(Long id, Map<String, Object> req) {
        requireOpsPerm();
        FeedbackOrder o = require(id);
        if (!"待受理".equals(o.getStatus())) throw BizException.of("仅待受理的反馈可以关闭");
        String reason = req == null || req.get("reason") == null ? null : String.valueOf(req.get("reason"));
        if (reason == null || reason.isBlank()) throw BizException.of("请填写关闭原因（重复 / 无效 / 涉法转办）");
        LoginUser u = AuthContext.require();
        o.setStatus("已关闭");
        o.setCloseReason(reason);
        o.setUpdatedAt(LocalDateTime.now());
        mapper.updateById(o);
        addLog(o.getId(), "关闭", "待受理", "已关闭", u.getUserId(), u.getRealName(), "关闭原因：" + reason);
        if (o.getSubmitterId() != null) {
            notificationService.notify("feedback-closed", "反馈已关闭", List.of(o.getSubmitterId()), Map.of("单号", o.getFeedbackNo(), "原因", reason), o.getFeedbackNo() + "CLOSE");
        }
    }

    @Transactional
    public void transfer(Long id, Map<String, Object> req) {
        requireOpsPerm();
        FeedbackOrder o = require(id);
        if (!"处理中".equals(o.getStatus())) throw BizException.of("仅处理中的反馈可以转办");
        String dept = req == null || req.get("assignDept") == null ? null : String.valueOf(req.get("assignDept"));
        if (dept == null || dept.isBlank()) throw BizException.of("请选择承办部门");
        LocalDateTime deadline = req.get("assignDeadline") == null || String.valueOf(req.get("assignDeadline")).isBlank() ? LocalDateTime.now().plusHours(48) : LocalDateTime.parse(String.valueOf(req.get("assignDeadline")).replace(' ', 'T'));
        LoginUser u = AuthContext.require();
        SysOrgUnit deptUnit = orgMapper.selectOne(new LambdaQueryWrapper<SysOrgUnit>().eq(SysOrgUnit::getOrgName, dept).last("LIMIT 1"));
        o.setAssignDept(dept);
        o.setAssignDeptId(deptUnit == null ? null : deptUnit.getId());
        o.setAssignDeadline(deadline);
        o.setUpdatedAt(LocalDateTime.now());
        mapper.updateById(o);
        addLog(o.getId(), "转办", "处理中", "处理中", u.getUserId(), u.getRealName(), "转办至 " + dept + "，办理时限 " + deadline);
        if ("不确定".equals(dept) || dept.isBlank()) {
            notifyOps("feedback-transferred", "反馈待承办", "反馈单 " + o.getFeedbackNo() + " 等待承办部门回复", o.getFeedbackNo() + "TR" + System.currentTimeMillis(), null);
        } else {
            List<SysUser> deptUsers = userMapper.selectList(new LambdaQueryWrapper<SysUser>().eq(SysUser::getOrgId, deptUnit == null ? -1L : deptUnit.getId()).eq(SysUser::getStatus, 1));
            notificationService.notify("feedback-transferred", "反馈待承办", deptUsers.stream().map(SysUser::getId).toList(),
                    Map.of("单号", o.getFeedbackNo(), "部门", dept), o.getFeedbackNo() + "TR" + System.currentTimeMillis());
        }
    }

    @Transactional
    public Map<String, Object> batchTransfer(Map<String, Object> req) {
        requireOpsPerm();
        Object idsObj = req.get("ids");
        if (!(idsObj instanceof Collection<?> ids) || ids.isEmpty()) throw BizException.of("请选择要转办的反馈单");
        int ok = 0, fail = 0;
        List<String> failures = new ArrayList<>();
        for (Object idObj : ids) {
            try {
                transfer(Long.valueOf(String.valueOf(idObj)), req);
                ok++;
            } catch (BizException e) {
                fail++;
                failures.add(idObj + "：" + e.getMessage());
            }
        }
        return Map.of("success", ok, "failed", fail, "failures", failures);
    }

    @Transactional
    public void reply(Long id, Map<String, Object> req) {
        FeedbackOrder o = require(id);
        LoginUser u = AuthContext.require();
        if (!isOps(u) && !Objects.equals(o.getAccepterId(), u.getUserId())) {
            // 承办部门人员：本部门（orgId 匹配）且有平台运营角色可回复
            boolean deptUser = o.getAssignDeptId() != null && Objects.equals(o.getAssignDeptId(), u.getOrgId()) && u.getRoleNames().contains("平台运营");
            if (!deptUser) throw BizException.forbidden("仅受理人或承办部门可以回复");
        }
        if (!"处理中".equals(o.getStatus())) throw BizException.of("反馈单当前状态为「" + o.getStatus() + "」，不能回复");
        String content = req == null || req.get("replyContent") == null ? null : String.valueOf(req.get("replyContent")).trim();
        if (content == null || content.isEmpty()) throw BizException.of("请填写回复内容，说明处理结果");
        o.setReplyContent(content);
        o.setReplyTime(LocalDateTime.now());
        o.setReplyBy(u.getRealName());
        o.setStatus("已回复");
        o.setUpdatedAt(LocalDateTime.now());
        mapper.updateById(o);
        addLog(o.getId(), "回复", "处理中", "已回复", u.getUserId(), u.getRealName(), content);
        if (o.getSubmitterId() != null) {
            notificationService.notify("feedback-replied", "反馈已回复", List.of(o.getSubmitterId()), Map.of("单号", o.getFeedbackNo(), "回复", content), o.getFeedbackNo() + "REPLY");
        }
    }

    @Transactional
    public void revisit(Long id, Map<String, Object> req) {
        requireOpsPerm();
        FeedbackOrder o = require(id);
        if (!"已回复".equals(o.getStatus())) throw BizException.of("仅已回复的反馈可以回访");
        String satisfaction = req == null || req.get("satisfaction") == null ? null : String.valueOf(req.get("satisfaction"));
        if (satisfaction == null || !SATISFACTION.contains(satisfaction)) throw BizException.of("请选择满意度（非常满意、满意、一般、不满意、很不满意）");
        LoginUser u = AuthContext.require();
        o.setRevisitSatisfaction(satisfaction);
        o.setRevisitContent(req.get("content") == null ? null : String.valueOf(req.get("content")));
        o.setRevisitTime(LocalDateTime.now());
        o.setRevisitBy(u.getRealName());
        o.setStatus("已回访");
        o.setUpdatedAt(LocalDateTime.now());
        mapper.updateById(o);
        addLog(o.getId(), "回访", "已回复", "已回访", u.getUserId(), u.getRealName(), "满意度：" + satisfaction + (o.getRevisitContent() == null ? "" : "，意见：" + o.getRevisitContent()));
    }

    private void requireOpsPerm() {
        LoginUser u = AuthContext.require();
        if (!isOps(u)) throw BizException.forbidden("仅平台运营可以执行该操作");
    }

    // ==================== 匿名调取身份双确认 ====================
    @Transactional
    public Map<String, Object> applyAnonymous(Long id, Map<String, Object> req) {
        LoginUser u = AuthContext.require();
        if (!isOps(u)) throw BizException.forbidden("仅平台运营可以发起匿名身份调取申请");
        FeedbackOrder o = require(id);
        if (o.getAnonymous() == null || o.getAnonymous() != 1) throw BizException.of("该反馈不是匿名反馈");
        if (accessMapper.selectCount(new LambdaQueryWrapper<AnonymousAccess>().eq(AnonymousAccess::getFeedbackId, id).in(AnonymousAccess::getStatus, List.of("待平台确认", "待学校确认", "已批准"))) > 0) {
            throw BizException.of("该反馈已有进行中的调取申请");
        }
        String reason = req == null || req.get("reason") == null ? null : String.valueOf(req.get("reason"));
        if (reason == null || reason.isBlank()) throw BizException.of("请填写调取匿名身份的理由");
        AnonymousAccess a = new AnonymousAccess();
        a.setTenantId(TenantContext.get());
        a.setFeedbackId(id);
        a.setApplicantId(u.getUserId());
        a.setApplicantName(u.getRealName());
        a.setReason(reason);
        a.setStatus("待平台确认");
        a.setCreatedAt(LocalDateTime.now());
        a.setUpdatedAt(LocalDateTime.now());
        accessMapper.insert(a);
        return Map.of("id", a.getId(), "status", a.getStatus(), "message", "已提交调取申请，需平台超管与学校管理员双确认");
    }

    @Transactional
    public Map<String, Object> schoolApprove(Long accessId, Map<String, Object> req) {
        AnonymousAccess a = accessMapper.selectById(accessId);
        if (a == null) throw BizException.notFound("调取申请不存在");
        LoginUser u = AuthContext.require();
        if (!"学校管理员".equals(u.getUserType())) throw BizException.forbidden("仅学校管理员可以确认");
        if ("已批准".equals(a.getStatus())) return Map.of("status", a.getStatus(), "message", "该申请已批准");
        if (!List.of("待平台确认", "待学校确认").contains(a.getStatus())) throw BizException.of("该申请已结束（" + a.getStatus() + "）");
        boolean pass = req == null || !Boolean.FALSE.equals(req.get("pass"));
        if (!pass) {
            a.setStatus("已拒绝");
            a.setUpdatedAt(LocalDateTime.now());
            accessMapper.updateById(a);
            return Map.of("status", a.getStatus(), "message", "已拒绝调取");
        }
        if (a.getSchoolApproverId() != null) throw BizException.of("学校管理员已确认，无需重复操作");
        a.setSchoolApproverId(u.getUserId());
        a.setSchoolApproveTime(LocalDateTime.now());
        a.setStatus(a.getPlatformApproverId() != null ? "已批准" : "待平台确认");
        a.setUpdatedAt(LocalDateTime.now());
        accessMapper.updateById(a);
        audit("匿名调取-学校确认", a, u);
        return Map.of("status", a.getStatus(), "message", "已批准".equals(a.getStatus()) ? "双确认完成，可查看提交人身份" : "已确认，等待平台超管确认");
    }

    /** 平台超管确认（由平台端接口调用，tenantId 为目标学校）。 */
    @Transactional
    public Map<String, Object> platformApprove(Long tenantId, Long accessId, Map<String, Object> req) {
        TenantContext.set(tenantId);
        AnonymousAccess a = accessMapper.selectById(accessId);
        if (a == null) throw BizException.notFound("调取申请不存在");
        LoginUser u = AuthContext.require();
        if (!u.isPlatform() || !u.getRoleNames().contains("平台超管")) throw BizException.forbidden("仅平台超管可以确认");
        if ("已批准".equals(a.getStatus())) return Map.of("status", a.getStatus(), "message", "该申请已批准");
        if (!List.of("待平台确认", "待学校确认").contains(a.getStatus())) throw BizException.of("该申请已结束（" + a.getStatus() + "）");
        boolean pass = req == null || !Boolean.FALSE.equals(req.get("pass"));
        if (!pass) {
            a.setStatus("已拒绝");
            a.setUpdatedAt(LocalDateTime.now());
            accessMapper.updateById(a);
            return Map.of("status", a.getStatus(), "message", "已拒绝调取");
        }
        if (a.getPlatformApproverId() != null) throw BizException.of("平台超管已确认，无需重复操作");
        a.setPlatformApproverId(u.getUserId());
        a.setPlatformApproveTime(LocalDateTime.now());
        a.setStatus(a.getSchoolApproverId() != null ? "已批准" : "待学校确认");
        a.setUpdatedAt(LocalDateTime.now());
        accessMapper.updateById(a);
        audit("匿名调取-平台超管确认", a, u);
        return Map.of("status", a.getStatus(), "message", "已批准".equals(a.getStatus()) ? "双确认完成" : "已确认，等待学校管理员确认");
    }

    private void audit(String action, AnonymousAccess a, LoginUser u) {
        SysAuditLog log = new SysAuditLog();
        log.setTenantId(a.getTenantId());
        log.setOperatorId(u.getUserId());
        log.setOperatorName(u.getUsername());
        log.setModule("意见反馈");
        log.setAction(action);
        log.setTarget("feedbackId=" + a.getFeedbackId() + ", accessId=" + a.getId());
        log.setResult("成功");
        auditLogService.save(log);
    }

    // ==================== 列表 / 详情 / 导出 ====================
    public PageResult<Map<String, Object>> list(String keyword, String feedbackType, String involvedDept, String status, Integer overdue, Boolean mine, Boolean myDept, int page, int size) {
        LoginUser u = AuthContext.require();
        LambdaQueryWrapper<FeedbackOrder> w = new LambdaQueryWrapper<>();
        if (Boolean.TRUE.equals(mine)) {
            w.eq(FeedbackOrder::getSubmitterId, u.getUserId());
        } else if (Boolean.TRUE.equals(myDept) || (!isOps(u) && !"学校管理员".equals(u.getUserType()) && !"学校领导".equals(u.getUserType()))) {
            if (u.getOrgId() != null) w.eq(FeedbackOrder::getAssignDeptId, u.getOrgId());
            else w.eq(FeedbackOrder::getSubmitterId, u.getUserId());
        }
        w.and(keyword != null && !keyword.isBlank(), q -> q.like(FeedbackOrder::getFeedbackNo, keyword).or().like(FeedbackOrder::getContent, keyword))
                .eq(feedbackType != null && !feedbackType.isBlank(), FeedbackOrder::getFeedbackType, feedbackType)
                .eq(involvedDept != null && !involvedDept.isBlank(), FeedbackOrder::getInvolvedDept, involvedDept)
                .eq(status != null && !status.isBlank(), FeedbackOrder::getStatus, status)
                .eq(overdue != null && overdue == 1, FeedbackOrder::getOverdueFlag, 1)
                .orderByDesc(FeedbackOrder::getId);
        Page<FeedbackOrder> p = mapper.selectPage(new Page<>(Math.max(page, 1), Math.min(Math.max(size, 1), 100)), w);
        List<Map<String, Object>> rows = new ArrayList<>();
        for (FeedbackOrder o : p.getRecords()) rows.add(toRow(o, false));
        return PageResult.of(rows, p.getTotal(), p.getCurrent(), p.getSize());
    }

    public Map<String, Object> detail(Long id) {
        FeedbackOrder o = require(id);
        LoginUser u = AuthContext.require();
        boolean ops = isOps(u) || "学校管理员".equals(u.getUserType()) || "学校领导".equals(u.getUserType());
        boolean owner = Objects.equals(o.getSubmitterId(), u.getUserId());
        boolean dept = o.getAssignDeptId() != null && Objects.equals(o.getAssignDeptId(), u.getOrgId());
        if (!ops && !owner && !dept) throw BizException.forbidden("无权查看该反馈单");
        Map<String, Object> m = toRow(o, true);
        boolean approved = o.getAnonymous() != null && o.getAnonymous() == 1 && accessMapper.selectCount(new LambdaQueryWrapper<AnonymousAccess>()
                .eq(AnonymousAccess::getFeedbackId, id).eq(AnonymousAccess::getStatus, "已批准")) > 0;
        if (o.getAnonymous() != null && o.getAnonymous() == 1 && !approved) {
            m.put("anonymousNotice", "匿名反馈（身份仅审计可查）");
        }
        List<FeedbackLog> logs = logMapper.selectList(new LambdaQueryWrapper<FeedbackLog>().eq(FeedbackLog::getFeedbackId, id).orderByAsc(FeedbackLog::getId));
        List<Map<String, Object>> logRows = new ArrayList<>();
        for (FeedbackLog l : logs) {
            Map<String, Object> lm = new LinkedHashMap<>();
            lm.put("id", l.getId());
            lm.put("action", l.getAction());
            lm.put("fromStatus", l.getFromStatus());
            lm.put("toStatus", l.getToStatus());
            lm.put("operatorName", l.getAction().contains("提交") || l.getAction().contains("匿名") ? "提交人" : l.getOperatorName());
            lm.put("content", l.getAction().contains("提交") || l.getAction().contains("匿名") ? "" : l.getContent());
            lm.put("createdAt", l.getCreatedAt());
            logRows.add(lm);
        }
        m.put("logs", logRows);
        List<AnonymousAccess> access = accessMapper.selectList(new LambdaQueryWrapper<AnonymousAccess>().eq(AnonymousAccess::getFeedbackId, id).orderByDesc(AnonymousAccess::getId));
        m.put("anonymousAccess", access);
        return m;
    }

    private Map<String, Object> toRow(FeedbackOrder o, boolean detail) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", o.getId());
        m.put("feedbackNo", o.getFeedbackNo());
        m.put("feedbackType", o.getFeedbackType());
        m.put("involvedDept", o.getInvolvedDept());
        m.put("content", o.getContent());
        m.put("photos", o.getPhotos());
        m.put("anonymous", o.getAnonymous());
        m.put("contactName", o.getAnonymous() != null && o.getAnonymous() == 1 ? "匿名用户" : o.getContactName());
        m.put("contactPhone", o.getAnonymous() != null && o.getAnonymous() == 1 ? "" : MaskUtils.maskPhone(o.getContactPhone()));
        m.put("submitterId", o.getAnonymous() != null && o.getAnonymous() == 1 ? null : o.getSubmitterId());
        m.put("submitterName", o.getAnonymous() != null && o.getAnonymous() == 1 ? "匿名用户" : MaskUtils.maskName(o.getSubmitterName()));
        m.put("status", o.getStatus());
        m.put("accepterName", o.getAccepterName());
        m.put("acceptTime", o.getAcceptTime());
        m.put("assignDept", o.getAssignDept());
        m.put("assignDeadline", o.getAssignDeadline());
        m.put("replyContent", o.getReplyContent());
        m.put("replyTime", o.getReplyTime());
        m.put("replyBy", o.getReplyBy());
        m.put("revisitSatisfaction", o.getRevisitSatisfaction());
        m.put("revisitContent", o.getRevisitContent());
        m.put("revisitTime", o.getRevisitTime());
        m.put("revisitBy", o.getRevisitBy());
        m.put("closeReason", o.getCloseReason());
        m.put("overdueFlag", o.getOverdueFlag());
        m.put("escalateFlag", o.getEscalateFlag());
        m.put("createdAt", o.getCreatedAt());
        m.put("updatedAt", o.getUpdatedAt());
        return m;
    }

    public List<FeedbackOrder> exportList(String feedbackType, String status, String startDate, String endDate) {
        LoginUser u = AuthContext.require();
        if (!isOps(u) && !"学校领导".equals(u.getUserType())) throw BizException.forbidden("无权导出反馈台账");
        return mapper.selectList(new LambdaQueryWrapper<FeedbackOrder>()
                .eq(feedbackType != null && !feedbackType.isBlank(), FeedbackOrder::getFeedbackType, feedbackType)
                .eq(status != null && !status.isBlank(), FeedbackOrder::getStatus, status)
                .ge(startDate != null && !startDate.isBlank(), FeedbackOrder::getCreatedAt, startDate == null ? null : startDate + " 00:00:00")
                .le(endDate != null && !endDate.isBlank(), FeedbackOrder::getCreatedAt, endDate == null ? null : endDate + " 23:59:59")
                .orderByDesc(FeedbackOrder::getId).last("LIMIT 5001"));
    }

    private void addLog(Long feedbackId, String action, String from, String to, Long operatorId, String operatorName, String content) {
        FeedbackLog l = new FeedbackLog();
        l.setTenantId(TenantContext.get());
        l.setFeedbackId(feedbackId);
        l.setAction(action);
        l.setFromStatus(from);
        l.setToStatus(to);
        l.setOperatorId(operatorId == null ? 0L : operatorId);
        l.setOperatorName(operatorName);
        l.setContent(content);
        l.setCreatedAt(LocalDateTime.now());
        logMapper.insert(l);
    }

    // ==================== 定时任务：超时提醒与升级 ====================
    @Transactional
    public Map<String, Integer> processTimeouts() {
        int overdue = 0, escalated = 0, reminders = 0;
        LocalDateTime now = LocalDateTime.now();
        int acceptHours = paramService.getInt("business.feedback.acceptHours", 24);
        int replyHours = paramService.getInt("business.feedback.replyHours", 48);
        int revisitDays = paramService.getInt("business.feedback.revisitDays", 7);
        for (FeedbackOrder o : mapper.selectList(new LambdaQueryWrapper<FeedbackOrder>().in(FeedbackOrder::getStatus, List.of("待受理", "处理中", "已回复")))) {
            boolean flag = false;
            if ("待受理".equals(o.getStatus()) && o.getCreatedAt() != null && o.getCreatedAt().plusHours(acceptHours).isBefore(now)) {
                flag = true;
                if (o.getReminded() == null || o.getReminded() == 0) {
                    notifyOps("feedback-accept-timeout", "反馈超时未受理", "反馈单 " + o.getFeedbackNo() + " 超过 " + acceptHours + " 小时未受理", o.getFeedbackNo() + "TO-ACC", null);
                    o.setReminded(1);
                    reminders++;
                }
            }
            if ("处理中".equals(o.getStatus()) && o.getAcceptTime() != null && o.getAcceptTime().plusHours(replyHours).isBefore(now)) {
                flag = true;
                if (o.getEscalateFlag() == null || o.getEscalateFlag() == 0) {
                    o.setEscalateFlag(1);
                    escalated++;
                    notifyOps("feedback-reply-escalated", "反馈超时升级", "反馈单 " + o.getFeedbackNo() + " 超过 " + replyHours + " 小时未回复，已升级至主管部门", o.getFeedbackNo() + "ESC", "校长");
                }
            }
            if ("已回复".equals(o.getStatus()) && o.getReplyTime() != null && o.getReplyTime().plusDays(revisitDays).isBefore(now)) flag = true;
            if (flag && (o.getOverdueFlag() == null || o.getOverdueFlag() == 0)) {
                o.setOverdueFlag(1);
                o.setUpdatedAt(now);
                mapper.updateById(o);
                overdue++;
            }
        }
        return Map.of("overdue", overdue, "escalated", escalated, "reminders", reminders);
    }

    private String str(Object o) {
        return o == null ? null : String.valueOf(o);
    }

    private String strOr(Object o, String def) {
        if (o == null) return def;
        String s = String.valueOf(o);
        return s.isBlank() ? def : s;
    }

    private Integer iv(Object o) {
        if (o == null || String.valueOf(o).isBlank()) return null;
        if (o instanceof Boolean b) return b ? 1 : 0;
        try {
            return Integer.valueOf(String.valueOf(o));
        } catch (Exception e) {
            return null;
        }
    }

    private String json(Object o) {
        if (o == null) return null;
        if (o instanceof String s) return s;
        try {
            return new com.fasterxml.jackson.databind.ObjectMapper().writeValueAsString(o);
        } catch (Exception e) {
            return String.valueOf(o);
        }
    }
}
