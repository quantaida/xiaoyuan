package com.quantaida.campus.module.flea.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.quantaida.campus.common.*;
import com.quantaida.campus.module.flea.entity.*;
import com.quantaida.campus.module.flea.mapper.*;
import com.quantaida.campus.module.system.entity.SysUser;
import com.quantaida.campus.module.system.mapper.SysUserMapper;
import com.quantaida.campus.module.system.service.NotificationService;
import com.quantaida.campus.module.system.service.ParamService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.*;

@Service
@RequiredArgsConstructor
public class FleaService {
    private static final List<String> DEFAULT_FORBIDDEN = List.of("管制刀具", "处方药", "电子烟", "代写代考", "账号买卖", "电动车电池", "香烟", "仿真枪", "迷药");
    private final FleaItemMapper itemMapper;
    private final FleaMessageMapper messageMapper;
    private final FleaReportMapper reportMapper;
    private final ForbiddenWordMapper wordMapper;
    private final SysUserMapper userMapper;
    private final NotificationService notificationService;
    private final ParamService paramService;

    private boolean isOps(LoginUser u) {
        return List.of("学校管理员", "平台运营").contains(u.getUserType());
    }

    private void notifyOps(String node, String title, String content, String bizNo) {
        List<SysUser> admins = userMapper.selectList(new LambdaQueryWrapper<SysUser>().in(SysUser::getUserType, List.of("学校管理员", "平台运营")).eq(SysUser::getStatus, 1));
        notificationService.notify(node, title, admins.stream().map(SysUser::getId).toList(), Map.of("内容", content), bizNo);
    }

    public FleaItem require(Long id) {
        FleaItem item = itemMapper.selectById(id);
        if (item == null) throw BizException.notFound("闲置物品不存在");
        return item;
    }

    private String checkForbidden(String text) {
        if (text == null) return null;
        for (String w : DEFAULT_FORBIDDEN) if (text.contains(w)) return w;
        for (ForbiddenWord w : wordMapper.selectList(new LambdaQueryWrapper<ForbiddenWord>().eq(ForbiddenWord::getEnabled, 1))) {
            if (w.getWord() != null && !w.getWord().isBlank() && text.contains(w.getWord())) return w.getWord();
        }
        return null;
    }

