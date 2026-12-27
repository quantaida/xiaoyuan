package com.quantaida.campus.module.portal.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.quantaida.campus.common.TenantContext;
import com.quantaida.campus.module.portal.entity.CmsSeo;
import com.quantaida.campus.module.portal.mapper.CmsSeoMapper;
import com.quantaida.campus.module.system.entity.SysMenu;
import com.quantaida.campus.module.system.mapper.SysMenuMapper;
import com.quantaida.campus.module.tenant.entity.PlatformParam;
import com.quantaida.campus.module.tenant.entity.PlatformPortalConfig;
import com.quantaida.campus.module.tenant.entity.PlatformTenant;
import com.quantaida.campus.module.tenant.entity.PlatformTenantDomain;
import com.quantaida.campus.module.tenant.mapper.PlatformParamMapper;
import com.quantaida.campus.module.tenant.mapper.PlatformPortalConfigMapper;
import com.quantaida.campus.module.tenant.mapper.PlatformTenantDomainMapper;
import com.quantaida.campus.module.tenant.mapper.PlatformTenantMapper;
import jakarta.servlet.http.HttpServletRequest;
import lombok.Data;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.TimeUnit;

/**
 * 门户站点解析：Host → 平台/学校 → 品牌 + 内容；缓存 key 统一 portal:{host}:{path}。
 */
@Service
@RequiredArgsConstructor
public class PortalSiteService {
    private final PlatformPortalConfigMapper portalConfigMapper;
    private final PlatformTenantMapper tenantMapper;
    private final PlatformTenantDomainMapper domainMapper;
    private final PlatformParamMapper platformParamMapper;
    private final CmsSeoMapper seoMapper;
    private final SysMenuMapper menuMapper;
    private final StringRedisTemplate redis;

    @Value("${campus.portal-base-domain:quantaida.cloud}")
    private String configSuffix;

    @Data
    public static class Site {
        private Long tenantId = 0L;
        private String host = "";
        private boolean platform = true;
        private boolean paused = false;
        private boolean blocked = false;
        private String pausedMessage = "";
        private String schoolName = "";
        private String logo = "/img/logo.svg";
        private String brandColor = "#1F6FEB";
        private String contactPhone = "";
        private String contactEmail = "";
        private String address = "";
        private String icpNo = "";
        private String seoTitle = "";
        private String seoKeywords = "";
        private String seoDescription = "";
        private String shareImage = "/img/banner.svg";
        private String robotsRule = "";
        private String analyticsCode = "";
        private String verificationCode = "";
        private String mainDomain = "";
        private String suffix = "";
    }

    public String platformParam(String key) {
        PlatformParam p = platformParamMapper.selectOne(new LambdaQueryWrapper<PlatformParam>()
                .eq(PlatformParam::getParamKey, key).last("LIMIT 1"));
        return p == null || p.getParamValue() == null ? "" : p.getParamValue().trim();
    }

    public String mainDomain() {
        String d = platformParam("portal.main_domain");
        return d.isBlank() ? ("www." + configSuffix) : d;
    }

    public String tenantSuffix() {
        String d = platformParam("portal.tenant_suffix");
        return d.isBlank() ? configSuffix : d;
    }

    public String requestHost(HttpServletRequest request) {
        String override = request.getHeader("X-Portal-Host");
        String host;
        if (override != null && !override.isBlank()) {
            host = override;
        } else {
            String fwd = request.getHeader("X-Forwarded-Host");
            host = fwd != null && !fwd.isBlank() ? fwd.split(",")[0].trim() : request.getServerName();
        }
        if (host == null) {
            host = "";
        }
        host = host.trim().toLowerCase();
        int colon = host.indexOf(':');
        if (colon > 0) {
            host = host.substring(0, colon);
        }
        return host;
    }

