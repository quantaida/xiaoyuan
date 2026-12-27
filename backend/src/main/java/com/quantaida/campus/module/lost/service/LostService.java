package com.quantaida.campus.module.lost.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.quantaida.campus.common.*;
import com.quantaida.campus.module.lost.entity.LostItem;
import com.quantaida.campus.module.lost.mapper.LostItemMapper;
import com.quantaida.campus.module.system.entity.SysUser;
import com.quantaida.campus.module.system.mapper.SysUserMapper;
import com.quantaida.campus.module.system.service.NotificationService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.*;

@Service
@RequiredArgsConstructor
public class LostService {
    private final LostItemMapper mapper;
    private final SysUserMapper userMapper;
    private final NotificationService notificationService;

    private boolean isOps(LoginUser u) {
        return List.of("学校管理员", "平台运营").contains(u.getUserType());
    }

    private void notifyOps(String node, String title, String content, String bizNo) {
        List<SysUser> admins = userMapper.selectList(new LambdaQueryWrapper<SysUser>().in(SysUser::getUserType, List.of("学校管理员", "平台运营")).eq(SysUser::getStatus, 1));
        notificationService.notify(node, title, admins.stream().map(SysUser::getId).toList(), Map.of("内容", content), bizNo);
    }

    private LostItem require(Long id) {
        LostItem item = mapper.selectById(id);
        if (item == null) throw BizException.notFound("失物招领启事不存在");
        return item;
    }

    @Transactional
    public Map<String, Object> publish(Map<String, Object> req) {
        LoginUser u = AuthContext.require();
        String itemType = str(req.get("itemType"));
        if (!List.of("拾物", "寻物").contains(itemType)) throw BizException.of("请选择启事类型（拾物或寻物）");
        String itemName = str(req.get("itemName"));
        if (itemName == null || itemName.isBlank()) throw BizException.of("请填写物品名称");
        if (itemName.length() > 50) throw BizException.of("物品名称不能超过 50 字");
        String lostTime = str(req.get("lostTime"));
        if (lostTime == null || lostTime.isBlank()) throw BizException.of("请填写捡到或丢失的时间");
        String location = str(req.get("location"));
        if (location == null || location.isBlank()) throw BizException.of("请填写地点");
        String description = str(req.get("description"));
        if (description != null && description.length() > 200) throw BizException.of("描述不能超过 200 字");
        String photos = json(req.get("photos"));
        if (req.get("photos") instanceof Collection<?> c && c.size() > 4) throw BizException.of("照片最多上传 4 张");
        long dup = mapper.selectCount(new LambdaQueryWrapper<LostItem>().eq(LostItem::getItemName, itemName).eq(LostItem::getLocation, location)
                .eq(LostItem::getItemType, itemType).in(LostItem::getStatus, List.of("待审核", "已发布")).ge(LostItem::getCreatedAt, LocalDateTime.now().minusDays(7)));
        if (dup > 0) throw BizException.of("可能已有相似启事，请先查看列表确认，避免重复发布");
        LostItem item = new LostItem();
        item.setTenantId(TenantContext.get());
        item.setItemType(itemType);
        item.setItemName(itemName);
        item.setCategory(strOr(req.get("category"), "其他"));
        item.setLostTime(lostTime);
        item.setLocation(location);
        item.setDescription(description);
        item.setPhotos(photos);
        item.setContactPublic(Integer.valueOf(1).equals(iv(req.get("contactPublic"))) ? 1 : 0);
        SysUser me = userMapper.selectById(u.getUserId());
        item.setContactPhone(strOr(req.get("contactPhone"), me == null ? "" : me.getPhone()));
        item.setPublisherId(u.getUserId());
        item.setPublisherName(u.getRealName());
        item.setStatus("待审核");
        item.setCreatedAt(LocalDateTime.now());
        item.setUpdatedAt(LocalDateTime.now());
        item.setDeleted(0);
        mapper.insert(item);
        notifyOps("lost-submitted", "失物招领待审核", item.getItemType() + "：" + item.getItemName() + "（" + item.getLocation() + "）待审核", "LOST" + item.getId());
        return Map.of("id", item.getId(), "status", item.getStatus(), "message", "提交成功，等待平台运营审核");
    }