    @Transactional
    public Map<String, Object> publish(Map<String, Object> req) {
        LoginUser u = AuthContext.require();
        if (List.of("维修师傅", "跑腿接单员").contains(u.getUserType()) && !u.getRoleNames().contains("学生") && !u.getRoleNames().contains("教职工")) {
            throw BizException.of("当前账号身份不可发布闲置物品");
        }
        int daily = paramService.getInt("business.flea.dailyLimit", 5);
        long today = itemMapper.selectCount(new LambdaQueryWrapper<FleaItem>().eq(FleaItem::getPublisherId, u.getUserId())
                .ge(FleaItem::getCreatedAt, LocalDate.now().atStartOfDay()));
        if (today >= daily) throw BizException.of("今日发布已达上限（" + daily + " 条），请明天再试");
        String title = str(req.get("title"));
        if (title == null || title.isBlank()) throw BizException.of("请填写物品标题");
        if (title.length() > 30) throw BizException.of("标题不能超过 30 字");
        String category = str(req.get("category"));
        if (category == null || category.isBlank()) throw BizException.of("请选择物品分类");
        if (str(req.get("conditionLevel")) == null || str(req.get("conditionLevel")).isBlank()) throw BizException.of("请选择成色");
        BigDecimal price = dec(req.get("price"));
        if (price == null || price.compareTo(BigDecimal.ZERO) < 0) throw BizException.of("请填写正确的价格（不小于 0）");
        String images = json(req.get("images"));
        if (images == null || images.isBlank() || "[]".equals(images)) throw BizException.of("请至少上传 1 张物品图片");
        if (req.get("images") instanceof Collection<?> c && (c.isEmpty() || c.size() > 9)) throw BizException.of("图片需上传 1 到 9 张");
        if (str(req.get("tradeLocation")) == null || str(req.get("tradeLocation")).isBlank()) throw BizException.of("请填写交易地点");
        String description = str(req.get("description"));
        String hit = checkForbidden(title + " " + (description == null ? "" : description));
        if (hit != null) throw BizException.of("内容包含违禁词「" + hit + "」，请修改后再提交");
        FleaItem item = new FleaItem();
        item.setTenantId(TenantContext.get());
        item.setTitle(title);
        item.setCategory(category);
        item.setConditionLevel(str(req.get("conditionLevel")));
        item.setPrice(price);
        item.setOriginalPrice(req.get("originalPrice") == null || String.valueOf(req.get("originalPrice")).isBlank() ? null : dec(req.get("originalPrice")));
        item.setImages(images);
        item.setCampusName(strOr(req.get("campusName"), "主校区"));
        item.setTradeLocation(str(req.get("tradeLocation")));
        item.setDescription(description);
        item.setContactPublic(Integer.valueOf(1).equals(iv(req.get("contactPublic"))) ? 1 : 0);
        SysUser me = userMapper.selectById(u.getUserId());
        item.setContactPhone(strOr(req.get("contactPhone"), me == null ? "" : me.getPhone()));
        item.setPublisherId(u.getUserId());
        item.setPublisherName(u.getRealName());
        item.setStatus("待审核");
        item.setViolationCount(0);
        item.setViewCount(0);
        item.setCreatedAt(LocalDateTime.now());
        item.setUpdatedAt(LocalDateTime.now());
        item.setDeleted(0);
        itemMapper.insert(item);
        notifyOps("flea-submitted", "闲置物品待审核", "物品「" + title + "」待审核", "FLEA" + item.getId());
        return Map.of("id", item.getId(), "status", item.getStatus(), "message", "提交成功，等待平台运营审核");
    }

    @Transactional
    public void edit(Long id, Map<String, Object> req) {
        FleaItem item = require(id);
        LoginUser u = AuthContext.require();
        if (!Objects.equals(item.getPublisherId(), u.getUserId())) throw BizException.forbidden("仅发布人可以编辑");
        if (!List.of("待审核", "已驳回", "在售").contains(item.getStatus())) throw BizException.of("该物品当前状态为「" + item.getStatus() + "」，不能编辑");
        String title = req.get("title") == null ? item.getTitle() : str(req.get("title"));
        String description = req.get("description") == null ? item.getDescription() : str(req.get("description"));
        if (title == null || title.isBlank() || title.length() > 30) throw BizException.of("标题必填且不能超过 30 字");
        String hit = checkForbidden(title + " " + (description == null ? "" : description));
        if (hit != null) throw BizException.of("内容包含违禁词「" + hit + "」，请修改后再提交");
        if (req.get("images") != null) {
            String images = json(req.get("images"));
            if (images == null || images.isBlank() || "[]".equals(images)) throw BizException.of("请至少上传 1 张物品图片");
            item.setImages(images);
        }
        if (req.get("price") != null) {
            BigDecimal price = dec(req.get("price"));
            if (price == null || price.compareTo(BigDecimal.ZERO) < 0) throw BizException.of("请填写正确的价格");
            item.setPrice(price);
        }
        item.setTitle(title);
        item.setDescription(description);
        if (req.get("category") != null) item.setCategory(str(req.get("category")));
        if (req.get("conditionLevel") != null) item.setConditionLevel(str(req.get("conditionLevel")));
        if (req.get("tradeLocation") != null) item.setTradeLocation(str(req.get("tradeLocation")));
        if (req.get("originalPrice") != null && !String.valueOf(req.get("originalPrice")).isBlank()) item.setOriginalPrice(dec(req.get("originalPrice")));
        if (req.get("contactPublic") != null) item.setContactPublic(Integer.valueOf(1).equals(iv(req.get("contactPublic"))) ? 1 : 0);
        if (req.get("contactPhone") != null) item.setContactPhone(str(req.get("contactPhone")));
        item.setStatus("待审核");
        item.setRejectReason(null);
        item.setUpdatedAt(LocalDateTime.now());
        itemMapper.updateById(item);
        notifyOps("flea-resubmitted", "闲置物品待审核", "物品「" + title + "」修改后待审核", "FLEA" + item.getId() + System.currentTimeMillis());
    }