    /** 解析当前请求对应的站点（不抛异常，未知域名回落平台门户）。 */
    public Site resolve(HttpServletRequest request) {
        String host = requestHost(request);
        Site site = new Site();
        site.setHost(host);
        String main = mainDomain();
        String suffix = tenantSuffix();
        site.setMainDomain(main);
        site.setSuffix(suffix);

        String blacklist = platformParam("portal.domain_blacklist");
        if (!blacklist.isBlank()) {
            for (String b : blacklist.split("[,，\\s]+")) {
                if (!b.isBlank() && host.equalsIgnoreCase(b.trim())) {
                    site.setBlocked(true);
                    fillBrand(site, 0L, "校园综合服务平台");
                    return site;
                }
            }
        }

        boolean local = host.isBlank() || "localhost".equals(host) || "127.0.0.1".equals(host) || "0:0:0:0:0:0:0:1".equals(host);
        if (local || host.equalsIgnoreCase(main) || host.equalsIgnoreCase("www." + suffix)) {
            fillBrand(site, 0L, "校园综合服务平台");
            return site;
        }

        Long tenantId = null;
        // 1) 学校域名表（仅已启用且校验通过）
        PlatformTenantDomain domain = domainMapper.selectOne(new LambdaQueryWrapper<PlatformTenantDomain>()
                .eq(PlatformTenantDomain::getDomain, host).last("LIMIT 1"));
        if (domain != null) {
            if (Integer.valueOf(1).equals(domain.getEnabled()) && isVerified(domain.getVerifyStatus())) {
                tenantId = domain.getTenantId();
            }
        }
        // 2) 二级域名：{前缀}.{平台主域名后缀}
        if (tenantId == null && host.endsWith("." + suffix)) {
            String prefix = host.substring(0, host.length() - suffix.length() - 1);
            if (!prefix.contains(".") && !prefix.isBlank()) {
                tenantId = matchTenantByPrefix(prefix);
            }
        }
        if (tenantId == null) {
            fillBrand(site, 0L, "校园综合服务平台");
            return site;
        }
        PlatformTenant tenant = tenantMapper.selectById(tenantId);
        if (tenant == null) {
            fillBrand(site, 0L, "校园综合服务平台");
            return site;
        }
        site.setPlatform(false);
        site.setTenantId(tenantId);
        if ("停用".equals(tenant.getStatus()) || "到期".equals(tenant.getStatus())) {
            site.setPaused(true);
            site.setPausedMessage("该校服务已暂停");
            site.setSchoolName(tenant.getSchoolName());
            return site;
        }
        fillBrand(site, tenantId, tenant.getSchoolName());
        return site;
    }

    private boolean isVerified(String status) {
        return "通过".equals(status) || "已验证".equals(status) || "已通过".equals(status);
    }

    private Long matchTenantByPrefix(String prefix) {
        List<PlatformTenant> all = tenantMapper.selectList(new LambdaQueryWrapper<>());
        for (PlatformTenant t : all) {
            String code = t.getTenantCode() == null ? "" : t.getTenantCode().toLowerCase();
            if (code.equals(prefix) || code.equals("t_" + prefix) || code.startsWith("t_" + prefix + "_")) {
                return t.getId();
            }
        }
        return null;
    }

    private void fillBrand(Site site, Long tenantId, String fallbackName) {
        PlatformPortalConfig cfg = tenantId != null && tenantId > 0
                ? portalConfigMapper.selectOne(new LambdaQueryWrapper<PlatformPortalConfig>()
                .eq(PlatformPortalConfig::getOwnerType, "SCHOOL").eq(PlatformPortalConfig::getTenantId, tenantId).last("LIMIT 1"))
                : null;
        if (cfg == null) {
            cfg = portalConfigMapper.selectOne(new LambdaQueryWrapper<PlatformPortalConfig>()
                    .eq(PlatformPortalConfig::getOwnerType, "PLATFORM").last("LIMIT 1"));
        }
        if (cfg != null) {
            site.setLogo(blankTo(cfg.getLogo(), "/img/logo.svg"));
            site.setBrandColor(blankTo(cfg.getBrandColor(), "#1F6FEB"));
            site.setSchoolName(blankTo(cfg.getSchoolName(), fallbackName));
            site.setContactPhone(blankTo(cfg.getContactPhone(), ""));
            site.setContactEmail(blankTo(cfg.getContactEmail(), ""));
            site.setAddress(blankTo(cfg.getAddress(), ""));
            site.setIcpNo(blankTo(cfg.getIcpNo(), ""));
            site.setSeoTitle(blankTo(cfg.getSeoTitle(), fallbackName));
            site.setSeoKeywords(blankTo(cfg.getSeoKeywords(), ""));
            site.setSeoDescription(blankTo(cfg.getSeoDescription(), ""));
            if (site.getIcpNo().isBlank() && tenantId == 0L) {
                site.setIcpNo(platformParam("platform.icp_no"));
            }
            if (site.getContactPhone().isBlank() && tenantId == 0L) {
                site.setContactPhone(platformParam("platform.service_phone"));
            }
        } else {
            site.setSchoolName(fallbackName);
        }
        // SEO 表（发布/下线/改标题时 evictTenant 清缓存）；cms_seo 属于租户表，需临时设置租户上下文
        CmsSeo seo = null;
        if (tenantId != null && tenantId > 0) {
            try {
                TenantContext.set(tenantId);
                seo = seoMapper.selectOne(new LambdaQueryWrapper<CmsSeo>().eq(CmsSeo::getTenantId, tenantId).last("LIMIT 1"));
            } finally {
                TenantContext.clear();
            }
        }
        if (seo != null) {
            site.setSeoTitle(blankTo(site.getSeoTitle(), blankTo(seo.getDefaultTitle(), site.getSchoolName())));
            if (site.getSeoKeywords().isBlank()) {
                site.setSeoKeywords(blankTo(seo.getDefaultKeywords(), ""));
            }
            if (site.getSeoDescription().isBlank()) {
                site.setSeoDescription(blankTo(seo.getDefaultDescription(), ""));
            }
            site.setShareImage(blankTo(seo.getDefaultShareImage(), "/img/banner.svg"));
            site.setRobotsRule(blankTo(seo.getRobotsRule(), defaultRobots()));
            site.setAnalyticsCode(blankTo(seo.getAnalyticsCode(), ""));
            site.setVerificationCode(blankTo(seo.getVerificationCode(), ""));
        } else {
            site.setRobotsRule(defaultRobots());
        }
    }