    @Transactional
    public void edit(Long id, Map<String, Object> req) {
        LostItem item = require(id);
        LoginUser u = AuthContext.require();
        if (!Objects.equals(item.getPublisherId(), u.getUserId()) && !isOps(u)) throw BizException.forbidden("仅发布人可以修改");
        if (!List.of("待审核", "已驳回").contains(item.getStatus())) throw BizException.of("该启事当前状态为「" + item.getStatus() + "」，不能修改");
        if (req.get("itemName") != null) item.setItemName(str(req.get("itemName")));
        if (req.get("category") != null) item.setCategory(str(req.get("category")));
        if (req.get("lostTime") != null) item.setLostTime(str(req.get("lostTime")));
        if (req.get("location") != null) item.setLocation(str(req.get("location")));
        if (req.get("description") != null) item.setDescription(str(req.get("description")));
        if (req.get("photos") != null) item.setPhotos(json(req.get("photos")));
        if (req.get("contactPublic") != null) item.setContactPublic(Integer.valueOf(1).equals(iv(req.get("contactPublic"))) ? 1 : 0);
        if (req.get("contactPhone") != null) item.setContactPhone(str(req.get("contactPhone")));
        item.setStatus("待审核");
        item.setRejectReason(null);
        item.setUpdatedAt(LocalDateTime.now());
        mapper.updateById(item);
        notifyOps("lost-resubmitted", "失物招领待审核", item.getItemType() + "：" + item.getItemName() + " 修改后重新提交审核", "LOST" + item.getId() + System.currentTimeMillis());
    }

    @Transactional
    public void review(Long id, Map<String, Object> req) {
        LoginUser u = AuthContext.require();
        if (!isOps(u)) throw BizException.forbidden("仅平台运营可以审核失物招领");
        LostItem item = require(id);
        if (!"待审核".equals(item.getStatus())) throw BizException.of("该启事当前状态为「" + item.getStatus() + "」，不能审核");
        boolean pass = Boolean.TRUE.equals(req.get("pass")) || "通过".equals(String.valueOf(req.get("pass")));
        if (pass) {
            item.setStatus("已发布");
            notificationService.notify("lost-approved", "启事审核通过", List.of(item.getPublisherId()), Map.of("物品", item.getItemName()), "LOST" + item.getId() + "OK");
        } else {
            String reason = str(req.get("reason"));
            if (reason == null || reason.isBlank()) throw BizException.of("驳回必须填写原因");
            item.setStatus("已驳回");
            item.setRejectReason(reason);
            notificationService.notify("lost-rejected", "启事审核驳回", List.of(item.getPublisherId()), Map.of("物品", item.getItemName(), "原因", reason), "LOST" + item.getId() + "RJ" + System.currentTimeMillis());
        }
        item.setUpdatedAt(LocalDateTime.now());
        mapper.updateById(item);
    }

    @Transactional
    public void claim(Long id, Map<String, Object> req) {
        LoginUser u = AuthContext.require();
        LostItem item = require(id);
        if (!isOps(u) && !Objects.equals(item.getPublisherId(), u.getUserId())) throw BizException.forbidden("仅发布人或平台运营可以确认认领");
        if (!"已发布".equals(item.getStatus())) throw BizException.of("该启事当前状态为「" + item.getStatus() + "」，不能确认认领");
        item.setStatus("已认领");
        item.setClaimBy(u.getUserId());
        item.setClaimName(u.getRealName());
        item.setClaimTime(LocalDateTime.now());
        item.setUpdatedAt(LocalDateTime.now());
        mapper.updateById(item);
        if (!Objects.equals(item.getPublisherId(), u.getUserId())) {
            notificationService.notify("lost-claimed", "启事已确认认领", List.of(item.getPublisherId()), Map.of("物品", item.getItemName()), "LOST" + item.getId() + "CLAIM");
        }
    }

    @Transactional
    public void close(Long id, Map<String, Object> req) {
        LoginUser u = AuthContext.require();
        LostItem item = require(id);
        if (!isOps(u) && !Objects.equals(item.getPublisherId(), u.getUserId())) throw BizException.forbidden("仅发布人或平台运营可以关闭启事");
        if (!"已发布".equals(item.getStatus())) throw BizException.of("仅已发布的启事可以关闭");
        String reason = str(req.get("reason"));
        if (reason == null || reason.isBlank()) throw BizException.of("请选择或填写关闭原因（已找回 / 信息过期）");
        item.setStatus("已关闭");
        item.setCloseReason(reason);
        item.setUpdatedAt(LocalDateTime.now());
        mapper.updateById(item);
    }