    @Transactional
    public void review(Long id, Map<String, Object> req) {
        LoginUser u = AuthContext.require();
        if (!isOps(u)) throw BizException.forbidden("仅平台运营可以审核闲置物品");
        FleaItem item = require(id);
        if (!"待审核".equals(item.getStatus())) throw BizException.of("该物品当前状态为「" + item.getStatus() + "」，不能审核");
        boolean pass = Boolean.TRUE.equals(req.get("pass")) || "通过".equals(String.valueOf(req.get("pass")));
        if (pass) {
            item.setStatus("在售");
            notificationService.notify("flea-approved", "闲置物品审核通过", List.of(item.getPublisherId()), Map.of("物品", item.getTitle()), "FLEA" + item.getId() + "OK");
        } else {
            String reason = str(req.get("reason"));
            if (reason == null || reason.isBlank()) throw BizException.of("驳回必须填写原因");
            item.setStatus("已驳回");
            item.setRejectReason(reason);
            notificationService.notify("flea-rejected", "闲置物品审核驳回", List.of(item.getPublisherId()), Map.of("物品", item.getTitle(), "原因", reason), "FLEA" + item.getId() + "RJ" + System.currentTimeMillis());
        }
        item.setUpdatedAt(LocalDateTime.now());
        itemMapper.updateById(item);
    }

    @Transactional
    public void markSold(Long id) {
        LoginUser u = AuthContext.require();
        FleaItem item = require(id);
        if (!Objects.equals(item.getPublisherId(), u.getUserId())) throw BizException.forbidden("仅发布人可以标记售出");
        if (!"在售".equals(item.getStatus())) throw BizException.of("仅在售物品可以标记售出");
        item.setStatus("已售出");
        item.setUpdatedAt(LocalDateTime.now());
        itemMapper.updateById(item);
    }

    @Transactional
    public void offShelf(Long id, Map<String, Object> req) {
        LoginUser u = AuthContext.require();
        FleaItem item = require(id);
        boolean ops = isOps(u);
        if (!ops && !Objects.equals(item.getPublisherId(), u.getUserId())) throw BizException.forbidden("无权下架该物品");
        if (!"在售".equals(item.getStatus())) throw BizException.of("仅在售物品可以下架");
        String reason = req == null || req.get("reason") == null ? null : String.valueOf(req.get("reason"));
        if (ops && (reason == null || reason.isBlank())) throw BizException.of("运营下架必须填写原因");
        item.setStatus("已下架");
        item.setOffReason(reason == null || reason.isBlank() ? "发布人自行下架" : reason);
        item.setUpdatedAt(LocalDateTime.now());
        itemMapper.updateById(item);
        if (ops && !Objects.equals(item.getPublisherId(), u.getUserId())) {
            notificationService.notify("flea-off", "闲置物品已被下架", List.of(item.getPublisherId()), Map.of("物品", item.getTitle(), "原因", item.getOffReason()), "FLEA" + item.getId() + "OFF" + System.currentTimeMillis());
        }
    }

