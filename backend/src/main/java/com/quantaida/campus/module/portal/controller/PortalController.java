package com.quantaida.campus.module.portal.controller;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.quantaida.campus.common.BizException;
import com.quantaida.campus.common.TenantContext;
import com.quantaida.campus.framework.security.CaptchaService;
import com.quantaida.campus.module.activity.entity.Activity;
import com.quantaida.campus.module.activity.mapper.ActivityMapper;
import com.quantaida.campus.module.lost.entity.LostItem;
import com.quantaida.campus.module.lost.mapper.LostItemMapper;
import com.quantaida.campus.module.portal.entity.*;
import com.quantaida.campus.module.portal.mapper.*;
import com.quantaida.campus.module.portal.service.PortalLeadService;
import com.quantaida.campus.module.portal.service.PortalSiteService;
import com.quantaida.campus.module.portal.service.PortalXssCleaner;
import com.quantaida.campus.module.repair.entity.RepairOrder;
import com.quantaida.campus.module.repair.mapper.RepairOrderMapper;
import com.quantaida.campus.module.settlement.entity.Evaluation;
import com.quantaida.campus.module.settlement.mapper.EvaluationMapper;
import com.quantaida.campus.module.venue.entity.Venue;
import com.quantaida.campus.module.venue.entity.VenueSlot;
import com.quantaida.campus.module.venue.mapper.VenueSlotMapper;
import com.quantaida.campus.module.venue.mapper.VenueMapper;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.*;
import org.thymeleaf.context.WebContext;
import org.thymeleaf.spring6.SpringTemplateEngine;
import org.thymeleaf.web.IWebExchange;
import org.thymeleaf.web.servlet.JakartaServletWebApplication;

import java.io.IOException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.Year;
import java.time.format.DateTimeFormatter;
import java.time.format.TextStyle;
import java.util.*;
import java.util.stream.Collectors;

/**
 * 门户（Bootstrap 5 + Thymeleaf 服务端渲染）：按 Host 解析平台/学校站点，只读业务数据 + 在线留言。
 */
@Controller
@RequiredArgsConstructor
public class PortalController {
    private final PortalSiteService siteService;
    private final PortalLeadService leadService;
    private final CaptchaService captchaService;
    private final SpringTemplateEngine templateEngine;
    private final ObjectMapper objectMapper;
    private final CmsCategoryMapper categoryMapper;
    private final CmsContentMapper contentMapper;
    private final CmsSinglePageMapper singlePageMapper;
    private final CmsBannerMapper bannerMapper;
    private final VenueMapper venueMapper;
    private final VenueSlotMapper slotMapper;
    private final ActivityMapper activityMapper;
    private final LostItemMapper lostItemMapper;
    private final RepairOrderMapper repairOrderMapper;
    private final EvaluationMapper evaluationMapper;

    @Value("${campus.portal-cache-seconds:30}")
    private long cacheSeconds;

    private static final List<String> PUBLIC_ACTIVITY_STATUS = List.of("报名中", "报名截止", "进行中", "已结束");
    private static final DateTimeFormatter DT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");
    private static final DateTimeFormatter D = DateTimeFormatter.ofPattern("yyyy-MM-dd");

    // ==================== 渲染基础 ====================
    private String process(String view, Map<String, Object> vars, HttpServletRequest req, HttpServletResponse resp) {
        JakartaServletWebApplication application = JakartaServletWebApplication.buildApplication(req.getServletContext());
        IWebExchange exchange = application.buildExchange(req, resp);
        WebContext ctx = new WebContext(exchange, req.getLocale(), vars);
        return templateEngine.process(view, ctx);
    }

    private void writeHtml(HttpServletResponse resp, int status, String html) throws IOException {
        resp.setStatus(status);
        resp.setCharacterEncoding(StandardCharsets.UTF_8.name());
        resp.setContentType("text/html;charset=UTF-8");
        resp.getWriter().write(html);
    }

    private Map<String, Object> baseModel(PortalSiteService.Site site, HttpServletRequest req) {
        Map<String, Object> m = new HashMap<>();
        m.put("site", site);
        m.put("year", Year.now().getValue());
        m.put("currentPath", req.getRequestURI());
        return m;
    }

    private void render(String view, Map<String, Object> vars, HttpServletRequest req, HttpServletResponse resp,
                        PortalSiteService.Site site, String cachePath) throws IOException {
        boolean cacheable = cachePath != null && cacheSeconds > 0 && !site.isPaused() && !site.isBlocked();
        String html = cacheable ? siteService.cacheGet(site.getHost(), cachePath) : null;
        if (html == null) {
            html = process(view, vars, req, resp);
            if (cacheable) siteService.cachePut(site.getHost(), cachePath, html, cacheSeconds);
        }
        writeHtml(resp, 200, html);
    }

