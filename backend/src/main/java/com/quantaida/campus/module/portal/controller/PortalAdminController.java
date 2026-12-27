package com.quantaida.campus.module.portal.controller;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.quantaida.campus.common.*;
import com.quantaida.campus.framework.audit.Audit;
import com.quantaida.campus.module.feedback.service.FeedbackService;
import com.quantaida.campus.module.portal.entity.*;
import com.quantaida.campus.module.portal.mapper.*;
import com.quantaida.campus.module.portal.service.PortalSiteService;
import com.quantaida.campus.module.portal.service.PortalXssCleaner;
import com.quantaida.campus.module.system.entity.SysAuditLog;
import com.quantaida.campus.module.system.mapper.SysAuditLogMapper;
import com.quantaida.campus.module.system.mapper.SysUserMapper;
import com.quantaida.campus.module.system.entity.SysUser;
import com.quantaida.campus.module.system.service.ExportService;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 门户管理（CMS）：栏目、内容、单页、轮播、SEO、留言线索、缓存刷新。
 */
@RestController
@RequestMapping("/api/tenant/cms")
@RequiredArgsConstructor
public class PortalAdminController {
    private final CmsCategoryMapper categoryMapper;
    private final CmsContentMapper contentMapper;
    private final CmsContentVersionMapper versionMapper;
    private final CmsSinglePageMapper singlePageMapper;
    private final CmsBannerMapper bannerMapper;
    private final CmsSeoMapper seoMapper;
    private final CmsLeadMapper leadMapper;
    private final PortalSiteService portalSiteService;
    private final FeedbackService feedbackService;
    private final ExportService exportService;
    private final SysUserMapper userMapper;
    private final SysAuditLogMapper auditLogMapper;

    private static final List<String> CONTENT_STATUS = List.of("草稿", "待审核", "已发布", "已下线", "定时发布", "已驳回");
    private static final List<String> LEAD_STATUS = List.of("待跟进", "已联系", "已转化", "无效");
    private static final List<String> TEMPLATES = List.of("列表", "单页", "案例", "相册");
    private static final List<String> POSITIONS = List.of("首页首屏", "首页中部", "侧栏");
    private static final List<String> LINK_TYPES = List.of("站内页面", "栏目", "内容", "外链", "小程序页", "无跳转");
    private static final Pattern ANALYTICS_SAFE = Pattern.compile(
            "(?is)<script\\s+(?:async\\s+)?(?:defer\\s+)?src=\"https://(?:hm\\.baidu\\.com|sdk\\.51\\.la|www\\.googletagmanager\\.com|analytics\\.umami\\.is|plausible\\.io)/[^\"<>\\s]*\"[^>]*>\\s*</script>");

    private String str(Object o) {
        return o == null ? null : String.valueOf(o);
    }

    private String strOr(Object o, String def) {
        String s = str(o);
        return s == null || s.isBlank() ? def : s.trim();
    }

    private Long lng(Object o) {
        if (o == null || String.valueOf(o).isBlank()) return null;
        try {
            return Long.valueOf(String.valueOf(o));
        } catch (Exception e) {
            throw BizException.of("数字格式不正确");
        }
    }

    private int intOf(Object o, int def) {
        if (o == null || String.valueOf(o).isBlank()) return def;
        try {
            return Integer.parseInt(String.valueOf(o));
        } catch (Exception e) {
            return def;
        }
    }