    public PageResult<Map<String, Object>> list(String keyword, String itemType, String category, String location, String status, Boolean publicOnly, Boolean mine, int page, int size) {
        LoginUser u = AuthContext.require();
        LambdaQueryWrapper<LostItem> w = new LambdaQueryWrapper<>();
        if (Boolean.TRUE.equals(publicOnly)) {
            w.eq(LostItem::getStatus, "已发布");
        } else if (Boolean.TRUE.equals(mine)) {
            w.eq(LostItem::getPublisherId, u.getUserId());
        } else if (!isOps(u) && !"学校领导".equals(u.getUserType())) {
            w.and(q -> q.eq(LostItem::getStatus, "已发布").or().eq(LostItem::getPublisherId, u.getUserId()));
        }
        w.like(keyword != null && !keyword.isBlank(), LostItem::getItemName, keyword)
                .eq(itemType != null && !itemType.isBlank(), LostItem::getItemType, itemType)
                .eq(category != null && !category.isBlank(), LostItem::getCategory, category)
                .like(location != null && !location.isBlank(), LostItem::getLocation, location)
                .eq(status != null && !status.isBlank(), LostItem::getStatus, status)
                .orderByDesc(LostItem::getId);
        Page<LostItem> p = mapper.selectPage(new Page<>(Math.max(page, 1), Math.min(Math.max(size, 1), 100)), w);
        List<Map<String, Object>> rows = new ArrayList<>();
        for (LostItem i : p.getRecords()) rows.add(toRow(i, isOps(u) || Objects.equals(i.getPublisherId(), u.getUserId())));
        return PageResult.of(rows, p.getTotal(), p.getCurrent(), p.getSize());
    }

    public Map<String, Object> detail(Long id) {
        LostItem item = require(id);
        LoginUser u = AuthContext.require();
        boolean ops = isOps(u) || Objects.equals(item.getPublisherId(), u.getUserId());
        if (!ops && !"已发布".equals(item.getStatus())) throw BizException.forbidden("该启事暂不可见");
        return toRow(item, ops);
    }

    private Map<String, Object> toRow(LostItem i, boolean privileged) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", i.getId());
        m.put("itemType", i.getItemType());
        m.put("itemName", i.getItemName());
        m.put("category", i.getCategory());
        m.put("lostTime", i.getLostTime());
        m.put("location", i.getLocation());
        m.put("description", i.getDescription());
        m.put("photos", i.getPhotos());
        m.put("contactPublic", i.getContactPublic());
        m.put("contactPhone", MaskUtils.maskPhone(i.getContactPhone()));
        m.put("contactPhoneTail", phoneTail(i.getContactPhone()));
        m.put("publisherId", i.getPublisherId());
        m.put("publisherName", MaskUtils.maskName(i.getPublisherName()));
        m.put("status", i.getStatus());
        m.put("rejectReason", privileged ? i.getRejectReason() : null);
        m.put("claimName", i.getClaimName() == null ? null : MaskUtils.maskName(i.getClaimName()));
        m.put("claimTime", i.getClaimTime());
        m.put("closeReason", i.getCloseReason());
        m.put("createdAt", i.getCreatedAt());
        return m;
    }

    private String phoneTail(String phone) {
        if (phone == null) return "";
        return phone.length() <= 4 ? phone : phone.substring(phone.length() - 4);
    }

    public List<LostItem> exportList(String itemType, String status, String startDate, String endDate) {
        LoginUser u = AuthContext.require();
        if (!isOps(u) && !"学校领导".equals(u.getUserType())) throw BizException.forbidden("无权导出失物招领统计");
        return mapper.selectList(new LambdaQueryWrapper<LostItem>()
                .eq(itemType != null && !itemType.isBlank(), LostItem::getItemType, itemType)
                .eq(status != null && !status.isBlank(), LostItem::getStatus, status)
                .ge(startDate != null && !startDate.isBlank(), LostItem::getCreatedAt, startDate == null ? null : startDate + " 00:00:00")
                .le(endDate != null && !endDate.isBlank(), LostItem::getCreatedAt, endDate == null ? null : endDate + " 23:59:59")
                .orderByDesc(LostItem::getId).last("LIMIT 5001"));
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