    private void notFound(HttpServletRequest req, HttpServletResponse resp, PortalSiteService.Site site, String msg) throws IOException {
        Map<String, Object> m = baseModel(site, req);
        boolean cacheable = !site.isPaused() && !site.isBlocked();
        String html = cacheable ? siteService.cacheGet(site.getHost(), "/404") : null;
        if (html == null) {
            m.put("message", msg == null ? "您访问的页面不存在或已下线" : msg);
            html = process("portal/404", m, req, resp);
            if (cacheable) siteService.cachePut(site.getHost(), "/404", html, cacheSeconds);
        }
        writeHtml(resp, 404, html);
    }

    /** 处理黑名单域名与停用学校；返回 true 表示已输出响应。 */
    private boolean handleSpecial(PortalSiteService.Site site, HttpServletRequest req, HttpServletResponse resp) throws IOException {
        if (site.isBlocked()) {
            writeHtml(resp, 404, "<!doctype html><html lang=\"zh-CN\"><head><meta charset=\"utf-8\"><title>页面不存在</title></head><body><h1>404</h1><p>页面不存在</p></body></html>");
            return true;
        }
        if (site.isPaused()) {
            Map<String, Object> m = baseModel(site, req);
            m.put("message", site.getPausedMessage());
            writeHtml(resp, 200, process("portal/paused", m, req, resp));
            return true;
        }
        return false;
    }

    private void fillNav(Map<String, Object> m, PortalSiteService.Site site) {
        m.put("navs", siteService.navs(site.getTenantId()));
    }

    private List<Map<String, Object>> categoryList() {
        List<CmsCategory> all = categoryMapper.selectList(new LambdaQueryWrapper<CmsCategory>().orderByAsc(CmsCategory::getSortNo).orderByAsc(CmsCategory::getId));
        List<Map<String, Object>> out = new ArrayList<>();
        for (CmsCategory c : all) {
            Map<String, Object> x = new LinkedHashMap<>();
            x.put("id", c.getId());
            x.put("name", c.getCategoryName());
            x.put("path", c.getPath());
            x.put("external", c.getIsExternal() != null && c.getIsExternal() == 1);
            out.add(x);
        }
        return out;
    }