    private LocalDateTime dt(Object o) {
        String s = str(o);
        if (s == null || s.isBlank()) return null;
        s = s.trim().replace('T', ' ');
        if (s.length() == 16) s = s + ":00";
        try {
            return LocalDateTime.parse(s, DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss"));
        } catch (Exception e) {
            try {
                return LocalDateTime.parse(s.substring(0, Math.min(19, s.length())) + (s.length() < 19 ? ":00".substring(0, 19 - s.length()) : ""));
            } catch (Exception ex) {
                throw BizException.of("时间格式应为 yyyy-MM-dd HH:mm:ss");
            }
        }
    }

    private void audit(String action, String target, String detail) {
        LoginUser u = AuthContext.get();
        if (u == null) return;
        SysAuditLog log = new SysAuditLog();
        log.setTenantId(TenantContext.get());
        log.setOperatorId(u.getUserId());
        log.setOperatorName(u.getRealName() == null ? u.getUsername() : u.getRealName());
        log.setModule("门户管理");
        log.setAction(action);
        log.setTarget(target);
        log.setAfterValue(detail);
        log.setResult("成功");
        log.setIp("");
        log.setCreatedAt(LocalDateTime.now());
        auditLogMapper.insert(log);
    }

    private List<Long> ids(Object o) {
        List<Long> out = new ArrayList<>();
        if (o instanceof Collection<?> c) {
            for (Object x : c) {
                if (x != null && !String.valueOf(x).isBlank()) out.add(Long.valueOf(String.valueOf(x)));
            }
        }
        return out;
    }

    // ==================== 栏目管理 ====================
    @GetMapping("/categories")
    public R<List<Map<String, Object>>> categories() {
        Perm.require("cms:manage");
        List<CmsCategory> list = categoryMapper.selectList(new LambdaQueryWrapper<CmsCategory>()
                .orderByAsc(CmsCategory::getParentId).orderByAsc(CmsCategory::getSortNo).orderByAsc(CmsCategory::getId));
        Map<Long, Long> counts = new HashMap<>();
        for (CmsContent c : contentMapper.selectList(new LambdaQueryWrapper<CmsContent>().select(CmsContent::getId, CmsContent::getCategoryId))) {
            counts.merge(c.getCategoryId(), 1L, Long::sum);
        }
        List<Map<String, Object>> out = new ArrayList<>();
        for (CmsCategory c : list) {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("id", c.getId());
            m.put("parentId", c.getParentId());
            m.put("categoryName", c.getCategoryName());
            m.put("path", c.getPath());
            m.put("templateType", c.getTemplateType());
            m.put("boundTemplate", c.getBoundTemplate());
            m.put("sortNo", c.getSortNo());
            m.put("visible", c.getVisible());
            m.put("isExternal", c.getIsExternal());
            m.put("externalUrl", c.getExternalUrl());
            m.put("seoTitle", c.getSeoTitle());
            m.put("seoKeywords", c.getSeoKeywords());
            m.put("seoDescription", c.getSeoDescription());
            m.put("contentCount", counts.getOrDefault(c.getId(), 0L));
            m.put("createdAt", c.getCreatedAt());
            out.add(m);
        }
        return R.ok(out);
    }

    @PostMapping("/categories")
    @Audit(module = "门户管理", action = "保存栏目")
    @Transactional
    public R<Map<String, Object>> saveCategory(@RequestBody Map<String, Object> req) {
        Perm.require("cms:manage");
        Long id = lng(req.get("id"));
        CmsCategory c = id == null ? new CmsCategory() : categoryMapper.selectById(id);
        if (c == null) throw BizException.notFound("栏目不存在");
        String name = str(req.get("categoryName"));
        if (name == null || name.isBlank()) throw BizException.of("请填写栏目名称");
        Long parentId = lng(req.get("parentId"));
        if (parentId == null) parentId = 0L;
        if (parentId > 0) {
            if (id != null && parentId.equals(id)) throw BizException.of("父栏目不能选择自身");
            CmsCategory parent = categoryMapper.selectById(parentId);
            if (parent == null) throw BizException.of("父栏目不存在");
            int depth = 2;
            Long pp = parent.getParentId();
            while (pp != null && pp > 0) {
                depth++;
                if (depth > 3) break;
                CmsCategory up = categoryMapper.selectById(pp);
                pp = up == null ? 0L : up.getParentId();
            }
            if (depth > 3) throw BizException.of("栏目最多支持 3 级");
            if (id != null) {
                Long cur = parentId;
                while (cur != null && cur > 0) {
                    if (cur.equals(id)) throw BizException.of("父栏目不能选择自身或其下级栏目");
                    CmsCategory up = categoryMapper.selectById(cur);
                    cur = up == null ? 0L : up.getParentId();
                }
            }
        }
        String path = strOr(req.get("path"), "");
        if (path.isBlank()) path = "/c/" + (id == null ? System.currentTimeMillis() % 100000 : id);
        if (!path.startsWith("/")) path = "/" + path;
        CmsCategory same = categoryMapper.selectOne(new LambdaQueryWrapper<CmsCategory>().eq(CmsCategory::getPath, path).last("LIMIT 1"));
        if (same != null && !same.getId().equals(id)) throw BizException.of("栏目路径已被使用：" + path);
        String template = strOr(req.get("boundTemplate"), strOr(req.get("templateType"), "列表"));
        if (!TEMPLATES.contains(template)) throw BizException.of("绑定模板不正确");
        c.setParentId(parentId);
        c.setCategoryName(name.trim());
        c.setPath(path);
        c.setTemplateType(template);
        c.setBoundTemplate(template);
        c.setSortNo(intOf(req.get("sortNo"), 0));
        c.setVisible(req.get("visible") == null ? 1 : (Boolean.TRUE.equals(req.get("visible")) || "1".equals(str(req.get("visible"))) ? 1 : 0));
        c.setIsExternal(req.get("isExternal") == null ? 0 : (Boolean.TRUE.equals(req.get("isExternal")) || "1".equals(str(req.get("isExternal"))) ? 1 : 0));
        c.setExternalUrl(strOr(req.get("externalUrl"), ""));
        c.setSeoTitle(strOr(req.get("seoTitle"), ""));
        c.setSeoKeywords(strOr(req.get("seoKeywords"), ""));
        c.setSeoDescription(strOr(req.get("seoDescription"), ""));
        LocalDateTime now = LocalDateTime.now();
        if (id == null) {
            c.setCreatedAt(now);
            c.setUpdatedAt(now);
            c.setDeleted(0);
            categoryMapper.insert(c);
        } else {
            c.setUpdatedAt(now);
            categoryMapper.updateById(c);
        }
        portalSiteService.evictTenant(TenantContext.get());
        return R.ok(Map.of("id", c.getId(), "message", "栏目已保存"));
    }

    @DeleteMapping("/categories/{id}")
    @Audit(module = "门户管理", action = "删除栏目")
    @Transactional
    public R<Void> deleteCategory(@PathVariable Long id) {
        Perm.require("cms:manage");
        CmsCategory c = categoryMapper.selectById(id);
        if (c == null) throw BizException.notFound("栏目不存在");
        long children = categoryMapper.selectCount(new LambdaQueryWrapper<CmsCategory>().eq(CmsCategory::getParentId, id));
        if (children > 0) throw BizException.of("该栏目下存在子栏目，不能删除");
        long contents = contentMapper.selectCount(new LambdaQueryWrapper<CmsContent>().eq(CmsContent::getCategoryId, id));
        if (contents > 0) throw BizException.of("该栏目下存在内容，不能删除，请先移走或删除内容");
        categoryMapper.deleteById(id);
        portalSiteService.evictTenant(TenantContext.get());
        return R.ok();
    }

    @PostMapping("/categories/sort")
    @Audit(module = "门户管理", action = "栏目排序")
    @Transactional
    public R<Void> sortCategories(@RequestBody Map<String, Object> req) {
        Perm.require("cms:manage");
        Object items = req.get("items");
        if (items instanceof Collection<?> list) {
            int i = 0;
            for (Object o : list) {
                if (!(o instanceof Map<?, ?> m)) continue;
                Long id = lng(m.get("id"));
                CmsCategory c = id == null ? null : categoryMapper.selectById(id);
                if (c == null) continue;
                c.setSortNo(m.get("sortNo") != null ? intOf(m.get("sortNo"), i) : i);
                Long pid = lng(m.get("parentId"));
                if (pid != null && !pid.equals(id)) {
                    if (pid > 0 && categoryMapper.selectById(pid) == null) continue;
                    c.setParentId(pid);
                }
                c.setUpdatedAt(LocalDateTime.now());
                categoryMapper.updateById(c);
                i++;
            }
        }
        portalSiteService.evictTenant(TenantContext.get());
        return R.ok();
    }

    // ==================== 内容管理 ====================
    private Map<String, Object> contentRow(CmsContent c, Map<Long, String> catNames) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", c.getId());
        m.put("categoryId", c.getCategoryId());
        m.put("categoryName", catNames.getOrDefault(c.getCategoryId(), ""));
        m.put("title", c.getTitle());
        m.put("summary", c.getSummary());
        m.put("coverImage", c.getCoverImage());
        m.put("author", c.getAuthor());
        m.put("source", c.getSource());
        m.put("topFlag", c.getTopFlag());
        m.put("status", c.getStatus());
        m.put("scheduledAt", c.getScheduledAt());
        m.put("publishedAt", c.getPublishedAt());
        m.put("offlineAt", c.getOfflineAt());
        m.put("sortNo", c.getSortNo());
        m.put("viewCount", c.getViewCount());
        m.put("seoTitle", c.getSeoTitle());
        m.put("seoKeywords", c.getSeoKeywords());
        m.put("seoDescription", c.getSeoDescription());
        m.put("rejectReason", c.getRejectReason());
        m.put("createdAt", c.getCreatedAt());
        m.put("updatedAt", c.getUpdatedAt());
        return m;
    }