    private String defaultRobots() {
        return "User-agent: *\nDisallow: /tenant/\nDisallow: /platform/\nDisallow: /api/\nAllow: /\nSitemap: /sitemap.xml";
    }

    private String blankTo(String v, String fallback) {
        return v == null || v.isBlank() ? fallback : v;
    }

    /** 顶部导航（PORTAL 终端菜单，按租户区分，平台为 0）。 */
    public List<Map<String, Object>> navs(Long tenantId) {
        Long prev = TenantContext.get();
        List<SysMenu> menus;
        try {
            TenantContext.set(tenantId == null ? 0L : tenantId);
            menus = menuMapper.selectList(new LambdaQueryWrapper<SysMenu>()
                    .eq(SysMenu::getTerminal, "PORTAL").eq(SysMenu::getVisible, 1).eq(SysMenu::getParentId, 0L)
                    .orderByAsc(SysMenu::getSortNo));
        } finally {
            TenantContext.set(prev);
        }
        List<Map<String, Object>> out = new ArrayList<>();
        for (SysMenu m : menus) {
            Map<String, Object> n = new LinkedHashMap<>();
            n.put("name", m.getMenuName());
            String path = m.getPath() == null ? "/" : m.getPath();
            if ("外链".equals(m.getLinkType()) && m.getLinkUrl() != null && !m.getLinkUrl().isBlank()) {
                path = m.getLinkUrl();
                n.put("external", true);
            } else {
                n.put("external", false);
            }
            n.put("path", path);
            n.put("sortNo", m.getSortNo());
            out.add(n);
        }
        out.sort(Comparator.comparingInt(o -> ((Number) o.get("sortNo")).intValue()));
        return out;
    }

    /** 站点可访问的主机名（用于 sitemap / 缓存清理）。 */
    public List<String> hostsOf(Long tenantId) {
        List<String> hosts = new ArrayList<>();
        String suffix = tenantSuffix();
        String main = mainDomain();
        if (tenantId == null || tenantId == 0L) {
            hosts.add(main);
            hosts.add("www." + suffix);
            return hosts;
        }
        PlatformTenant t = tenantMapper.selectById(tenantId);
        if (t != null && t.getTenantCode() != null) {
            String code = t.getTenantCode().toLowerCase();
            hosts.add(code + "." + suffix);
            if (code.startsWith("t_")) {
                String rest = code.substring(2);
                int idx = rest.indexOf('_');
                if (idx > 0) {
                    hosts.add(rest.substring(0, idx) + "." + suffix);
                }
            }
        }
        for (PlatformTenantDomain d : domainMapper.selectList(new LambdaQueryWrapper<PlatformTenantDomain>()
                .eq(PlatformTenantDomain::getTenantId, tenantId))) {
            if (Integer.valueOf(1).equals(d.getEnabled()) && isVerified(d.getVerifyStatus())) {
                hosts.add(d.getDomain());
            }
        }
        return hosts;
    }

    /** 缓存读取：portal:{host}:{path} */
    public String cacheGet(String host, String path) {
        try {
            return redis.opsForValue().get("portal:" + host + ":" + path);
        } catch (Exception e) {
            return null;
        }
    }

    public void cachePut(String host, String path, String html, long ttlSeconds) {
        try {
            redis.opsForValue().set("portal:" + host + ":" + path, html, ttlSeconds, TimeUnit.SECONDS);
        } catch (Exception ignored) {
        }
    }

    public void evictHosts(List<String> hosts) {
        try {
            Set<String> keys = redis.keys("portal:*");
            if (keys == null || keys.isEmpty()) {
                return;
            }
            List<String> lowerHosts = hosts == null ? List.of() : hosts.stream().map(String::toLowerCase).toList();
            for (String k : keys) {
                for (String h : lowerHosts) {
                    if (k.startsWith("portal:" + h + ":")) {
                        redis.delete(k);
                        break;
                    }
                }
            }
        } catch (Exception ignored) {
        }
    }

    public void evictTenant(Long tenantId) {
        evictHosts(hostsOf(tenantId));
        try {
            Set<String> keys = redis.keys("portal:*");
            if (keys != null) {
                for (String k : keys) {
                    redis.delete(k);
                }
            }
        } catch (Exception ignored) {
        }
    }
}