    @Transactional
    public void report(Long id, Map<String, Object> req) {
        LoginUser u = AuthContext.require();
        FleaItem item = require(id);
        if (!"在售".equals(item.getStatus())) throw BizException.of("仅能举报在售物品");
        String reason = req == null || req.get("reason") == null ? null : String.valueOf(req.get("reason"));
        if (reason == null || reason.isBlank()) throw BizException.of("请选择举报原因");
        if (Objects.equals(item.getPublisherId(), u.getUserId())) throw BizException.of("不能举报自己发布的物品");
        FleaReport r = new FleaReport();
        r.setTenantId(TenantContext.get());
        r.setItemId(id);
        r.setReporterId(u.getUserId());
        r.setReporterName(u.getRealName());
        r.setReason(reason);
        r.setDetail(req.get("detail") == null ? null : String.valueOf(req.get("detail")));
        r.setStatus("待处理");
        r.setCreatedAt(LocalDateTime.now());
        r.setUpdatedAt(LocalDateTime.now());
        reportMapper.insert(r);
        notifyOps("flea-reported", "闲置物品被举报", "物品「" + item.getTitle() + "」被举报：" + reason, "FLEAR" + r.getId());
    }

    @Transactional
    public void handleReport(Long reportId, Map<String, Object> req) {
        LoginUser u = AuthContext.require();
        if (!isOps(u)) throw BizException.forbidden("仅平台运营可以处置举报");
        FleaReport r = reportMapper.selectById(reportId);
        if (r == null) throw BizException.notFound("举报记录不存在");
        if (!"待处理".equals(r.getStatus())) throw BizException.of("该举报已处理");
        boolean violate = Boolean.TRUE.equals(req.get("violate")) || "下架".equals(String.valueOf(req.get("action")));
        String result = str(req.get("result"));
        if (violate && (result == null || result.isBlank())) result = "判定违规，物品已下架";
        if (!violate && (result == null || result.isBlank())) result = "未发现违规，物品保持在售";
        r.setStatus("已处理");
        r.setHandleResult(result);
        r.setHandlerId(u.getUserId());
        r.setHandlerName(u.getRealName());
        r.setHandledAt(LocalDateTime.now());
        r.setUpdatedAt(LocalDateTime.now());
        reportMapper.updateById(r);
        FleaItem item = require(r.getItemId());
        if (violate && "在售".equals(item.getStatus())) {
            item.setStatus("已下架");
            item.setOffReason("举报处置：" + result);
            item.setViolationCount((item.getViolationCount() == null ? 0 : item.getViolationCount()) + 1);
            item.setUpdatedAt(LocalDateTime.now());
            itemMapper.updateById(item);
            notificationService.notify("flea-reported-off", "闲置物品已被下架", List.of(item.getPublisherId()), Map.of("物品", item.getTitle(), "原因", result), "FLEA" + item.getId() + "RPT" + reportId);
        }
        notificationService.notify("flea-report-result", "举报处理结果", List.of(r.getReporterId()), Map.of("物品", item.getTitle(), "结果", result), "FLEAR" + reportId + "DONE");
    }

    @Transactional
    public Map<String, Object> postMessage(Long itemId, Map<String, Object> req) {
        LoginUser u = AuthContext.require();
        FleaItem item = require(itemId);
        if (!"在售".equals(item.getStatus())) throw BizException.of("该物品已下架或已售出，留言区已关闭");
        String content = req == null || req.get("content") == null ? null : String.valueOf(req.get("content")).trim();
        if (content == null || content.isEmpty()) throw BizException.of("请填写留言内容");
        if (content.length() > 200) throw BizException.of("留言不能超过 200 字");
        String hit = checkForbidden(content);
        if (hit != null) throw BizException.of("留言包含违禁词「" + hit + "」，请修改后再提交");
        FleaMessage m = new FleaMessage();
        m.setTenantId(TenantContext.get());
        m.setItemId(itemId);
        m.setUserId(u.getUserId());
        m.setUserName(u.getRealName());
        m.setContent(content);
        m.setCreatedAt(LocalDateTime.now());
        m.setDeleted(0);
        messageMapper.insert(m);
        if (!Objects.equals(item.getPublisherId(), u.getUserId())) {
            notificationService.notify("flea-message", "闲置物品新留言", List.of(item.getPublisherId()), Map.of("物品", item.getTitle()), "FLEAM" + m.getId());
        }
        return Map.of("id", m.getId(), "message", "留言成功");
    }