    private Map<Long, String> categoryNames() {
        Map<Long, String> names = new HashMap<>();
        for (CmsCategory c : categoryMapper.selectList(new LambdaQueryWrapper<>())) names.put(c.getId(), c.getCategoryName());
        return names;
    }

    @GetMapping("/contents")
    public R<PageResult<Map<String, Object>>> contents(@RequestParam(required = false) String keyword,
                                                       @RequestParam(required = false) Long categoryId,
                                                       @RequestParam(required = false) String status,
                                                       @RequestParam(defaultValue = "1") int page,
                                                       @RequestParam(defaultValue = "20") int size) {
        Perm.require("cms:manage");
        Page<CmsContent> p = contentMapper.selectPage(new Page<>(Math.max(page, 1), Math.min(Math.max(size, 1), 100)),
                new LambdaQueryWrapper<CmsContent>()
                        .and(keyword != null && !keyword.isBlank(), q -> q.like(CmsContent::getTitle, keyword).or().like(CmsContent::getSummary, keyword))
                        .eq(categoryId != null, CmsContent::getCategoryId, categoryId)
                        .eq(status != null && !status.isBlank(), CmsContent::getStatus, status)
                        .orderByDesc(CmsContent::getTopFlag).orderByDesc(CmsContent::getSortNo).orderByDesc(CmsContent::getUpdatedAt));
        Map<Long, String> names = categoryNames();
        List<Map<String, Object>> rows = new ArrayList<>();
        for (CmsContent c : p.getRecords()) rows.add(contentRow(c, names));
        return R.ok(PageResult.of(rows, p.getTotal(), p.getCurrent(), p.getSize()));
    }

    @GetMapping("/contents/{id}")
    public R<Map<String, Object>> contentDetail(@PathVariable Long id) {
        Perm.require("cms:manage");
        CmsContent c = contentMapper.selectById(id);
        if (c == null) throw BizException.notFound("内容不存在");
        Map<String, Object> m = contentRow(c, categoryNames());
        m.put("content", c.getContent() == null ? "" : c.getContent());
        return R.ok(m);
    }

    private void snapshot(CmsContent c, Long userId) {
        CmsContentVersion latest = versionMapper.selectOne(new LambdaQueryWrapper<CmsContentVersion>()
                .eq(CmsContentVersion::getContentId, c.getId()).orderByDesc(CmsContentVersion::getVersionNo).last("LIMIT 1"));
        int nextNo = latest == null ? 1 : (latest.getVersionNo() == null ? 1 : latest.getVersionNo() + 1);
        CmsContentVersion v = new CmsContentVersion();
        v.setTenantId(TenantContext.get());
        v.setContentId(c.getId());
        v.setVersionNo(nextNo);
        v.setTitle(c.getTitle());
        v.setContent(c.getContent());
        v.setSummary(c.getSummary());
        v.setCoverImage(c.getCoverImage());
        v.setSeoTitle(c.getSeoTitle());
        v.setSeoKeywords(c.getSeoKeywords());
        v.setSeoDescription(c.getSeoDescription());
        v.setCreatedBy(userId);
        v.setCreatedAt(LocalDateTime.now());
        versionMapper.insert(v);
        List<CmsContentVersion> all = versionMapper.selectList(new LambdaQueryWrapper<CmsContentVersion>()
                .eq(CmsContentVersion::getContentId, c.getId()).orderByDesc(CmsContentVersion::getVersionNo));
        for (int i = 10; i < all.size(); i++) versionMapper.deleteById(all.get(i).getId());
    }