    private Map<String, Object> contentCard(CmsContent c, Map<Long, String> catNames) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", c.getId());
        m.put("title", c.getTitle());
        m.put("summary", c.getSummary());
        m.put("coverImage", c.getCoverImage());
        m.put("topFlag", c.getTopFlag());
        m.put("categoryName", catNames.getOrDefault(c.getCategoryId(), ""));
        m.put("publishedAt", c.getPublishedAt() == null ? "" : DT.format(c.getPublishedAt()));
        m.put("viewCount", c.getViewCount() == null ? 0 : c.getViewCount());
        return m;
    }

    private Map<Long, String> catNames() {
        Map<Long, String> names = new HashMap<>();
        for (CmsCategory c : categoryMapper.selectList(new LambdaQueryWrapper<>())) names.put(c.getId(), c.getCategoryName());
        return names;
    }

    private List<CmsContent> publishedContents(LambdaQueryWrapper<CmsContent> w, int limit) {
        LocalDateTime now = LocalDateTime.now();
        w.eq(CmsContent::getStatus, "已发布")
                .and(q -> q.isNull(CmsContent::getPublishedAt).or().le(CmsContent::getPublishedAt, now));
        return contentMapper.selectList(w);
    }

    // ==================== 首页 ====================
    @GetMapping({"/", "/index"})
    public void index(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        PortalSiteService.Site site = siteService.resolve(req);
        if (handleSpecial(site, req, resp)) return;
        Map<String, Object> m = baseModel(site, req);
        try {
            TenantContext.set(site.getTenantId());
            fillNav(m, site);
            LocalDateTime now = LocalDateTime.now();
            List<CmsBanner> banners = bannerMapper.selectList(new LambdaQueryWrapper<CmsBanner>()
                    .eq(CmsBanner::getPosition, "首页首屏").eq(CmsBanner::getEnabled, 1)
                    .and(q -> q.isNull(CmsBanner::getStartTime).or().le(CmsBanner::getStartTime, now))
                    .and(q -> q.isNull(CmsBanner::getEndTime).or().ge(CmsBanner::getEndTime, now))
                    .orderByAsc(CmsBanner::getSortNo).orderByAsc(CmsBanner::getId).last("LIMIT 6"));
            m.put("banners", banners);

            List<Activity> hot = activityMapper.selectList(new LambdaQueryWrapper<Activity>()
                    .in(Activity::getStatus, List.of("报名中", "报名截止", "进行中"))
                    .ge(Activity::getEndTime, now).orderByAsc(Activity::getStartTime).last("LIMIT 4"));
            m.put("hotActivities", hot);

            List<Venue> venues = venueMapper.selectList(new LambdaQueryWrapper<Venue>().eq(Venue::getStatus, "开放预约").orderByAsc(Venue::getId).last("LIMIT 4"));
            m.put("venues", venues);

            List<CmsContent> notices = contentMapper.selectList(new LambdaQueryWrapper<CmsContent>()
                    .eq(CmsContent::getStatus, "已发布").le(CmsContent::getPublishedAt, now)
                    .orderByDesc(CmsContent::getTopFlag).orderByDesc(CmsContent::getPublishedAt).last("LIMIT 6"));
            Map<Long, String> names = catNames();
            List<Map<String, Object>> noticeCards = new ArrayList<>();
            for (CmsContent c : notices) noticeCards.add(contentCard(c, names));
            m.put("notices", noticeCards);

            LocalDateTime monthStart = LocalDate.now().withDayOfMonth(1).atStartOfDay();
            long repairCount = repairOrderMapper.selectCount(new LambdaQueryWrapper<RepairOrder>().ge(RepairOrder::getCreatedAt, monthStart));
            List<Evaluation> evals = evaluationMapper.selectList(new LambdaQueryWrapper<Evaluation>().eq(Evaluation::getStatus, "已展示"));
            Integer satisfaction = null;
            if (!evals.isEmpty()) {
                double avg = evals.stream().filter(e -> e.getScore() != null).mapToInt(Evaluation::getScore).average().orElse(0);
                if (avg > 0) satisfaction = (int) Math.round(avg / 5.0 * 100);
            }
            long venueOpen = venueMapper.selectCount(new LambdaQueryWrapper<Venue>().eq(Venue::getStatus, "开放预约"));
            long activityOpen = activityMapper.selectCount(new LambdaQueryWrapper<Activity>().in(Activity::getStatus, List.of("报名中", "报名截止")));
            Map<String, Object> stats = new LinkedHashMap<>();
            stats.put("repairCount", repairCount);
            stats.put("satisfaction", satisfaction);
            stats.put("venueOpen", venueOpen);
            stats.put("activityOpen", activityOpen);
            m.put("stats", stats);
        } finally {
            TenantContext.clear();
        }
        render("portal/index", m, req, resp, site, "/");
    }

    // ==================== 服务大厅 ====================
    @GetMapping("/services")
    public void services(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        PortalSiteService.Site site = siteService.resolve(req);
        if (handleSpecial(site, req, resp)) return;
        Map<String, Object> m = baseModel(site, req);
        try {
            TenantContext.set(site.getTenantId());
            fillNav(m, site);
            CmsSinglePage page = singlePageMapper.selectOne(new LambdaQueryWrapper<CmsSinglePage>()
                    .eq(CmsSinglePage::getPageCode, "service-hall").eq(CmsSinglePage::getStatus, "已发布").last("LIMIT 1"));
            m.put("page", page);
            m.put("html", page == null ? "" : PortalXssCleaner.clean(page.getContent()));
            CmsCategory guideCat = categoryMapper.selectOne(new LambdaQueryWrapper<CmsCategory>().eq(CmsCategory::getPath, "/services").last("LIMIT 1"));
            List<CmsContent> guides = guideCat == null ? List.of() : publishedContents(new LambdaQueryWrapper<CmsContent>()
                    .eq(CmsContent::getCategoryId, guideCat.getId()).orderByDesc(CmsContent::getTopFlag).orderByDesc(CmsContent::getPublishedAt), 0);
            m.put("guides", guides);
        } finally {
            TenantContext.clear();
        }
        render("portal/services", m, req, resp, site, "/services");
    }

    // ==================== 单页 ====================
    private void singlePage(String code, String cachePath, HttpServletRequest req, HttpServletResponse resp) throws IOException {
        PortalSiteService.Site site = siteService.resolve(req);
        if (handleSpecial(site, req, resp)) return;
        Map<String, Object> m = baseModel(site, req);
        CmsSinglePage page;
        try {
            TenantContext.set(site.getTenantId());
            fillNav(m, site);
            page = singlePageMapper.selectOne(new LambdaQueryWrapper<CmsSinglePage>()
                    .eq(CmsSinglePage::getPageCode, code).eq(CmsSinglePage::getStatus, "已发布").last("LIMIT 1"));
            if (page != null) m.put("html", PortalXssCleaner.clean(page.getContent()));
        } finally {
            TenantContext.clear();
        }
        if (page == null) {
            notFound(req, resp, site, "该页面暂未发布");
            return;
        }
        m.put("page", page);
        String view = "contact".equals(code) ? "portal/page-contact" : "portal/page";
        render(view, m, req, resp, site, cachePath);
    }

    @GetMapping({"/about", "/contact", "/privacy", "/agreement", "/guides"})
    public void singlePages(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        String uri = req.getRequestURI();
        String code = switch (uri) {
            case "/about" -> "about";
            case "/contact" -> "contact";
            case "/privacy" -> "privacy";
            case "/agreement" -> "agreement";
            case "/guides" -> "guide";
            default -> "about";
        };
        singlePage(code, uri, req, resp);
    }

    @GetMapping("/p/{pageCode}")
    public void genericSinglePage(@PathVariable String pageCode, HttpServletRequest req, HttpServletResponse resp) throws IOException {
        if (!pageCode.matches("[a-z0-9\\-]{2,40}")) {
            notFound(req, resp, siteService.resolve(req), "页面地址不正确");
            return;
        }
        singlePage(pageCode, "/p/" + pageCode, req, resp);
    }

    // ==================== 内容栏目 / 文章 ====================
    private void renderCategory(CmsCategory category, String cachePath, HttpServletRequest req, HttpServletResponse resp,
                                PortalSiteService.Site site, int pageNo) throws IOException {
        Map<String, Object> m = baseModel(site, req);
        int size = 10;
        List<Map<String, Object>> cards = new ArrayList<>();
        long total = 0;
        try {
            TenantContext.set(site.getTenantId());
            fillNav(m, site);
            m.put("categories", categoryList());
            if (category == null) {
                m.put("category", Map.of("id", 0, "name", "栏目", "seoTitle", "", "seoDescription", ""));
                m.put("contents", cards);
                m.put("page", 1);
                m.put("totalPages", 0);
                m.put("total", 0L);
                render("portal/list", m, req, resp, site, null);
                return;
            }
            if (category.getIsExternal() != null && category.getIsExternal() == 1 && category.getExternalUrl() != null && !category.getExternalUrl().isBlank()) {
                resp.sendRedirect(category.getExternalUrl());
                return;
            }
            LocalDateTime now = LocalDateTime.now();
            Page<CmsContent> p = contentMapper.selectPage(new Page<>(Math.max(pageNo, 1), size), new LambdaQueryWrapper<CmsContent>()
                    .eq(CmsContent::getCategoryId, category.getId()).eq(CmsContent::getStatus, "已发布")
                    .and(q -> q.isNull(CmsContent::getPublishedAt).or().le(CmsContent::getPublishedAt, now))
                    .orderByDesc(CmsContent::getTopFlag).orderByDesc(CmsContent::getPublishedAt).orderByDesc(CmsContent::getId));
            Map<Long, String> names = catNames();
            for (CmsContent c : p.getRecords()) cards.add(contentCard(c, names));
            total = p.getTotal();
            Map<String, Object> cm = new LinkedHashMap<>();
            cm.put("id", category.getId());
            cm.put("name", category.getCategoryName());
            cm.put("seoTitle", category.getSeoTitle() == null ? "" : category.getSeoTitle());
            cm.put("seoDescription", category.getSeoDescription() == null ? "" : category.getSeoDescription());
            cm.put("seoKeywords", category.getSeoKeywords() == null ? "" : category.getSeoKeywords());
            m.put("category", cm);
        } finally {
            TenantContext.clear();
        }
        int totalPages = (int) Math.ceil(total / (double) size);
        m.put("contents", cards);
        m.put("page", Math.max(pageNo, 1));
        m.put("totalPages", totalPages);
        m.put("total", total);
        m.put("pageBase", "/category/" + category.getId());
        render("portal/list", m, req, resp, site, cachePath);
    }

    @GetMapping("/category/{id}")
    public void categoryById(@PathVariable Long id, @RequestParam(defaultValue = "1") int page, HttpServletRequest req, HttpServletResponse resp) throws IOException {
        PortalSiteService.Site site = siteService.resolve(req);
        if (handleSpecial(site, req, resp)) return;
        CmsCategory category;
        try {
            TenantContext.set(site.getTenantId());
            category = categoryMapper.selectById(id);
            if (category != null && Integer.valueOf(0).equals(category.getVisible()) && (category.getIsExternal() == null || category.getIsExternal() == 0)) {
                category = null;
            }
        } finally {
            TenantContext.clear();
        }
        if (category == null) {
            notFound(req, resp, site, "该栏目不存在");
            return;
        }
        renderCategory(category, "/category/" + id, req, resp, site, page);
    }

    @GetMapping({"/news", "/news/{sub}", "/campus"})
    public void categoryByPath(@PathVariable(required = false) String sub, @RequestParam(defaultValue = "1") int page,
                               HttpServletRequest req, HttpServletResponse resp) throws IOException {
        PortalSiteService.Site site = siteService.resolve(req);
        if (handleSpecial(site, req, resp)) return;
        String path = req.getRequestURI();
        CmsCategory category;
        try {
            TenantContext.set(site.getTenantId());
            category = categoryMapper.selectOne(new LambdaQueryWrapper<CmsCategory>().eq(CmsCategory::getPath, path).last("LIMIT 1"));
        } finally {
            TenantContext.clear();
        }
        if (category == null) {
            notFound(req, resp, site, "该栏目不存在");
            return;
        }
        renderCategory(category, path, req, resp, site, page);
    }

    @GetMapping("/article/{id}")
    public void article(@PathVariable Long id, HttpServletRequest req, HttpServletResponse resp) throws IOException {
        PortalSiteService.Site site = siteService.resolve(req);
        if (handleSpecial(site, req, resp)) return;
        Map<String, Object> m = baseModel(site, req);
        CmsContent c;
        String categoryName = "";
        List<Map<String, Object>> related = new ArrayList<>();
        try {
            TenantContext.set(site.getTenantId());
            fillNav(m, site);
            c = contentMapper.selectById(id);
            LocalDateTime now = LocalDateTime.now();
            if (c != null && ("已发布".equals(c.getStatus())) && (c.getPublishedAt() == null || !c.getPublishedAt().isAfter(now))) {
                CmsCategory cat = categoryMapper.selectById(c.getCategoryId());
                categoryName = cat == null ? "" : cat.getCategoryName();
                c.setViewCount((c.getViewCount() == null ? 0 : c.getViewCount()) + 1);
                contentMapper.updateById(c);
                List<CmsContent> others = contentMapper.selectList(new LambdaQueryWrapper<CmsContent>()
                        .eq(CmsContent::getCategoryId, c.getCategoryId()).eq(CmsContent::getStatus, "已发布").ne(CmsContent::getId, c.getId())
                        .orderByDesc(CmsContent::getPublishedAt).last("LIMIT 5"));
                Map<Long, String> names = catNames();
                for (CmsContent o : others) related.add(contentCard(o, names));
            } else {
                c = null;
            }
        } finally {
            TenantContext.clear();
        }
        if (c == null) {
            notFound(req, resp, site, "该文章不存在或已下线");
            return;
        }
        m.put("article", c);
        m.put("categoryName", categoryName);
        m.put("html", PortalXssCleaner.clean(c.getContent()));
        m.put("publishedAtText", c.getPublishedAt() == null ? "" : DT.format(c.getPublishedAt()));
        m.put("related", related);
        render("portal/article", m, req, resp, site, "/article/" + id);
    }

    // ==================== 场馆一览 ====================
    @GetMapping("/venues")
    public void venues(@RequestParam(required = false) String keyword, HttpServletRequest req, HttpServletResponse resp) throws IOException {
        PortalSiteService.Site site = siteService.resolve(req);
        if (handleSpecial(site, req, resp)) return;
        Map<String, Object> m = baseModel(site, req);
        try {
            TenantContext.set(site.getTenantId());
            fillNav(m, site);
            List<Venue> list = venueMapper.selectList(new LambdaQueryWrapper<Venue>()
                    .eq(Venue::getStatus, "开放预约")
                    .like(keyword != null && !keyword.isBlank(), Venue::getVenueName, keyword).orderByAsc(Venue::getId));
            m.put("venues", list);
            m.put("keyword", keyword == null ? "" : keyword);
        } finally {
            TenantContext.clear();
        }
        render("portal/venues", m, req, resp, site, keyword == null || keyword.isBlank() ? "/venues" : null);
    }

    @GetMapping("/venues/{id}")
    public void venueDetail(@PathVariable Long id, HttpServletRequest req, HttpServletResponse resp) throws IOException {
        PortalSiteService.Site site = siteService.resolve(req);
        if (handleSpecial(site, req, resp)) return;
        Map<String, Object> m = baseModel(site, req);
        Venue venue;
        List<Map<String, Object>> days = new ArrayList<>();
        try {
            TenantContext.set(site.getTenantId());
            fillNav(m, site);
            venue = venueMapper.selectById(id);
            if (venue != null) {
                LocalDate today = LocalDate.now();
                List<VenueSlot> slots = slotMapper.selectList(new LambdaQueryWrapper<VenueSlot>()
                        .eq(VenueSlot::getVenueId, id).between(VenueSlot::getSlotDate, today, today.plusDays(6))
                        .orderByAsc(VenueSlot::getSlotDate).orderByAsc(VenueSlot::getStartTime));
                Map<LocalDate, List<VenueSlot>> grouped = slots.stream().collect(Collectors.groupingBy(VenueSlot::getSlotDate, LinkedHashMap::new, Collectors.toList()));
                for (Map.Entry<LocalDate, List<VenueSlot>> e : grouped.entrySet()) {
                    Map<String, Object> day = new LinkedHashMap<>();
                    day.put("date", D.format(e.getKey()));
                    day.put("weekday", weekday(e.getKey().getDayOfWeek()));
                    List<Map<String, Object>> ss = new ArrayList<>();
                    for (VenueSlot s : e.getValue()) {
                        Map<String, Object> x = new LinkedHashMap<>();
                        x.put("slotNo", s.getSlotNo());
                        x.put("startTime", s.getStartTime());
                        x.put("endTime", s.getEndTime());
                        x.put("price", s.getPrice());
                        x.put("deposit", s.getDeposit());
                        x.put("status", s.getStatus());
                        ss.add(x);
                    }
                    day.put("slots", ss);
                    days.add(day);
                }
            }
        } finally {
            TenantContext.clear();
        }
        if (venue == null) {
            notFound(req, resp, site, "该场馆不存在");
            return;
        }
        m.put("venue", venue);
        m.put("days", days);
        render("portal/venue-detail", m, req, resp, site, "/venues/" + id);
    }

    private String weekday(DayOfWeek d) {
        return d.getDisplayName(TextStyle.FULL, Locale.CHINA);
    }

    // ==================== 活动公告 ====================
    @GetMapping("/activities")
    public void activities(@RequestParam(required = false) String keyword, @RequestParam(required = false) String status,
                           @RequestParam(defaultValue = "1") int page, HttpServletRequest req, HttpServletResponse resp) throws IOException {
        PortalSiteService.Site site = siteService.resolve(req);
        if (handleSpecial(site, req, resp)) return;
        Map<String, Object> m = baseModel(site, req);
        List<Activity> list;
        long total;
        try {
            TenantContext.set(site.getTenantId());
            fillNav(m, site);
            Page<Activity> p = activityMapper.selectPage(new Page<>(Math.max(page, 1), 9), new LambdaQueryWrapper<Activity>()
                    .in(Activity::getStatus, PUBLIC_ACTIVITY_STATUS)
                    .eq(status != null && !status.isBlank(), Activity::getStatus, status)
                    .like(keyword != null && !keyword.isBlank(), Activity::getActivityName, keyword)
                    .orderByDesc(Activity::getStartTime));
            list = p.getRecords();
            total = p.getTotal();
        } finally {
            TenantContext.clear();
        }
        m.put("activities", list);
        m.put("keyword", keyword == null ? "" : keyword);
        m.put("status", status == null ? "" : status);
        m.put("page", Math.max(page, 1));
        m.put("totalPages", (int) Math.ceil(total / 9.0));
        m.put("total", total);
        m.put("pageBase", "/activities");
        render("portal/activities", m, req, resp, site, (keyword == null || keyword.isBlank()) && (status == null || status.isBlank()) && page <= 1 ? "/activities" : null);
    }

    @GetMapping("/activities/{id}")
    public void activityDetail(@PathVariable Long id, HttpServletRequest req, HttpServletResponse resp) throws IOException {
        PortalSiteService.Site site = siteService.resolve(req);
        if (handleSpecial(site, req, resp)) return;
        Map<String, Object> m = baseModel(site, req);
        Activity a;
        try {
            TenantContext.set(site.getTenantId());
            fillNav(m, site);
            a = activityMapper.selectById(id);
            if (a != null && !PUBLIC_ACTIVITY_STATUS.contains(a.getStatus())) a = null;
        } finally {
            TenantContext.clear();
        }
        if (a == null) {
            notFound(req, resp, site, "该活动不存在或未发布");
            return;
        }
        int quota = a.getQuota() == null || a.getQuota() <= 0 ? 1 : a.getQuota();
        int signup = a.getSignupCount() == null ? 0 : a.getSignupCount();
        m.put("activity", a);
        m.put("signupRate", Math.min(100, (int) Math.round(signup * 100.0 / quota)));
        m.put("startText", a.getStartTime() == null ? "" : DT.format(a.getStartTime()));
        m.put("endText", a.getEndTime() == null ? "" : DT.format(a.getEndTime()));
        m.put("deadlineText", a.getSignupDeadline() == null ? "" : DT.format(a.getSignupDeadline()));
        render("portal/activity-detail", m, req, resp, site, "/activities/" + id);
    }

    // ==================== 失物招领（公开） ====================
    @GetMapping("/lost")
    public void lost(@RequestParam(required = false) String keyword, @RequestParam(required = false) String itemType,
                     @RequestParam(defaultValue = "1") int page, HttpServletRequest req, HttpServletResponse resp) throws IOException {
        PortalSiteService.Site site = siteService.resolve(req);
        if (handleSpecial(site, req, resp)) return;
        Map<String, Object> m = baseModel(site, req);
        List<LostItem> list;
        long total;
        try {
            TenantContext.set(site.getTenantId());
            fillNav(m, site);
            Page<LostItem> p = lostItemMapper.selectPage(new Page<>(Math.max(page, 1), 10), new LambdaQueryWrapper<LostItem>()
                    .eq(LostItem::getStatus, "已发布")
                    .eq(itemType != null && !itemType.isBlank(), LostItem::getItemType, itemType)
                    .and(keyword != null && !keyword.isBlank(), q -> q.like(LostItem::getItemName, keyword).or().like(LostItem::getDescription, keyword).or().like(LostItem::getLocation, keyword))
                    .orderByDesc(LostItem::getCreatedAt));
            list = p.getRecords();
            total = p.getTotal();
        } finally {
            TenantContext.clear();
        }
        m.put("items", list);
        m.put("keyword", keyword == null ? "" : keyword);
        m.put("itemType", itemType == null ? "" : itemType);
        m.put("page", Math.max(page, 1));
        m.put("totalPages", (int) Math.ceil(total / 10.0));
        m.put("total", total);
        m.put("pageBase", "/lost");
        render("portal/lost", m, req, resp, site, (keyword == null || keyword.isBlank()) && (itemType == null || itemType.isBlank()) && page <= 1 ? "/lost" : null);
    }

    @GetMapping("/lost/{id}")
    public void lostDetail(@PathVariable Long id, HttpServletRequest req, HttpServletResponse resp) throws IOException {
        PortalSiteService.Site site = siteService.resolve(req);
        if (handleSpecial(site, req, resp)) return;
        Map<String, Object> m = baseModel(site, req);
        LostItem item;
        List<String> photos = new ArrayList<>();
        try {
            TenantContext.set(site.getTenantId());
            fillNav(m, site);
            item = lostItemMapper.selectById(id);
            if (item != null && !"已发布".equals(item.getStatus())) item = null;
            if (item != null && item.getPhotos() != null && !item.getPhotos().isBlank()) {
                try {
                    photos = objectMapper.readValue(item.getPhotos(), new TypeReference<List<String>>() {
                    });
                } catch (Exception ignored) {
                }
            }
        } finally {
            TenantContext.clear();
        }
        if (item == null) {
            notFound(req, resp, site, "该启事不存在或已关闭");
            return;
        }
        m.put("item", item);
        m.put("photos", photos);
        m.put("createdText", item.getCreatedAt() == null ? "" : DT.format(item.getCreatedAt()));
        render("portal/lost-detail", m, req, resp, site, "/lost/" + id);
    }

    // ==================== 在线留言 ====================
    private void prepareMessageModel(Map<String, Object> m, PortalSiteService.Site site) {
        fillNav(m, site);
        m.put("captcha", captchaService.create(leadService.captchaScope(site.getTenantId())));
        m.put("categories", categoryList());
        m.put("leadTypes", List.of("咨询", "建议", "投诉", "报修", "表扬", "其他"));
    }

    @GetMapping("/message")
    public void messagePage(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        PortalSiteService.Site site = siteService.resolve(req);
        if (handleSpecial(site, req, resp)) return;
        Map<String, Object> m = baseModel(site, req);
        try {
            TenantContext.set(site.getTenantId());
            prepareMessageModel(m, site);
        } finally {
            TenantContext.clear();
        }
        m.put("form", new HashMap<String, String>());
        render("portal/message", m, req, resp, site, null);
    }

    @PostMapping("/message")
    public void messageSubmit(@RequestParam Map<String, String> form, HttpServletRequest req, HttpServletResponse resp) throws IOException {
        PortalSiteService.Site site = siteService.resolve(req);
        if (handleSpecial(site, req, resp)) return;
        Map<String, Object> m = baseModel(site, req);
        String error = null;
        try {
            TenantContext.set(site.getTenantId());
            prepareMessageModel(m, site);
            leadService.verifyCaptcha(site.getTenantId(), form.get("captchaId"), form.get("captchaCode"));
            Map<String, Object> result = leadService.submit(form.get("leadName"), form.get("phone"), form.get("leadType"), form.get("content"), "/message");
            m.put("success", result.get("message"));
            m.put("feedbackNo", result.get("feedbackNo"));
            m.put("queryCode", result.get("queryCode"));
        } catch (BizException e) {
            error = e.getMessage();
        } catch (Exception e) {
            error = "提交未成功，请稍后重试或联系学校服务电话";
        } finally {
            TenantContext.clear();
        }
        if ("图形验证码错误或已过期，请刷新后重试".equals(error)) {
            // 验证码已失效，重新生成
            try {
                TenantContext.set(site.getTenantId());
                prepareMessageModel(m, site);
            } finally {
                TenantContext.clear();
            }
        }
        m.put("error", error);
        m.put("form", form);
        render("portal/message", m, req, resp, site, null);
    }

    // ==================== 站内搜索 ====================
    @GetMapping("/search")
    public void search(@RequestParam(required = false) String keyword, HttpServletRequest req, HttpServletResponse resp) throws IOException {
        PortalSiteService.Site site = siteService.resolve(req);
        if (handleSpecial(site, req, resp)) return;
        Map<String, Object> m = baseModel(site, req);
        List<Map<String, Object>> cards = new ArrayList<>();
        List<CmsSinglePage> pages = new ArrayList<>();
        long total = 0;
        try {
            TenantContext.set(site.getTenantId());
            fillNav(m, site);
            m.put("categories", categoryList());
            if (keyword != null && !keyword.isBlank()) {
                LocalDateTime now = LocalDateTime.now();
                Page<CmsContent> p = contentMapper.selectPage(new Page<>(1, 20), new LambdaQueryWrapper<CmsContent>()
                        .eq(CmsContent::getStatus, "已发布")
                        .and(q -> q.isNull(CmsContent::getPublishedAt).or().le(CmsContent::getPublishedAt, now))
                        .and(q -> q.like(CmsContent::getTitle, keyword).or().like(CmsContent::getSummary, keyword).or().like(CmsContent::getContent, keyword))
                        .orderByDesc(CmsContent::getPublishedAt));
                Map<Long, String> names = catNames();
                for (CmsContent c : p.getRecords()) cards.add(contentCard(c, names));
                total = p.getTotal();
                pages = singlePageMapper.selectList(new LambdaQueryWrapper<CmsSinglePage>().eq(CmsSinglePage::getStatus, "已发布")
                        .and(q -> q.like(CmsSinglePage::getTitle, keyword).or().like(CmsSinglePage::getContent, keyword)).last("LIMIT 10"));
            }
        } finally {
            TenantContext.clear();
        }
        m.put("keyword", keyword == null ? "" : keyword);
        m.put("contents", cards);
        m.put("pages", pages);
        m.put("total", total + pages.size());
        render("portal/search", m, req, resp, site, null);
    }

    // ==================== sitemap / robots ====================
    private String baseUrl(PortalSiteService.Site site, HttpServletRequest req) {
        String scheme = req.getHeader("X-Forwarded-Proto");
        if (scheme == null || scheme.isBlank()) scheme = req.getScheme();
        String host = site.getHost();
        if (host == null || host.isBlank() || "localhost".equals(host) || "127.0.0.1".equals(host)) {
            host = site.getMainDomain().isBlank() ? "localhost" : site.getMainDomain();
            scheme = "https";
        }
        return scheme + "://" + host;
    }

    @GetMapping("/sitemap.xml")
    public void sitemap(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        PortalSiteService.Site site = siteService.resolve(req);
        if (handleSpecial(site, req, resp)) return;
        List<String> urls = new ArrayList<>();
        LocalDateTime now = LocalDateTime.now();
        try {
            TenantContext.set(site.getTenantId());
            urls.add("/");
            for (CmsSinglePage sp : singlePageMapper.selectList(new LambdaQueryWrapper<CmsSinglePage>().eq(CmsSinglePage::getStatus, "已发布"))) {
                String p = switch (sp.getPageCode()) {
                    case "about" -> "/about";
                    case "contact" -> "/contact";
                    case "privacy" -> "/privacy";
                    case "agreement" -> "/agreement";
                    case "guide" -> "/guides";
                    case "service-hall" -> "/services";
                    default -> "/p/" + sp.getPageCode();
                };
                urls.add(p);
            }
            urls.add("/venues");
            urls.add("/activities");
            urls.add("/lost");
            urls.add("/message");
            for (CmsCategory c : categoryMapper.selectList(new LambdaQueryWrapper<CmsCategory>().eq(CmsCategory::getVisible, 1))) {
                if (c.getIsExternal() != null && c.getIsExternal() == 1) continue;
                if (c.getBoundTemplate() != null && !"单页".equals(c.getBoundTemplate())) urls.add("/category/" + c.getId());
            }
            for (CmsContent c : contentMapper.selectList(new LambdaQueryWrapper<CmsContent>().eq(CmsContent::getStatus, "已发布")
                    .and(q -> q.isNull(CmsContent::getPublishedAt).or().le(CmsContent::getPublishedAt, now)))) {
                urls.add("/article/" + c.getId());
            }
            for (Venue v : venueMapper.selectList(new LambdaQueryWrapper<Venue>().eq(Venue::getStatus, "开放预约"))) urls.add("/venues/" + v.getId());
            for (Activity a : activityMapper.selectList(new LambdaQueryWrapper<Activity>().in(Activity::getStatus, PUBLIC_ACTIVITY_STATUS))) urls.add("/activities/" + a.getId());
            for (LostItem l : lostItemMapper.selectList(new LambdaQueryWrapper<LostItem>().eq(LostItem::getStatus, "已发布"))) urls.add("/lost/" + l.getId());
        } finally {
            TenantContext.clear();
        }
        String base = baseUrl(site, req);
        StringBuilder sb = new StringBuilder("<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n<urlset xmlns=\"http://www.sitemaps.org/schemas/sitemap/0.9\">\n");
        for (String u : urls) {
            sb.append("  <url><loc>").append(base).append(u).append("</loc></url>\n");
        }
        sb.append("</urlset>\n");
        resp.setStatus(200);
        resp.setCharacterEncoding("UTF-8");
        resp.setContentType("application/xml;charset=UTF-8");
        resp.getWriter().write(sb.toString());
    }

    @GetMapping("/robots.txt")
    public void robots(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        PortalSiteService.Site site = siteService.resolve(req);
        if (handleSpecial(site, req, resp)) return;
        String base = baseUrl(site, req);
        String rule = site.getRobotsRule() == null || site.getRobotsRule().isBlank()
                ? "User-agent: *\nDisallow: /tenant/\nDisallow: /platform/\nDisallow: /api/\nAllow: /"
                : site.getRobotsRule();
        StringBuilder sb = new StringBuilder();
        for (String line : rule.split("\\r?\\n")) {
            if (line.trim().toLowerCase().startsWith("sitemap:")) {
                continue; // 统一由系统追加绝对地址的 Sitemap 行
            }
            sb.append(line.trim()).append('\n');
        }
        sb.append("Sitemap: ").append(base).append("/sitemap.xml\n");
        resp.setStatus(200);
        resp.setCharacterEncoding("UTF-8");
        resp.setContentType("text/plain;charset=UTF-8");
        resp.getWriter().write(sb.toString());
    }

    @GetMapping("/404")
    public void page404(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        notFound(req, resp, siteService.resolve(req), "您访问的页面不存在或已搬迁，请返回首页继续浏览");
    }
}