    public PageResult<Map<String, Object>> list(String keyword, String category, String conditionLevel, BigDecimal minPrice, BigDecimal maxPrice,
                                                String status, String campus, Boolean publicOnly, Boolean mine, int page, int size) {
        LoginUser u = AuthContext.require();
        LambdaQueryWrapper<FleaItem> w = new LambdaQueryWrapper<>();
        if (Boolean.TRUE.equals(publicOnly)) w.eq(FleaItem::getStatus, "在售");
        else if (Boolean.TRUE.equals(mine)) w.eq(FleaItem::getPublisherId, u.getUserId());
        else if (!isOps(u) && !"学校领导".equals(u.getUserType())) w.and(q -> q.eq(FleaItem::getStatus, "在售").or().eq(FleaItem::getPublisherId, u.getUserId()));
        w.like(keyword != null && !keyword.isBlank(), FleaItem::getTitle, keyword)
                .eq(category != null && !category.isBlank(), FleaItem::getCategory, category)
                .eq(conditionLevel != null && !conditionLevel.isBlank(), FleaItem::getConditionLevel, conditionLevel)
                .ge(minPrice != null, FleaItem::getPrice, minPrice)
                .le(maxPrice != null, FleaItem::getPrice, maxPrice)
                .eq(status != null && !status.isBlank(), FleaItem::getStatus, status)
                .eq(campus != null && !campus.isBlank(), FleaItem::getCampusName, campus)
                .orderByDesc(FleaItem::getId);
        Page<FleaItem> p = itemMapper.selectPage(new Page<>(Math.max(page, 1), Math.min(Math.max(size, 1), 100)), w);
        List<Map<String, Object>> rows = new ArrayList<>();
        for (FleaItem i : p.getRecords()) rows.add(toRow(i, isOps(u) || Objects.equals(i.getPublisherId(), u.getUserId())));
        return PageResult.of(rows, p.getTotal(), p.getCurrent(), p.getSize());
    }

    public Map<String, Object> detail(Long id) {
        FleaItem item = require(id);
        LoginUser u = AuthContext.require();
        boolean owner = Objects.equals(item.getPublisherId(), u.getUserId()) || isOps(u);
        if (!owner && !"在售".equals(item.getStatus())) throw BizException.of("该物品已下架或未通过审核");
        FleaItem upd = new FleaItem();
        upd.setId(item.getId());
        upd.setViewCount((item.getViewCount() == null ? 0 : item.getViewCount()) + 1);
        itemMapper.updateById(upd);
        Map<String, Object> m = toRow(item, owner);
        List<Map<String, Object>> msgs = new ArrayList<>();
        for (FleaMessage msg : messageMapper.selectList(new LambdaQueryWrapper<FleaMessage>().eq(FleaMessage::getItemId, id).orderByDesc(FleaMessage::getId))) {
            Map<String, Object> mm = new LinkedHashMap<>();
            mm.put("id", msg.getId());
            mm.put("userName", MaskUtils.maskName(msg.getUserName()));
            mm.put("content", msg.getContent());
            mm.put("createdAt", msg.getCreatedAt());
            msgs.add(mm);
        }
        m.put("messages", msgs);
        return m;
    }