    @PostMapping("/contents")
    @Audit(module = "门户管理", action = "保存内容")
    @Transactional
    public R<Map<String, Object>> saveContent(@RequestBody Map<String, Object> req) {
        Perm.require("cms:manage");
        LoginUser u = AuthContext.require();
        Long id = lng(req.get("id"));
        CmsContent c = id == null ? new CmsContent() : contentMapper.selectById(id);
        if (c == null) throw BizException.notFound("内容不存在");
        String title = str(req.get("title"));
        if (title == null || title.isBlank()) throw BizException.of("请填写内容标题");
        Long categoryId = lng(req.get("categoryId"));
        if (categoryId == null || categoryMapper.selectById(categoryId) == null) throw BizException.of("请选择所属栏目");
        c.setCategoryId(categoryId);
        c.setTitle(title.trim());
        c.setSummary(strOr(req.get("summary"), ""));
        c.setCoverImage(strOr(req.get("coverImage"), ""));
        c.setContent(PortalXssCleaner.clean(strOr(req.get("content"), "")));
        c.setAuthor(strOr(req.get("author"), ""));
        c.setSource(strOr(req.get("source"), ""));
        c.setTopFlag(req.get("topFlag") == null ? 0 : (Boolean.TRUE.equals(req.get("topFlag")) || "1".equals(str(req.get("topFlag"))) ? 1 : 0));
        c.setSortNo(intOf(req.get("sortNo"), 0));
        c.setSeoTitle(strOr(req.get("seoTitle"), ""));
        c.setSeoKeywords(strOr(req.get("seoKeywords"), ""));
        c.setSeoDescription(strOr(req.get("seoDescription"), ""));
        LocalDateTime now = LocalDateTime.now();
        LocalDateTime scheduledAt = dt(req.get("scheduledAt"));
        boolean schedule = Boolean.TRUE.equals(req.get("schedule")) || "1".equals(str(req.get("schedule")));
        if (id == null) {
            c.setStatus("草稿");
            if (schedule) {
                if (scheduledAt == null || !scheduledAt.isAfter(now)) throw BizException.of("定时发布时间必须晚于当前时间");
                c.setStatus("定时发布");
                c.setScheduledAt(scheduledAt);
            }
            c.setViewCount(0);
            c.setCreatedBy(u.getUserId());
            c.setUpdatedBy(u.getUserId());
            c.setCreatedAt(now);
            c.setUpdatedAt(now);
            c.setDeleted(0);
            contentMapper.insert(c);
            snapshot(c, u.getUserId());
        } else {
            c.setScheduledAt(scheduledAt);
            if (schedule) {
                if (scheduledAt == null || !scheduledAt.isAfter(now)) throw BizException.of("定时发布时间必须晚于当前时间");
                c.setStatus("定时发布");
            } else if (!"已发布".equals(c.getStatus()) && !"待审核".equals(c.getStatus()) && !"定时发布".equals(c.getStatus())) {
                c.setStatus("草稿");
            }
            c.setUpdatedBy(u.getUserId());
            c.setUpdatedAt(now);
            contentMapper.updateById(c);
            snapshot(c, u.getUserId());
        }
        if ("已发布".equals(c.getStatus())) portalSiteService.evictTenant(TenantContext.get());
        return R.ok(Map.of("id", c.getId(), "status", c.getStatus(), "message", "内容已保存"));
    }

    @PostMapping("/contents/{id}/submit")
    @Audit(module = "门户管理", action = "提交内容审核")
    @Transactional
    public R<Void> submitContent(@PathVariable Long id) {
        Perm.require("cms:manage");
        CmsContent c = contentMapper.selectById(id);
        if (c == null) throw BizException.notFound("内容不存在");
        if (!List.of("草稿", "已驳回", "已下线").contains(c.getStatus())) {
            throw BizException.of("当前状态为「" + c.getStatus() + "」，不能重复提交审核");
        }
        c.setStatus("待审核");
        c.setRejectReason("");
        c.setUpdatedBy(AuthContext.require().getUserId());
        c.setUpdatedAt(LocalDateTime.now());
        contentMapper.updateById(c);
        return R.ok();
    }

    @PostMapping("/contents/{id}/review")
    @Audit(module = "门户管理", action = "审核内容")
    @Transactional
    public R<Map<String, Object>> reviewContent(@PathVariable Long id, @RequestBody(required = false) Map<String, Object> req) {
        Perm.require("cms:manage");
        CmsContent c = contentMapper.selectById(id);
        if (c == null) throw BizException.notFound("内容不存在");
        if (!"待审核".equals(c.getStatus())) throw BizException.of("该内容不在待审核状态，不能审核");
        boolean pass = req == null || !Boolean.FALSE.equals(req.get("pass"));
        LocalDateTime now = LocalDateTime.now();
        if (pass) {
            c.setStatus("已发布");
            c.setPublishedAt(now);
            c.setOfflineAt(null);
            c.setRejectReason("");
        } else {
            String reason = req == null ? null : str(req.get("reason"));
            if (reason == null || reason.isBlank()) throw BizException.of("驳回必须填写原因");
            c.setStatus("已驳回");
            c.setRejectReason(reason.trim());
        }
        c.setUpdatedBy(AuthContext.require().getUserId());
        c.setUpdatedAt(now);
        contentMapper.updateById(c);
        if (pass) {
            snapshot(c, AuthContext.require().getUserId());
            portalSiteService.evictTenant(TenantContext.get());
        }
        return R.ok(Map.of("status", c.getStatus(), "message", pass ? "审核通过并已发布" : "已驳回"));
    }

    @PostMapping("/contents/{id}/publish")
    @Audit(module = "门户管理", action = "发布内容")
    @Transactional
    public R<Map<String, Object>> publishContent(@PathVariable Long id) {
        Perm.require("cms:manage");
        CmsContent c = contentMapper.selectById(id);
        if (c == null) throw BizException.notFound("内容不存在");
        if ("待审核".equals(c.getStatus())) throw BizException.of("待审核内容需先完成审核，不能直接发布");
        if ("已发布".equals(c.getStatus())) throw BizException.of("该内容已发布，无需重复发布");
        LocalDateTime now = LocalDateTime.now();
        c.setStatus("已发布");
        c.setPublishedAt(now);
        c.setOfflineAt(null);
        c.setScheduledAt(null);
        c.setRejectReason("");
        c.setUpdatedAt(now);
        c.setUpdatedBy(AuthContext.require().getUserId());
        contentMapper.updateById(c);
        snapshot(c, AuthContext.require().getUserId());
        portalSiteService.evictTenant(TenantContext.get());
        return R.ok(Map.of("status", c.getStatus(), "message", "内容已发布"));
    }

    @PostMapping("/contents/{id}/offline")
    @Audit(module = "门户管理", action = "下线内容")
    @Transactional
    public R<Void> offlineContent(@PathVariable Long id, @RequestBody(required = false) Map<String, Object> req) {
        Perm.require("cms:manage");
        CmsContent c = contentMapper.selectById(id);
        if (c == null) throw BizException.notFound("内容不存在");
        if (!List.of("已发布", "定时发布").contains(c.getStatus())) throw BizException.of("仅已发布或定时发布的内容可以下线");
        c.setStatus("已下线");
        c.setOfflineAt(LocalDateTime.now());
        c.setUpdatedAt(LocalDateTime.now());
        c.setUpdatedBy(AuthContext.require().getUserId());
        contentMapper.updateById(c);
        portalSiteService.evictTenant(TenantContext.get());
        return R.ok();
    }

    @PostMapping("/contents/batch")
    @Audit(module = "门户管理", action = "批量发布下线")
    @Transactional
    public R<Map<String, Object>> batchContent(@RequestBody Map<String, Object> req) {
        Perm.require("cms:manage");
        String action = str(req.get("action"));
        if (!List.of("发布", "下线").contains(action)) throw BizException.of("请选择批量操作类型");
        List<Long> ids = ids(req.get("ids"));
        if (ids.isEmpty()) throw BizException.of("请先勾选内容");
        int ok = 0;
        List<String> skipped = new ArrayList<>();
        LocalDateTime now = LocalDateTime.now();
        for (Long id : ids) {
            CmsContent c = contentMapper.selectById(id);
            if (c == null) continue;
            if ("发布".equals(action)) {
                if ("待审核".equals(c.getStatus()) || "已发布".equals(c.getStatus())) {
                    skipped.add(c.getTitle() + "（" + c.getStatus() + "）");
                    continue;
                }
                c.setStatus("已发布");
                c.setPublishedAt(now);
                c.setOfflineAt(null);
                c.setScheduledAt(null);
            } else {
                if (!"已发布".equals(c.getStatus())) {
                    skipped.add(c.getTitle() + "（" + c.getStatus() + "）");
                    continue;
                }
                c.setStatus("已下线");
                c.setOfflineAt(now);
            }
            c.setUpdatedAt(now);
            c.setUpdatedBy(AuthContext.require().getUserId());
            contentMapper.updateById(c);
            snapshot(c, AuthContext.require().getUserId());
            ok++;
        }
        portalSiteService.evictTenant(TenantContext.get());
        String msg = "已" + action + " " + ok + " 条" + (skipped.isEmpty() ? "" : "，" + skipped.size() + " 条跳过：" + String.join("、", skipped));
        return R.ok(Map.of("success", ok, "skipped", skipped, "message", msg));
    }

    @PostMapping("/contents/{id}/copy")
    @Audit(module = "门户管理", action = "复制内容")
    @Transactional
    public R<Map<String, Object>> copyContent(@PathVariable Long id) {
        Perm.require("cms:manage");
        CmsContent src = contentMapper.selectById(id);
        if (src == null) throw BizException.notFound("内容不存在");
        LoginUser u = AuthContext.require();
        LocalDateTime now = LocalDateTime.now();
        CmsContent c = new CmsContent();
        c.setCategoryId(src.getCategoryId());
        c.setTitle(src.getTitle() + "（副本）");
        c.setSummary(src.getSummary());
        c.setCoverImage(src.getCoverImage());
        c.setContent(src.getContent());
        c.setAuthor(src.getAuthor());
        c.setSource(src.getSource());
        c.setTopFlag(0);
        c.setStatus("草稿");
        c.setSortNo(src.getSortNo());
        c.setViewCount(0);
        c.setSeoTitle(src.getSeoTitle());
        c.setSeoKeywords(src.getSeoKeywords());
        c.setSeoDescription(src.getSeoDescription());
        c.setCreatedBy(u.getUserId());
        c.setUpdatedBy(u.getUserId());
        c.setCreatedAt(now);
        c.setUpdatedAt(now);
        c.setDeleted(0);
        contentMapper.insert(c);
        snapshot(c, u.getUserId());
        return R.ok(Map.of("id", c.getId(), "message", "已复制为草稿"));
    }

    @DeleteMapping("/contents/{id}")
    @Audit(module = "门户管理", action = "删除内容")
    @Transactional
    public R<Void> deleteContent(@PathVariable Long id) {
        Perm.require("cms:manage");
        CmsContent c = contentMapper.selectById(id);
        if (c == null) throw BizException.notFound("内容不存在");
        contentMapper.deleteById(id);
        portalSiteService.evictTenant(TenantContext.get());
        return R.ok();
    }

    @GetMapping("/contents/{id}/versions")
    public R<List<Map<String, Object>>> versions(@PathVariable Long id) {
        Perm.require("cms:manage");
        if (contentMapper.selectById(id) == null) throw BizException.notFound("内容不存在");
        List<CmsContentVersion> list = versionMapper.selectList(new LambdaQueryWrapper<CmsContentVersion>()
                .eq(CmsContentVersion::getContentId, id).orderByDesc(CmsContentVersion::getVersionNo));
        List<Map<String, Object>> out = new ArrayList<>();
        for (CmsContentVersion v : list) {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("id", v.getId());
            m.put("versionNo", v.getVersionNo());
            m.put("title", v.getTitle());
            m.put("summary", v.getSummary());
            m.put("content", v.getContent());
            m.put("createdBy", v.getCreatedBy());
            m.put("createdAt", v.getCreatedAt());
            out.add(m);
        }
        return R.ok(out);
    }

    @PostMapping("/contents/{id}/versions/{versionId}/rollback")
    @Audit(module = "门户管理", action = "回滚内容版本")
    @Transactional
    public R<Map<String, Object>> rollback(@PathVariable Long id, @PathVariable Long versionId) {
        Perm.require("cms:manage");
        CmsContent c = contentMapper.selectById(id);
        if (c == null) throw BizException.notFound("内容不存在");
        CmsContentVersion v = versionMapper.selectById(versionId);
        if (v == null || !Objects.equals(v.getContentId(), id)) throw BizException.notFound("版本不存在");
        c.setTitle(v.getTitle());
        c.setContent(v.getContent());
        c.setSummary(v.getSummary());
        c.setCoverImage(v.getCoverImage());
        c.setSeoTitle(v.getSeoTitle());
        c.setSeoKeywords(v.getSeoKeywords());
        c.setSeoDescription(v.getSeoDescription());
        c.setUpdatedBy(AuthContext.require().getUserId());
        c.setUpdatedAt(LocalDateTime.now());
        contentMapper.updateById(c);
        snapshot(c, AuthContext.require().getUserId());
        if ("已发布".equals(c.getStatus())) portalSiteService.evictTenant(TenantContext.get());
        return R.ok(Map.of("message", "已回滚到版本 V" + v.getVersionNo()));
    }

    @GetMapping("/contents/{id}/preview")
    public R<Map<String, Object>> preview(@PathVariable Long id) {
        Perm.require("cms:manage");
        CmsContent c = contentMapper.selectById(id);
        if (c == null) throw BizException.notFound("内容不存在");
        Map<String, Object> m = contentRow(c, categoryNames());
        m.put("content", PortalXssCleaner.clean(c.getContent()));
        return R.ok(m);
    }