    private Map<String, Object> toRow(FleaItem i, boolean owner) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", i.getId());
        m.put("title", i.getTitle());
        m.put("category", i.getCategory());
        m.put("conditionLevel", i.getConditionLevel());
        m.put("price", i.getPrice());
        m.put("originalPrice", i.getOriginalPrice());
        m.put("images", i.getImages());
        m.put("campusName", i.getCampusName());
        m.put("tradeLocation", i.getTradeLocation());
        m.put("description", i.getDescription());
        m.put("contactPublic", i.getContactPublic());
        m.put("contactPhone", owner ? MaskUtils.maskPhone(i.getContactPhone()) : (i.getContactPublic() != null && i.getContactPublic() == 1 ? MaskUtils.maskPhone(i.getContactPhone()) : ""));
        m.put("publisherId", i.getPublisherId());
        m.put("publisherName", MaskUtils.maskName(i.getPublisherName()));
        m.put("status", i.getStatus());
        m.put("rejectReason", owner ? i.getRejectReason() : null);
        m.put("offReason", owner ? i.getOffReason() : null);
        m.put("violationCount", i.getViolationCount());
        m.put("viewCount", i.getViewCount());
        m.put("createdAt", i.getCreatedAt());
        m.put("updatedAt", i.getUpdatedAt());
        return m;
    }

    public PageResult<Map<String, Object>> reports(String status, int page, int size) {
        LoginUser u = AuthContext.require();
        if (!isOps(u) && !"学校领导".equals(u.getUserType())) throw BizException.forbidden("无权查看举报列表");
        Page<FleaReport> p = reportMapper.selectPage(new Page<>(Math.max(page, 1), Math.min(Math.max(size, 1), 100)),
                new LambdaQueryWrapper<FleaReport>().eq(status != null && !status.isBlank(), FleaReport::getStatus, status).orderByDesc(FleaReport::getId));
        List<Map<String, Object>> rows = new ArrayList<>();
        for (FleaReport r : p.getRecords()) {
            FleaItem item = itemMapper.selectById(r.getItemId());
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("id", r.getId());
            m.put("itemId", r.getItemId());
            m.put("itemTitle", item == null ? "" : item.getTitle());
            m.put("itemStatus", item == null ? "" : item.getStatus());
            m.put("reporterName", MaskUtils.maskName(r.getReporterName()));
            m.put("reason", r.getReason());
            m.put("detail", r.getDetail());
            m.put("status", r.getStatus());
            m.put("handleResult", r.getHandleResult());
            m.put("handlerName", r.getHandlerName());
            m.put("handledAt", r.getHandledAt());
            m.put("createdAt", r.getCreatedAt());
            rows.add(m);
        }
        return PageResult.of(rows, p.getTotal(), p.getCurrent(), p.getSize());
    }

    @Transactional
    public Map<String, Object> batchOffShelf(Map<String, Object> req) {
        LoginUser u = AuthContext.require();
        if (!isOps(u)) throw BizException.forbidden("仅平台运营可以批量下架");
        Object idsObj = req.get("ids");
        if (!(idsObj instanceof Collection<?> ids) || ids.isEmpty()) throw BizException.of("请选择要下架的物品");
        String reason = req.get("reason") == null ? "运营批量下架" : String.valueOf(req.get("reason"));
        int ok = 0;
        for (Object idObj : ids) {
            FleaItem item = itemMapper.selectById(Long.valueOf(String.valueOf(idObj)));
            if (item != null && "在售".equals(item.getStatus())) {
                item.setStatus("已下架");
                item.setOffReason(reason);
                item.setUpdatedAt(LocalDateTime.now());
                itemMapper.updateById(item);
                notificationService.notify("flea-off", "闲置物品已被下架", List.of(item.getPublisherId()), Map.of("物品", item.getTitle(), "原因", reason), "FLEA" + item.getId() + "BOFF");
                ok++;
            }
        }
        return Map.of("success", ok);
    }

    public List<FleaItem> exportList(String category, String status) {
        LoginUser u = AuthContext.require();
        if (!isOps(u) && !"学校领导".equals(u.getUserType())) throw BizException.forbidden("无权导出闲置清单");
        return itemMapper.selectList(new LambdaQueryWrapper<FleaItem>()
                .eq(category != null && !category.isBlank(), FleaItem::getCategory, category)
                .eq(status != null && !status.isBlank(), FleaItem::getStatus, status)
                .orderByDesc(FleaItem::getId).last("LIMIT 5001"));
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

    private BigDecimal dec(Object o) {
        if (o == null || String.valueOf(o).isBlank()) return null;
        try {
            return new BigDecimal(String.valueOf(o));
        } catch (Exception e) {
            throw BizException.of("金额格式不正确");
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