    // ==================== 单页管理 ====================
    @GetMapping("/single-pages")
    public R<List<CmsSinglePage>> singlePages() {
        Perm.require("cms:manage");
        return R.ok(singlePageMapper.selectList(new LambdaQueryWrapper<CmsSinglePage>().orderByAsc(CmsSinglePage::getId)));
    }

    @PostMapping("/single-pages")
    @Audit(module = "门户管理", action = "保存单页")
    @Transactional
    public R<Map<String, Object>> saveSinglePage(@RequestBody Map<String, Object> req) {
        Perm.require("cms:manage");
        Long id = lng(req.get("id"));
        CmsSinglePage p = id == null ? new CmsSinglePage() : singlePageMapper.selectById(id);
        if (p == null) throw BizException.notFound("单页不存在");
        String code = str(req.get("pageCode"));
        if (code == null || !code.matches("[a-z0-9\\-]{2,40}")) throw BizException.of("页面标识需为 2–40 位小写字母、数字或中划线");
        String pageName = str(req.get("pageName"));
        if (pageName == null || pageName.isBlank()) throw BizException.of("请填写单页名称");
        CmsSinglePage same = singlePageMapper.selectOne(new LambdaQueryWrapper<CmsSinglePage>().eq(CmsSinglePage::getPageCode, code).last("LIMIT 1"));
        if (same != null && !same.getId().equals(id)) throw BizException.of("页面标识已存在：" + code);
        p.setPageCode(code);
        p.setPageName(pageName.trim());
        p.setTitle(strOr(req.get("title"), pageName.trim()));
        p.setContent(PortalXssCleaner.clean(strOr(req.get("content"), "")));
        p.setSeoTitle(strOr(req.get("seoTitle"), ""));
        p.setSeoKeywords(strOr(req.get("seoKeywords"), ""));
        p.setSeoDescription(strOr(req.get("seoDescription"), ""));
        String status = strOr(req.get("status"), "已发布");
        if (!List.of("草稿", "已发布", "已下线").contains(status)) status = "草稿";
        p.setStatus(status);
        LocalDateTime now = LocalDateTime.now();
        if ("已发布".equals(status)) p.setPublishedAt(p.getPublishedAt() == null ? now : p.getPublishedAt());
        if (id == null) {
            p.setCreatedAt(now);
            p.setUpdatedAt(now);
            p.setDeleted(0);
            singlePageMapper.insert(p);
        } else {
            p.setUpdatedAt(now);
            singlePageMapper.updateById(p);
        }
        if ("已发布".equals(status)) portalSiteService.evictTenant(TenantContext.get());
        return R.ok(Map.of("id", p.getId(), "message", "单页已保存"));
    }

    @PostMapping("/single-pages/{id}/status")
    @Audit(module = "门户管理", action = "单页发布下线")
    @Transactional
    public R<Void> singlePageStatus(@PathVariable Long id, @RequestBody Map<String, Object> req) {
        Perm.require("cms:manage");
        CmsSinglePage p = singlePageMapper.selectById(id);
        if (p == null) throw BizException.notFound("单页不存在");
        String status = str(req.get("status"));
        if (!List.of("草稿", "已发布", "已下线").contains(status)) throw BizException.of("单页状态不正确");
        p.setStatus(status);
        if ("已发布".equals(status)) p.setPublishedAt(LocalDateTime.now());
        p.setUpdatedAt(LocalDateTime.now());
        singlePageMapper.updateById(p);
        portalSiteService.evictTenant(TenantContext.get());
        return R.ok();
    }

    @DeleteMapping("/single-pages/{id}")
    @Audit(module = "门户管理", action = "删除单页")
    @Transactional
    public R<Void> deleteSinglePage(@PathVariable Long id) {
        Perm.require("cms:manage");
        CmsSinglePage p = singlePageMapper.selectById(id);
        if (p == null) throw BizException.notFound("单页不存在");
        if (List.of("about", "contact", "privacy", "agreement", "guide", "service-hall").contains(p.getPageCode())) {
            throw BizException.of("系统内置单页不可删除，可下线或编辑内容");
        }
        singlePageMapper.deleteById(id);
        portalSiteService.evictTenant(TenantContext.get());
        return R.ok();
    }

    // ==================== 轮播 / 推荐位 ====================
    @GetMapping("/banners")
    public R<List<CmsBanner>> banners() {
        Perm.require("cms:manage");
        return R.ok(bannerMapper.selectList(new LambdaQueryWrapper<CmsBanner>().orderByAsc(CmsBanner::getPosition).orderByAsc(CmsBanner::getSortNo).orderByAsc(CmsBanner::getId)));
    }

    @PostMapping("/banners")
    @Audit(module = "门户管理", action = "保存轮播")
    @Transactional
    public R<Map<String, Object>> saveBanner(@RequestBody Map<String, Object> req) {
        Perm.require("cms:manage");
        Long id = lng(req.get("id"));
        CmsBanner b = id == null ? new CmsBanner() : bannerMapper.selectById(id);
        if (b == null) throw BizException.notFound("轮播不存在");
        String position = strOr(req.get("position"), "首页首屏");
        if (!POSITIONS.contains(position)) throw BizException.of("轮播位置不正确");
        String imageUrl = str(req.get("imageUrl"));
        if (imageUrl == null || imageUrl.isBlank()) throw BizException.of("请上传轮播图片");
        String linkType = strOr(req.get("linkType"), "无跳转");
        if (!LINK_TYPES.contains(linkType)) throw BizException.of("链接类型不正确");
        LocalDateTime start = dt(req.get("startTime"));
        LocalDateTime end = dt(req.get("endTime"));
        if (start != null && end != null && !end.isAfter(start)) throw BizException.of("有效期结束时间必须晚于开始时间");
        b.setPosition(position);
        b.setTitle(strOr(req.get("title"), ""));
        b.setImageUrl(imageUrl.trim());
        b.setLinkType(linkType);
        b.setLinkValue(strOr(req.get("linkValue"), ""));
        b.setSortNo(intOf(req.get("sortNo"), 0));
        b.setStartTime(start);
        b.setEndTime(end);
        b.setEnabled(req.get("enabled") == null ? 1 : (Boolean.TRUE.equals(req.get("enabled")) || "1".equals(str(req.get("enabled"))) ? 1 : 0));
        LocalDateTime now = LocalDateTime.now();
        if (id == null) {
            b.setCreatedAt(now);
            b.setUpdatedAt(now);
            b.setDeleted(0);
            bannerMapper.insert(b);
        } else {
            b.setUpdatedAt(now);
            bannerMapper.updateById(b);
        }
        portalSiteService.evictTenant(TenantContext.get());
        return R.ok(Map.of("id", b.getId(), "message", "轮播已保存"));
    }

    @DeleteMapping("/banners/{id}")
    @Audit(module = "门户管理", action = "删除轮播")
    @Transactional
    public R<Void> deleteBanner(@PathVariable Long id) {
        Perm.require("cms:manage");
        if (bannerMapper.selectById(id) == null) throw BizException.notFound("轮播不存在");
        bannerMapper.deleteById(id);
        portalSiteService.evictTenant(TenantContext.get());
        return R.ok();
    }

    // ==================== SEO 配置 ====================
    @GetMapping("/seo")
    public R<Map<String, Object>> seo() {
        Perm.require("cms:manage");
        CmsSeo s = seoMapper.selectOne(new LambdaQueryWrapper<CmsSeo>().last("LIMIT 1"));
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("siteName", s == null ? "" : s.getSiteName());
        m.put("defaultTitle", s == null ? "" : s.getDefaultTitle());
        m.put("defaultKeywords", s == null ? "" : s.getDefaultKeywords());
        m.put("defaultDescription", s == null ? "" : s.getDefaultDescription());
        m.put("defaultShareImage", s == null ? "" : s.getDefaultShareImage());
        m.put("robotsRule", s == null ? "" : s.getRobotsRule());
        m.put("analyticsCode", s == null ? "" : s.getAnalyticsCode());
        m.put("verificationCode", s == null ? "" : s.getVerificationCode());
        m.put("allowedAnalytics", "仅支持白名单统计脚本：百度统计、51.LA、Google Analytics、Umami、Plausible");
        return R.ok(m);
    }

    @PutMapping("/seo")
    @Audit(module = "门户管理", action = "保存SEO配置")
    @Transactional
    public R<Map<String, Object>> saveSeo(@RequestBody Map<String, Object> req) {
        Perm.require("cms:manage");
        CmsSeo s = seoMapper.selectOne(new LambdaQueryWrapper<CmsSeo>().last("LIMIT 1"));
        if (s == null) {
            s = new CmsSeo();
            s.setTenantId(TenantContext.get());
            s.setCreatedAt(LocalDateTime.now());
        }
        s.setSiteName(strOr(req.get("siteName"), ""));
        s.setDefaultTitle(strOr(req.get("defaultTitle"), ""));
        s.setDefaultKeywords(strOr(req.get("defaultKeywords"), ""));
        s.setDefaultDescription(strOr(req.get("defaultDescription"), ""));
        s.setDefaultShareImage(strOr(req.get("defaultShareImage"), ""));
        s.setRobotsRule(strOr(req.get("robotsRule"), ""));
        s.setVerificationCode(strOr(req.get("verificationCode"), ""));
        String rawAnalytics = strOr(req.get("analyticsCode"), "");
        String cleaned = sanitizeAnalytics(rawAnalytics);
        if (!rawAnalytics.isBlank() && cleaned.isBlank()) {
            throw BizException.of("统计代码不在白名单内，仅支持百度统计、51.LA、Google Analytics、Umami、Plausible 的脚本");
        }
        s.setAnalyticsCode(cleaned);
        s.setUpdatedAt(LocalDateTime.now());
        if (s.getId() == null) seoMapper.insert(s);
        else seoMapper.updateById(s);
        portalSiteService.evictTenant(TenantContext.get());
        return R.ok(Map.of("message", rawAnalytics.isBlank() ? "SEO 配置已保存" : cleaned.length() < rawAnalytics.length() ? "已保存，非白名单脚本已过滤" : "SEO 配置已保存"));
    }

    private String sanitizeAnalytics(String raw) {
        if (raw == null || raw.isBlank()) return "";
        StringBuilder sb = new StringBuilder();
        Matcher m = ANALYTICS_SAFE.matcher(raw);
        while (m.find()) sb.append(m.group()).append("\n");
        return sb.toString().trim();
    }

    // ==================== 留言与线索 ====================
    private Map<String, Object> leadRow(CmsLead l) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", l.getId());
        m.put("leadName", l.getLeadName());
        m.put("phone", MaskUtils.maskPhone(l.getPhone()));
        m.put("leadType", l.getLeadType());
        m.put("content", l.getContent());
        m.put("sourcePage", l.getSourcePage());
        m.put("status", l.getStatus());
        m.put("handlerId", l.getHandlerId());
        m.put("handlerName", l.getHandlerName());
        m.put("handleRemark", l.getHandleRemark());
        m.put("feedbackId", l.getFeedbackId());
        m.put("createdAt", l.getCreatedAt());
        m.put("updatedAt", l.getUpdatedAt());
        return m;
    }

    @GetMapping("/leads")
    public R<PageResult<Map<String, Object>>> leads(@RequestParam(required = false) String status,
                                                    @RequestParam(required = false) String keyword,
                                                    @RequestParam(defaultValue = "1") int page,
                                                    @RequestParam(defaultValue = "20") int size) {
        Perm.require("cms:manage");
        Page<CmsLead> p = leadMapper.selectPage(new Page<>(Math.max(page, 1), Math.min(Math.max(size, 1), 100)),
                new LambdaQueryWrapper<CmsLead>()
                        .eq(status != null && !status.isBlank(), CmsLead::getStatus, status)
                        .and(keyword != null && !keyword.isBlank(), q -> q.like(CmsLead::getLeadName, keyword).or().like(CmsLead::getPhone, keyword).or().like(CmsLead::getContent, keyword))
                        .orderByDesc(CmsLead::getId));
        List<Map<String, Object>> rows = new ArrayList<>();
        for (CmsLead l : p.getRecords()) rows.add(leadRow(l));
        return R.ok(PageResult.of(rows, p.getTotal(), p.getCurrent(), p.getSize()));
    }

    @PostMapping("/leads/{id}/follow")
    @Audit(module = "门户管理", action = "跟进留言")
    @Transactional
    public R<Map<String, Object>> followLead(@PathVariable Long id, @RequestBody Map<String, Object> req) {
        Perm.require("cms:manage");
        CmsLead l = leadMapper.selectById(id);
        if (l == null) throw BizException.notFound("留言不存在");
        String status = str(req.get("status"));
        if (status == null || !LEAD_STATUS.contains(status)) throw BizException.of("处理状态不正确");
        if ("已转化".equals(status) && l.getFeedbackId() == null) throw BizException.of("请使用「转反馈单」完成转化");
        LoginUser u = AuthContext.require();
        l.setStatus(status);
        l.setHandlerId(u.getUserId());
        l.setHandlerName(u.getRealName());
        l.setHandleRemark(strOr(req.get("remark"), l.getHandleRemark()));
        l.setUpdatedAt(LocalDateTime.now());
        leadMapper.updateById(l);
        return R.ok(Map.of("status", l.getStatus(), "message", "留言已更新为「" + status + "」"));
    }

    @PostMapping("/leads/{id}/convert")
    @Audit(module = "门户管理", action = "留言转反馈单")
    @Transactional
    public R<Map<String, Object>> convertLead(@PathVariable Long id, @RequestBody(required = false) Map<String, Object> req) {
        Perm.require("cms:manage");
        CmsLead l = leadMapper.selectById(id);
        if (l == null) throw BizException.notFound("留言不存在");
        if (l.getFeedbackId() != null) throw BizException.of("该留言已转为反馈单，无需重复转化");
        Map<String, Object> fb = new HashMap<>();
        fb.put("feedbackType", mapLeadType(l.getLeadType()));
        fb.put("contactName", l.getLeadName());
        fb.put("contactPhone", l.getPhone());
        fb.put("content", l.getContent() == null || l.getContent().isBlank() ? "门户留言：" + l.getLeadType() : l.getContent());
        fb.put("involvedDept", "不确定");
        fb.put("anonymous", 0);
        Map<String, Object> result = feedbackService.publicSubmit(TenantContext.get(), fb);
        Object feedbackId = result == null ? null : (result.get("id") != null ? result.get("id") : result.get("feedbackId"));
        LoginUser u = AuthContext.require();
        l.setFeedbackId(feedbackId == null ? null : Long.valueOf(String.valueOf(feedbackId)));
        l.setStatus("已转化");
        l.setHandlerId(u.getUserId());
        l.setHandlerName(u.getRealName());
        l.setHandleRemark(strOr(req == null ? null : req.get("remark"), "已转为意见反馈单"));
        l.setUpdatedAt(LocalDateTime.now());
        leadMapper.updateById(l);
        return R.ok(Map.of("feedbackId", l.getFeedbackId() == null ? "" : l.getFeedbackId(), "feedbackNo", result == null ? "" : result.getOrDefault("feedbackNo", ""), "status", l.getStatus(), "message", "已转为意见反馈单"));
    }

    private String mapLeadType(String leadType) {
        if (leadType == null) return "其他";
        return switch (leadType) {
            case "设施报修类意见", "食堂餐饮", "宿舍管理", "教学服务", "校园环境" -> leadType;
            default -> "其他";
        };
    }

    @GetMapping("/leads/export")
    @Audit(module = "门户管理", action = "导出留言线索")
    public void exportLeads(@RequestParam(required = false) String status, @RequestParam(required = false) String keyword,
                            HttpServletResponse response) {
        Perm.require("cms:manage");
        List<CmsLead> list = leadMapper.selectList(new LambdaQueryWrapper<CmsLead>()
                .eq(status != null && !status.isBlank(), CmsLead::getStatus, status)
                .and(keyword != null && !keyword.isBlank(), q -> q.like(CmsLead::getLeadName, keyword).or().like(CmsLead::getPhone, keyword).or().like(CmsLead::getContent, keyword))
                .orderByDesc(CmsLead::getId));
        List<List<Object>> rows = new ArrayList<>();
        for (CmsLead l : list) {
            rows.add(List.of(String.valueOf(l.getId()), l.getLeadName(), MaskUtils.maskPhone(l.getPhone()), l.getLeadType(),
                    l.getContent() == null ? "" : l.getContent(), l.getSourcePage() == null ? "" : l.getSourcePage(), l.getStatus(),
                    l.getHandlerName() == null ? "" : l.getHandlerName(), l.getHandleRemark() == null ? "" : l.getHandleRemark(),
                    l.getCreatedAt() == null ? "" : l.getCreatedAt().toString()));
        }
        exportService.export("门户留言线索", List.of("编号", "姓名", "手机号", "留言类型", "留言内容", "来源页面", "处理状态", "处理人", "处理备注", "提交时间"), rows, response);
    }

    // ==================== 缓存 ====================
    @PostMapping("/cache/evict")
    @Audit(module = "门户管理", action = "刷新门户缓存")
    public R<Map<String, Object>> evict() {
        Perm.require("cms:manage");
        portalSiteService.evictTenant(TenantContext.get());
        return R.ok(Map.of("message", "门户缓存已刷新"));
    }

    // 供定时任务调用：定时发布到点的内容
    @Transactional
    public int publishScheduledDue() {
        List<CmsContent> due = contentMapper.selectList(new LambdaQueryWrapper<CmsContent>()
                .eq(CmsContent::getStatus, "定时发布").isNotNull(CmsContent::getScheduledAt).le(CmsContent::getScheduledAt, LocalDateTime.now()));
        int n = 0;
        for (CmsContent c : due) {
            c.setStatus("已发布");
            c.setPublishedAt(LocalDateTime.now());
            c.setScheduledAt(null);
            c.setUpdatedAt(LocalDateTime.now());
            contentMapper.updateById(c);
            snapshot(c, c.getUpdatedBy() == null ? 0L : c.getUpdatedBy());
            n++;
        }
        if (n > 0) portalSiteService.evictTenant(TenantContext.get());
        return n;
    }
}
