package com.quantaida.campus.module.venue.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.quantaida.campus.common.*;
import com.quantaida.campus.framework.redis.RedisLock;
import com.quantaida.campus.module.settlement.entity.PaymentOrder;
import com.quantaida.campus.module.settlement.mapper.PaymentOrderMapper;
import com.quantaida.campus.module.settlement.service.SettlementService;
import com.quantaida.campus.module.system.entity.SysUser;
import com.quantaida.campus.module.system.mapper.SysUserMapper;
import com.quantaida.campus.module.system.service.NotificationService;
import com.quantaida.campus.module.system.service.ParamService;
import com.quantaida.campus.module.venue.entity.Venue;
import com.quantaida.campus.module.venue.entity.VenueBooking;
import com.quantaida.campus.module.venue.entity.VenueClosure;
import com.quantaida.campus.module.venue.entity.VenueSlot;
import com.quantaida.campus.module.venue.mapper.VenueBookingMapper;
import com.quantaida.campus.module.venue.mapper.VenueClosureMapper;
import com.quantaida.campus.module.venue.mapper.VenueMapper;
import com.quantaida.campus.module.venue.mapper.VenueSlotMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.security.SecureRandom;
import java.time.*;
import java.time.format.DateTimeFormatter;
import java.util.*;

@Service
@RequiredArgsConstructor
public class VenueService {
    private final VenueMapper venueMapper;
    private final VenueSlotMapper slotMapper;
    private final VenueClosureMapper closureMapper;
    private final VenueBookingMapper bookingMapper;
    private final SettlementService settlementService;
    private final PaymentOrderMapper paymentMapper;
    private final SysUserMapper userMapper;
    private final NotificationService notificationService;
    private final ParamService paramService;
    private final RedisLock redisLock;

    private boolean isAdmin(LoginUser u) {
        return List.of("学校管理员", "平台运营", "场馆管理员").contains(u.getUserType()) || u.getRoleNames().contains("场馆管理员");
    }

    private void requireVenueAdmin() {
        LoginUser u = AuthContext.require();
        if (!isAdmin(u) && !u.getRoleNames().contains("后勤管理员")) throw BizException.forbidden("仅场馆管理员可以执行该操作");
    }

    // ==================== 场馆维护 ====================
    public List<Venue> venues(String keyword, String type, String status, boolean onlyOpen) {
        return venueMapper.selectList(new LambdaQueryWrapper<Venue>()
                .like(keyword != null && !keyword.isBlank(), Venue::getVenueName, keyword)
                .eq(type != null && !type.isBlank(), Venue::getVenueType, type)
                .eq(status != null && !status.isBlank(), Venue::getStatus, status)
                .eq(onlyOpen, Venue::getStatus, "开放预约")
                .orderByAsc(Venue::getId));
    }

    @Transactional
    public Venue saveVenue(Map<String, Object> req) {
        requireVenueAdmin();
        Long id = lng(req.get("id"));
        String name = str(req.get("venueName"));
        if (name == null || name.isBlank()) throw BizException.of("请填写场馆名称");
        if (req.get("capacity") == null || lng(req.get("capacity")) == null || lng(req.get("capacity")) <= 0) throw BizException.of("场馆容量必须大于 0");
        if (req.get("basePrice") == null || decimal(req.get("basePrice")) == null || decimal(req.get("basePrice")).compareTo(BigDecimal.ZERO) < 0) throw BizException.of("请填写正确的场馆单价");
        Venue v;
        if (id != null) {
            v = venueMapper.selectById(id);
            if (v == null) throw BizException.notFound("场馆不存在");
        } else {
            v = new Venue();
            v.setTenantId(TenantContext.get());
            v.setStatus("筹备中");
            v.setCreatedAt(LocalDateTime.now());
            v.setDeleted(0);
        }
        v.setVenueName(name);
        v.setCampusId(lng(req.get("campusId")));
        v.setCampusName(strOr(req.get("campusName"), "主校区"));
        v.setVenueType(strOr(req.get("venueType"), "其他"));
        v.setCapacity(lng(req.get("capacity")).intValue());
        v.setBasePrice(decimal(req.get("basePrice")));
        v.setDeposit(req.get("deposit") == null ? BigDecimal.ZERO : decimal(req.get("deposit")));
        v.setInternalAdvanceDays(req.get("internalAdvanceDays") == null ? paramService.getInt("business.venue.internalAdvanceDays", 7) : lng(req.get("internalAdvanceDays")).intValue());
        v.setExternalAdvanceDays(req.get("externalAdvanceDays") == null ? paramService.getInt("business.venue.externalAdvanceDays", 3) : lng(req.get("externalAdvanceDays")).intValue());
        v.setCoverImage(str(req.get("coverImage")));
        v.setOpenTime(strOr(req.get("openTime"), "08:00"));
        v.setCloseTime(strOr(req.get("closeTime"), "22:00"));
        v.setDescription(str(req.get("description")));
        v.setUpdatedAt(LocalDateTime.now());
        if (id == null) venueMapper.insert(v); else venueMapper.updateById(v);
        return v;
    }

    @Transactional
    public void changeVenueStatus(Long id, String status) {
        requireVenueAdmin();
        Venue v = venueMapper.selectById(id);
        if (v == null) throw BizException.notFound("场馆不存在");
        if (!List.of("筹备中", "开放预约", "暂停开放").contains(status)) throw BizException.of("场馆状态不正确");
        v.setStatus(status);
        v.setUpdatedAt(LocalDateTime.now());
        venueMapper.updateById(v);
    }

    // ==================== 时段放号 ====================
    @Transactional
    public Map<String, Object> generateSlots(Long venueId, Map<String, Object> req) {
        requireVenueAdmin();
        Venue v = venueMapper.selectById(venueId);
        if (v == null) throw BizException.notFound("场馆不存在");
        LocalDate start = date(req.get("startDate"));
        LocalDate end = date(req.get("endDate"));
        if (start == null || end == null) throw BizException.of("请选择放号起止日期");
        if (start.isBefore(LocalDate.now())) throw BizException.of("放号日期不得早于今天");
        if (end.isBefore(start)) throw BizException.of("结束日期不能早于开始日期");
        if (start.plusDays(90).isBefore(end)) throw BizException.of("单次放号不超过 90 天");
        List<Integer> weekdays = new ArrayList<>();
        Object wd = req.get("weekdays");
        if (wd instanceof Collection<?> c) {
            for (Object o : c) weekdays.add(Integer.valueOf(String.valueOf(o)));
        }
        if (weekdays.isEmpty()) weekdays.addAll(List.of(1, 2, 3, 4, 5, 6, 7));
        String startTime = strOr(req.get("startTime"), v.getOpenTime() == null ? "08:00" : v.getOpenTime());
        String endTime = strOr(req.get("endTime"), v.getCloseTime() == null ? "22:00" : v.getCloseTime());
        int duration = req.get("durationMinutes") == null ? 60 : lng(req.get("durationMinutes")).intValue();
        if (duration < 15 || duration > 480) throw BizException.of("单个时段时长须在 15 到 480 分钟之间");
        BigDecimal price = req.get("price") == null ? v.getBasePrice() : decimal(req.get("price"));
        BigDecimal deposit = req.get("deposit") == null ? v.getDeposit() : decimal(req.get("deposit"));
        LocalTime st = LocalTime.parse(startTime), et = LocalTime.parse(endTime);
        if (!st.isBefore(et)) throw BizException.of("开放开始时间必须早于结束时间");
        int created = 0, skipped = 0;
        List<VenueClosure> closures = closureMapper.selectList(new LambdaQueryWrapper<VenueClosure>().eq(VenueClosure::getVenueId, venueId));
        for (LocalDate d = start; !d.isAfter(end); d = d.plusDays(1)) {
            final LocalDate day = d;
            boolean closed = closures.stream().anyMatch(c -> !day.isBefore(c.getStartDate()) && !day.isAfter(c.getEndDate()));
            if (closed || !weekdays.contains(day.getDayOfWeek().getValue())) {
                skipped++;
                continue;
            }
            LocalTime cur = st;
            int no = 1;
            while (!cur.plusMinutes(duration).isAfter(et)) {
                final int slotNo = no++;
                LocalTime slotStart = cur, slotEnd = cur.plusMinutes(duration);
                long exists = slotMapper.selectCount(new LambdaQueryWrapper<VenueSlot>().eq(VenueSlot::getVenueId, venueId)
                        .eq(VenueSlot::getSlotDate, day).eq(VenueSlot::getStartTime, slotStart.toString()));
                if (exists == 0) {
                    VenueSlot s = new VenueSlot();
                    s.setTenantId(TenantContext.get());
                    s.setVenueId(venueId);
                    s.setSlotDate(day);
                    s.setSlotNo("时段" + String.format("%02d", slotNo));
                    s.setStartTime(slotStart.toString());
                    s.setEndTime(slotEnd.toString());
                    s.setPrice(price);
                    s.setDeposit(deposit);
                    s.setStatus("可约");
                    s.setCreatedAt(LocalDateTime.now());
                    s.setUpdatedAt(LocalDateTime.now());
                    slotMapper.insert(s);
                    created++;
                } else skipped++;
                cur = cur.plusMinutes(duration);
            }
        }
        return Map.of("created", created, "skipped", skipped, "message", "放号完成，新增 " + created + " 个可约时段");
    }

    public Map<String, Object> grid(Long venueId, LocalDate startDate, int days) {
        Venue v = venueMapper.selectById(venueId);
        if (v == null) throw BizException.notFound("场馆不存在");
        LocalDate start = startDate == null ? LocalDate.now() : startDate;
        LocalDate end = start.plusDays(Math.max(1, Math.min(days, 31)) - 1);
        List<VenueClosure> closures = closureMapper.selectList(new LambdaQueryWrapper<VenueClosure>().eq(VenueClosure::getVenueId, venueId)
                .le(VenueClosure::getStartDate, end).ge(VenueClosure::getEndDate, start));
        List<VenueSlot> slots = slotMapper.selectList(new LambdaQueryWrapper<VenueSlot>().eq(VenueSlot::getVenueId, venueId)
                .between(VenueSlot::getSlotDate, start, end).orderByAsc(VenueSlot::getSlotDate).orderByAsc(VenueSlot::getStartTime));
        Map<String, List<Map<String, Object>>> byDate = new LinkedHashMap<>();
        for (LocalDate d = start; !d.isAfter(end); d = d.plusDays(1)) {
            final LocalDate day = d;
            boolean closed = closures.stream().anyMatch(c -> !day.isBefore(c.getStartDate()) && !day.isAfter(c.getEndDate()));
            List<Map<String, Object>> list = new ArrayList<>();
            for (VenueSlot s : slots) {
                if (!s.getSlotDate().equals(day)) continue;
                Map<String, Object> m = new LinkedHashMap<>();
                m.put("id", s.getId());
                m.put("slotDate", s.getSlotDate());
                m.put("slotNo", s.getSlotNo());
                m.put("startTime", s.getStartTime());
                m.put("endTime", s.getEndTime());
                m.put("price", s.getPrice());
                m.put("deposit", s.getDeposit());
                m.put("status", closed && "可约".equals(s.getStatus()) ? "已关闭" : (s.getStatus() == null ? "可约" : s.getStatus()));
                list.add(m);
            }
            if (!list.isEmpty()) byDate.put(day.toString(), list);
        }
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("venue", v);
        out.put("days", byDate);
        out.put("closures", closures);
        return out;
    }

    // ==================== 提交预约 ====================
    @Transactional
    public Map<String, Object> submit(Map<String, Object> req) {
        LoginUser u = AuthContext.require();
        boolean admin = isAdmin(u);
        Long slotId = lng(req.get("slotId"));
        if (slotId == null) throw BizException.of("请选择预约时段");
        VenueSlot slot = slotMapper.selectById(slotId);
        if (slot == null) throw BizException.of("预约时段不存在，请刷新后重试");
        Venue v = venueMapper.selectById(slot.getVenueId());
        if (v == null) throw BizException.notFound("场馆不存在");
        if (!"开放预约".equals(v.getStatus())) throw BizException.of("该场馆当前未开放预约");
        SysUser user = admin && req.get("userId") != null ? userMapper.selectById(lng(req.get("userId"))) : userMapper.selectById(u.getUserId());
        if (user == null) throw BizException.of("预约人不存在");
        boolean external = "校外访客".equals(user.getUserType());
        if (external && (user.getCertified() == null || user.getCertified() != 1)) {
            throw BizException.of("请先完成实名认证");
        }
        if (!admin && u.getRoleNames().contains("校外访客") && (user.getCertified() == null || user.getCertified() != 1)) {
            throw BizException.of("请先完成实名认证");
        }
        // 爽约限制
        int limit = paramService.getInt("business.venue.noShowLimit", 3);
        int banDays = paramService.getInt("business.venue.noShowBanDays", 7);
        long noShows = bookingMapper.selectCount(new LambdaQueryWrapper<VenueBooking>().eq(VenueBooking::getUserId, user.getId())
                .eq(VenueBooking::getStatus, "已爽约").ge(VenueBooking::getUpdatedAt, LocalDateTime.now().minusDays(banDays)));
        long lastNoShow = bookingMapper.selectCount(new LambdaQueryWrapper<VenueBooking>().eq(VenueBooking::getUserId, user.getId())
                .eq(VenueBooking::getStatus, "已爽约").gt(VenueBooking::getUpdatedAt, LocalDateTime.now().minusDays(1)));
        if (noShows >= limit && lastNoShow > 0) {
            throw BizException.of("您近期爽约已达 " + limit + " 次，暂停预约 " + banDays + " 天");
        }
        LocalDate today = LocalDate.now();
        if (slot.getSlotDate().isBefore(today)) throw BizException.of("该时段已过期，请选择其他时段");
        int advanceDays = external ? (v.getExternalAdvanceDays() == null ? 3 : v.getExternalAdvanceDays()) : (v.getInternalAdvanceDays() == null ? 7 : v.getInternalAdvanceDays());
        if (slot.getSlotDate().isAfter(today.plusDays(advanceDays))) {
            throw BizException.of(external ? "校外访客最多提前 " + advanceDays + " 天预约" : "最多提前 " + advanceDays + " 天预约");
        }
        Integer persons = lng(req.get("persons")) == null ? 1 : lng(req.get("persons")).intValue();
        if (persons < 1) throw BizException.of("同行人数至少 1 人");
        int capacity = v.getCapacity() == null ? 0 : v.getCapacity();
        if (persons > capacity) throw BizException.of("该场馆单场最多 " + capacity + " 人");
        String purpose = strOr(req.get("purpose"), "其他");
        String lockKey = "campus:" + TenantContext.get() + ":venue:slot:" + slotId;
        String token = redisLock.tryLock(lockKey, 10);
        if (token == null) throw BizException.conflict("该时段刚被约走，请换一个");
        try {
            // 占时段：条件更新 status='可约' 原子防并发；唯一约束兜底
            if (slotMapper.occupySlot(slotId) == 0) throw BizException.conflict("该时段刚被约走，请换一个");
            long dup = bookingMapper.selectCount(new LambdaQueryWrapper<VenueBooking>().eq(VenueBooking::getSlotId, slotId)
                    .in(VenueBooking::getStatus, List.of("待审核", "已预约", "使用中")));
            if (dup > 0) throw BizException.conflict("该时段刚被约走，请换一个");
            VenueBooking b = new VenueBooking();
            b.setTenantId(TenantContext.get());
            b.setBookingNo(BizNo.gen("YY"));
            b.setVenueId(v.getId());
            b.setVenueName(v.getVenueName());
            b.setSlotId(slotId);
            b.setSlotDate(slot.getSlotDate());
            b.setSlotNo(slot.getSlotNo() + "（" + slot.getStartTime() + "-" + slot.getEndTime() + "）");
            b.setStartTime(slot.getStartTime());
            b.setEndTime(slot.getEndTime());
            b.setUserId(user.getId());
            b.setUserName(user.getRealName());
            b.setUserPhone(user.getPhone());
            b.setUserType(external ? "校外访客" : "校内");
            b.setPurpose(purpose);
            b.setPersons(persons);
            b.setStatus("待审核");
            b.setVerifyCode(String.format("%06d", new SecureRandom().nextInt(1000000)));
            BigDecimal fee = slot.getPrice() == null ? BigDecimal.ZERO : slot.getPrice();
            BigDecimal deposit = slot.getDeposit() == null ? BigDecimal.ZERO : slot.getDeposit();
            b.setFee(fee);
            b.setDeposit(deposit);
            boolean charge = paramService.getBool("business.venue.chargeEnabled", true);
            b.setPaid(charge ? 0 : 1);
            b.setCreatedAt(LocalDateTime.now());
            b.setUpdatedAt(LocalDateTime.now());
            b.setDeleted(0);
            bookingMapper.insert(b);
            if (charge) {
                settlementService.createOrder("场馆预约", b.getId(), b.getBookingNo(), "场地费", user.getId(), user.getRealName(), fee);
                settlementService.createOrder("场馆预约", b.getId(), b.getBookingNo(), "押金", user.getId(), user.getRealName(), deposit);
            } else if (paramService.getBool("business.venue.internalAutoApprove", true) && !external) {
                b.setStatus("已预约");
                b.setUpdatedAt(LocalDateTime.now());
                bookingMapper.updateById(b);
            }
            notifyVenueAdmins("venue-submitted", "场馆预约待审核", b, "预约单 " + b.getBookingNo() + "（" + v.getVenueName() + " " + b.getSlotDate() + " " + slot.getStartTime() + "）待处理");
            Map<String, Object> out = new LinkedHashMap<>();
            out.put("id", b.getId());
            out.put("bookingNo", b.getBookingNo());
            out.put("status", b.getStatus());
            out.put("fee", fee);
            out.put("deposit", deposit);
            out.put("paid", b.getPaid());
            out.put("verifyCode", b.getVerifyCode());
            out.put("message", "待审核".equals(b.getStatus()) ? "预约已提交，请等待场馆管理员审核" : "预约成功");
            return out;
        } finally {
            redisLock.unlock(lockKey, token);
        }
    }

    private void notifyVenueAdmins(String node, String title, VenueBooking b, String content) {
        List<SysUser> admins = userMapper.selectList(new LambdaQueryWrapper<SysUser>().in(SysUser::getUserType, List.of("学校管理员", "平台运营", "场馆管理员")).eq(SysUser::getStatus, 1));
        notificationService.notify(node, title, admins.stream().map(SysUser::getId).distinct().toList(), Map.of("单号", b.getBookingNo(), "内容", content), b.getBookingNo() + node);
    }

    private VenueBooking requireBooking(Long id) {
        VenueBooking b = bookingMapper.selectById(id);
        if (b == null) throw BizException.notFound("预约单不存在");
        return b;
    }

    // ==================== 审核 / 驳回 / 申诉 ====================
    @Transactional
    public void review(Long id, Map<String, Object> req) {
        requireVenueAdmin();
        VenueBooking b = requireBooking(id);
        if (!"待审核".equals(b.getStatus())) throw BizException.of("该预约单当前状态为「" + b.getStatus() + "」，不能审核");
        boolean pass = Boolean.TRUE.equals(req.get("pass")) || "通过".equals(String.valueOf(req.get("pass")));
        LoginUser u = AuthContext.require();
        if (pass) {
            boolean charge = paramService.getBool("business.venue.chargeEnabled", true);
            boolean allPaid = !charge || (b.getPaid() != null && b.getPaid() == 1);
            if (!allPaid) throw BizException.of("押金未支付，无法通过审核");
            VenueSlot slot = slotMapper.selectById(b.getSlotId());
            if (slot == null || !"已占用".equals(slot.getStatus())) throw BizException.of("该时段刚被约走，请换一个");
            b.setStatus("已预约");
            notificationService.notify("venue-approved", "场馆预约审核通过", List.of(b.getUserId()),
                    Map.of("单号", b.getBookingNo(), "场馆", b.getVenueName(), "时段", b.getSlotNo(), "核销码", b.getVerifyCode()), b.getBookingNo() + "OK");
        } else {
            String reason = req.get("reason") == null ? null : String.valueOf(req.get("reason"));
            if (reason == null || reason.isBlank()) throw BizException.of("驳回必须填写驳回原因");
            b.setStatus("已驳回");
            b.setReviewReason(reason);
            slotMapper.releaseSlot(b.getSlotId());
            refundPaid(b, "用户取消", u);
            notificationService.notify("venue-rejected", "场馆预约被驳回", List.of(b.getUserId()),
                    Map.of("单号", b.getBookingNo(), "原因", reason), b.getBookingNo() + "RJ" + System.currentTimeMillis());
        }
        b.setUpdatedAt(LocalDateTime.now());
        bookingMapper.updateById(b);
    }

    @Transactional
    public void appeal(Long id, Map<String, Object> req) {
        LoginUser u = AuthContext.require();
        VenueBooking b = requireBooking(id);
        if (!Objects.equals(b.getUserId(), u.getUserId())) throw BizException.forbidden("仅预约人可以申诉");
        if (!"已驳回".equals(b.getStatus())) throw BizException.of("仅被驳回的预约可以申诉");
        String reason = req == null || req.get("reason") == null ? null : String.valueOf(req.get("reason"));
        if (reason == null || reason.isBlank()) throw BizException.of("请填写申诉理由");
        VenueSlot slot = slotMapper.selectById(b.getSlotId());
        if (slot == null || slot.getSlotDate().isBefore(LocalDate.now())) throw BizException.of("该时段已过可约期，无法申诉");
        if (slotMapper.occupySlot(b.getSlotId()) == 0) throw BizException.conflict("该时段刚被约走，请换一个");
        b.setStatus("待审核");
        b.setAppealReason(reason);
        b.setReviewReason(null);
        boolean charge = paramService.getBool("business.venue.chargeEnabled", true);
        b.setPaid(charge ? 0 : 1);
        b.setUpdatedAt(LocalDateTime.now());
        bookingMapper.updateById(b);
        if (charge) {
            settlementService.createOrder("场馆预约", b.getId(), b.getBookingNo(), "场地费", b.getUserId(), b.getUserName(), b.getFee());
            settlementService.createOrder("场馆预约", b.getId(), b.getBookingNo(), "押金", b.getUserId(), b.getUserName(), b.getDeposit());
        }
        notifyVenueAdmins("venue-appealed", "场馆预约申诉待审", b, "预约单 " + b.getBookingNo() + " 申诉理由：" + reason);
    }

    private void refundPaid(VenueBooking b, String reason, LoginUser operator) {
        List<PaymentOrder> orders = paymentMapper.selectList(new LambdaQueryWrapper<PaymentOrder>().eq(PaymentOrder::getBizType, "场馆预约").eq(PaymentOrder::getBizId, b.getId()).eq(PaymentOrder::getStatus, "已支付"));
        for (PaymentOrder p : orders) {
            boolean full = true;
            if ("用户取消".equals(reason) && "场地费".equals(p.getFeeType())) full = false;
            if (full) {
                settlementService.refund(p, reason, null, operator);
            } else {
                // 用户取消仅退押金，场地费不退
                continue;
            }
        }
    }

    // ==================== 核销 / 结束 / 取消 / 爽约 ====================
    @Transactional
    public void checkin(Long id, Map<String, Object> req) {
        requireVenueAdmin();
        VenueBooking b = requireBooking(id);
        if (b.getPaid() == null || b.getPaid() != 1) throw BizException.of("押金未支付，无法核销");
        if ("使用中".equals(b.getStatus()) || b.getCheckinTime() != null) throw BizException.of("该预约已核销");
        if (!"已预约".equals(b.getStatus())) throw BizException.of("该预约当前状态为「" + b.getStatus() + "」，未核销不得记已完成");
        String code = req == null || req.get("verifyCode") == null ? null : String.valueOf(req.get("verifyCode"));
        if (code != null && !code.isBlank() && !code.equals(b.getVerifyCode())) throw BizException.of("核销码不正确，请核对后重试");
        LocalDateTime start = LocalDateTime.of(b.getSlotDate(), LocalTime.parse(b.getStartTime()));
        int grace = paramService.getInt("business.venue.checkinGraceMinutes", 15);
        LocalDateTime now = LocalDateTime.now();
        if (now.isBefore(start.minusMinutes(30))) throw BizException.of("未到核销时间，开场前 30 分钟开始核销");
        if (now.isAfter(start.plusMinutes(grace))) throw BizException.of("已超过开场后 " + grace + " 分钟，该预约已记爽约，无法核销");
        b.setStatus("使用中");
        b.setCheckinTime(now);
        b.setUpdatedAt(now);
        bookingMapper.updateById(b);
        notificationService.notify("venue-checkin", "场馆预约已核销", List.of(b.getUserId()), Map.of("单号", b.getBookingNo()), b.getBookingNo() + "CI");
    }

    @Transactional
    public void finish(Long id, Map<String, Object> req) {
        requireVenueAdmin();
        VenueBooking b = requireBooking(id);
        if (!"使用中".equals(b.getStatus())) throw BizException.of("该预约还未核销");
        doFinish(b, req == null || req.get("leaveTime") == null ? LocalDateTime.now() : LocalDateTime.parse(String.valueOf(req.get("leaveTime"))), AuthContext.require());
    }

    private void doFinish(VenueBooking b, LocalDateTime leaveTime, LoginUser operator) {
        Venue v = venueMapper.selectById(b.getVenueId());
        LocalDateTime end = LocalDateTime.of(b.getSlotDate(), LocalTime.parse(b.getEndTime()));
        int overtimeMinutes = leaveTime.isAfter(end) ? (int) Duration.between(end, leaveTime).toMinutes() : 0;
        BigDecimal overtimeFee = BigDecimal.ZERO;
        if (overtimeMinutes > 0) {
            BigDecimal perHour = paramService.getDecimal("business.venue.overtimeFeePerHour", new BigDecimal("50"));
            overtimeFee = perHour.multiply(BigDecimal.valueOf((overtimeMinutes + 59) / 60)).setScale(2, RoundingMode.HALF_UP);
        }
        b.setStatus("已完成");
        b.setLeaveTime(leaveTime);
        b.setOvertimeMinutes(overtimeMinutes);
        b.setOvertimeFee(overtimeFee);
        b.setUpdatedAt(LocalDateTime.now());
        bookingMapper.updateById(b);
        if (overtimeFee.compareTo(BigDecimal.ZERO) > 0) {
            settlementService.createOrder("场馆预约", b.getId(), b.getBookingNo(), "场地费", b.getUserId(), b.getUserName(), overtimeFee);
        }
        notificationService.notify("venue-finished", "场馆使用已结束", List.of(b.getUserId()),
                Map.of("单号", b.getBookingNo(), "超时分钟", String.valueOf(overtimeMinutes), "超时费", overtimeFee.toPlainString()), b.getBookingNo() + "FIN");
    }

    @Transactional
    public void cancel(Long id, Map<String, Object> req) {
        LoginUser u = AuthContext.require();
        VenueBooking b = requireBooking(id);
        boolean admin = isAdmin(u);
        if (!admin && !Objects.equals(b.getUserId(), u.getUserId())) throw BizException.forbidden("无权取消该预约");
        if ("使用中".equals(b.getStatus()) && !admin) throw BizException.of("开场后如需取消请联系场馆管理员");
        if (!List.of("待审核", "已预约").contains(b.getStatus())) throw BizException.of("该预约单当前状态为「" + b.getStatus() + "」，不能取消");
        LocalDateTime start = LocalDateTime.of(b.getSlotDate(), LocalTime.parse(b.getStartTime()));
        int before = paramService.getInt("business.venue.cancelBeforeMinutes", 60);
        if (!admin && LocalDateTime.now().isAfter(start.minusMinutes(before))) {
            throw BizException.of("需在开场前 " + before + " 分钟取消，临近开场请联系场馆管理员");
        }
        String reason = req == null || req.get("reason") == null ? "用户取消" : String.valueOf(req.get("reason"));
        b.setStatus("已取消");
        b.setCancelReason(reason);
        b.setUpdatedAt(LocalDateTime.now());
        bookingMapper.updateById(b);
        slotMapper.releaseSlot(b.getSlotId());
        boolean adminCancel = admin && !Objects.equals(b.getUserId(), u.getUserId());
        refundPaid(b, adminCancel ? "场馆闭馆" : "用户取消", u);
        notifyVenueAdmins("venue-cancelled", "场馆预约已取消", b, "预约单 " + b.getBookingNo() + " 已取消，原因：" + reason);
    }

    @Transactional
    public void noShow(Long id) {
        requireVenueAdmin();
        VenueBooking b = requireBooking(id);
        if (!"已预约".equals(b.getStatus())) throw BizException.of("仅已预约未核销的预约可以记爽约");
        markNoShow(b);
    }

    private void markNoShow(VenueBooking b) {
        b.setStatus("已爽约");
        b.setUpdatedAt(LocalDateTime.now());
        bookingMapper.updateById(b);
        slotMapper.releaseSlot(b.getSlotId());
        notificationService.notify("venue-noshow", "场馆预约已记爽约", List.of(b.getUserId()),
                Map.of("单号", b.getBookingNo(), "场馆", b.getVenueName()), b.getBookingNo() + "NS");
        notifyVenueAdmins("venue-noshow-admin", "场馆预约爽约", b, "预约单 " + b.getBookingNo() + " 超时未核销，已记爽约并释放时段");
    }

    // ==================== 临时闭馆 ====================
    @Transactional
    public Map<String, Object> closeVenue(Long venueId, Map<String, Object> req) {
        requireVenueAdmin();
        Venue v = venueMapper.selectById(venueId);
        if (v == null) throw BizException.notFound("场馆不存在");
        LocalDate start = date(req.get("startDate")), end = date(req.get("endDate"));
        if (start == null || end == null) throw BizException.of("请选择闭馆起止日期");
        if (end.isBefore(start)) throw BizException.of("闭馆结束日期不能早于开始日期");
        if (start.isBefore(LocalDate.now())) throw BizException.of("闭馆开始日期不得早于今天");
        String reason = req.get("reason") == null ? null : String.valueOf(req.get("reason"));
        if (reason == null || reason.isBlank()) throw BizException.of("请填写闭馆原因");
        if (req.get("slotIds") == null) throw BizException.of("请选择需要闭馆的时段");
        List<VenueSlot> slots = slotMapper.selectList(new LambdaQueryWrapper<VenueSlot>().eq(VenueSlot::getVenueId, venueId)
                .between(VenueSlot::getSlotDate, start, end).in(VenueSlot::getStatus, List.of("可约", "已占用")));
        LoginUser u = AuthContext.require();
        int affected = 0;
        List<Long> notified = new ArrayList<>();
        for (VenueSlot s : slots) {
            List<VenueBooking> bookings = bookingMapper.selectList(new LambdaQueryWrapper<VenueBooking>().eq(VenueBooking::getSlotId, s.getId())
                    .in(VenueBooking::getStatus, List.of("待审核", "已预约")));
            for (VenueBooking b : bookings) {
                if (!"已取消".equals(b.getStatus())) {
                    b.setStatus("已取消");
                    b.setCancelReason("场馆闭馆：" + reason);
                    b.setUpdatedAt(LocalDateTime.now());
                    bookingMapper.updateById(b);
                    refundPaid(b, "场馆闭馆", u);
                    notificationService.notify("venue-closure", "场馆临时闭馆通知", List.of(b.getUserId()),
                            Map.of("单号", b.getBookingNo(), "场馆", v.getVenueName(), "原因", reason), b.getBookingNo() + "CLOSE");
                    notified.add(b.getUserId());
                    affected++;
                }
            }
            s.setStatus("已关闭");
            s.setUpdatedAt(LocalDateTime.now());
            slotMapper.updateById(s);
        }
        v.setStatus("暂停开放");
        v.setUpdatedAt(LocalDateTime.now());
        venueMapper.updateById(v);
        VenueClosure c = new VenueClosure();
        c.setTenantId(TenantContext.get());
        c.setVenueId(venueId);
        c.setVenueName(v.getVenueName());
        c.setStartDate(start);
        c.setEndDate(end);
        c.setReason(reason);
        c.setAffectedCount(affected);
        c.setCreatedBy(u.getUserId());
        c.setCreatedAt(LocalDateTime.now());
        closureMapper.insert(c);
        return Map.of("closureId", c.getId(), "affectedCount", affected, "message", "闭馆完成，取消并全额退款 " + affected + " 笔预约");
    }

    // ==================== 列表 / 导出 ====================
    public PageResult<Map<String, Object>> bookings(String keyword, Long venueId, String status, String userType, String date, Boolean mine, int page, int size) {
        LoginUser u = AuthContext.require();
        LambdaQueryWrapper<VenueBooking> w = new LambdaQueryWrapper<>();
        if (Boolean.TRUE.equals(mine) || (!isAdmin(u) && !"学校领导".equals(u.getUserType()) && !u.getRoleNames().contains("后勤管理员"))) {
            w.eq(VenueBooking::getUserId, u.getUserId());
        }
        w.and(keyword != null && !keyword.isBlank(), q -> q.like(VenueBooking::getBookingNo, keyword).or().like(VenueBooking::getUserName, keyword))
                .eq(venueId != null, VenueBooking::getVenueId, venueId)
                .eq(status != null && !status.isBlank(), VenueBooking::getStatus, status)
                .eq(userType != null && !userType.isBlank(), VenueBooking::getUserType, userType)
                .eq(date != null && !date.isBlank(), VenueBooking::getSlotDate, date)
                .orderByDesc(VenueBooking::getId);
        Page<VenueBooking> p = bookingMapper.selectPage(new Page<>(Math.max(page, 1), Math.min(Math.max(size, 1), 100)), w);
        List<Map<String, Object>> rows = new ArrayList<>();
        for (VenueBooking b : p.getRecords()) rows.add(toRow(b));
        return PageResult.of(rows, p.getTotal(), p.getCurrent(), p.getSize());
    }

    public Map<String, Object> detail(Long id) {
        VenueBooking b = requireBooking(id);
        LoginUser u = AuthContext.require();
        if (!isAdmin(u) && !"学校领导".equals(u.getUserType()) && !u.getRoleNames().contains("后勤管理员") && !Objects.equals(b.getUserId(), u.getUserId())) {
            throw BizException.forbidden("无权查看该预约单");
        }
        Map<String, Object> m = toRow(b);
        m.put("payments", paymentMapper.selectList(new LambdaQueryWrapper<PaymentOrder>().eq(PaymentOrder::getBizType, "场馆预约").eq(PaymentOrder::getBizId, b.getId()).orderByDesc(PaymentOrder::getId)));
        return m;
    }

    private Map<String, Object> toRow(VenueBooking b) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", b.getId());
        m.put("bookingNo", b.getBookingNo());
        m.put("venueId", b.getVenueId());
        m.put("venueName", b.getVenueName());
        m.put("slotId", b.getSlotId());
        m.put("slotDate", b.getSlotDate());
        m.put("slotNo", b.getSlotNo());
        m.put("startTime", b.getStartTime());
        m.put("endTime", b.getEndTime());
        m.put("userId", b.getUserId());
        m.put("userName", MaskUtils.maskName(b.getUserName()));
        m.put("userPhone", MaskUtils.maskPhone(b.getUserPhone()));
        m.put("userType", b.getUserType());
        m.put("purpose", b.getPurpose());
        m.put("persons", b.getPersons());
        m.put("status", b.getStatus());
        m.put("verifyCode", b.getVerifyCode());
        m.put("fee", b.getFee());
        m.put("deposit", b.getDeposit());
        m.put("paid", b.getPaid());
        m.put("reviewReason", b.getReviewReason());
        m.put("appealReason", b.getAppealReason());
        m.put("cancelReason", b.getCancelReason());
        m.put("checkinTime", b.getCheckinTime());
        m.put("leaveTime", b.getLeaveTime());
        m.put("overtimeFee", b.getOvertimeFee());
        m.put("overtimeMinutes", b.getOvertimeMinutes());
        m.put("createdAt", b.getCreatedAt());
        return m;
    }

    public List<VenueBooking> exportList(String status, String startDate, String endDate) {
        LoginUser u = AuthContext.require();
        if (!isAdmin(u) && !"学校领导".equals(u.getUserType()) && !u.getRoleNames().contains("后勤管理员")) throw BizException.forbidden("无权导出场馆使用台账");
        return bookingMapper.selectList(new LambdaQueryWrapper<VenueBooking>()
                .eq(status != null && !status.isBlank(), VenueBooking::getStatus, status)
                .ge(startDate != null && !startDate.isBlank(), VenueBooking::getSlotDate, startDate)
                .le(endDate != null && !endDate.isBlank(), VenueBooking::getSlotDate, endDate)
                .orderByDesc(VenueBooking::getId).last("LIMIT 5001"));
    }

    // ==================== 定时任务：爽约、自动结束、待审核超时 ====================
    @Transactional
    public Map<String, Integer> processTimeouts() {
        int noShow = 0, autoFinish = 0, autoReject = 0;
        LocalDateTime now = LocalDateTime.now();
        int grace = paramService.getInt("business.venue.checkinGraceMinutes", 15);
        List<VenueBooking> planned = bookingMapper.selectList(new LambdaQueryWrapper<VenueBooking>().eq(VenueBooking::getStatus, "已预约"));
        for (VenueBooking b : planned) {
            LocalDateTime start = LocalDateTime.of(b.getSlotDate(), LocalTime.parse(b.getStartTime()));
            if (now.isAfter(start.plusMinutes(grace))) {
                markNoShow(b);
                noShow++;
            }
        }
        List<VenueBooking> using = bookingMapper.selectList(new LambdaQueryWrapper<VenueBooking>().eq(VenueBooking::getStatus, "使用中"));
        for (VenueBooking b : using) {
            Venue v = venueMapper.selectById(b.getVenueId());
            LocalDateTime end = LocalDateTime.of(b.getSlotDate(), LocalTime.parse(b.getEndTime()));
            if (now.isAfter(end) && (v == null || now.toLocalTime().isAfter(LocalTime.parse(v.getCloseTime() == null ? "22:00" : v.getCloseTime())))) {
                doFinish(b, end, systemUser());
                autoFinish++;
            }
        }
        List<VenueBooking> pending = bookingMapper.selectList(new LambdaQueryWrapper<VenueBooking>().eq(VenueBooking::getStatus, "待审核").lt(VenueBooking::getCreatedAt, now.minusHours(24)));
        for (VenueBooking b : pending) {
            b.setStatus("已驳回");
            b.setReviewReason("超过 24 小时未审核，系统自动驳回");
            b.setUpdatedAt(now);
            bookingMapper.updateById(b);
            slotMapper.releaseSlot(b.getSlotId());
            refundPaid(b, "用户取消", systemUser());
            notificationService.notify("venue-auto-rejected", "场馆预约超时自动驳回", List.of(b.getUserId()),
                    Map.of("单号", b.getBookingNo(), "原因", "超过 24 小时未审核"), b.getBookingNo() + "AR");
            autoReject++;
        }
        return Map.of("noShow", noShow, "autoFinish", autoFinish, "autoReject", autoReject);
    }

    private LoginUser systemUser() {
        LoginUser s = new LoginUser();
        s.setUserId(0L);
        s.setUsername("系统");
        s.setRealName("系统");
        return s;
    }

    private String str(Object o) {
        return o == null ? null : String.valueOf(o);
    }

    private String strOr(Object o, String def) {
        if (o == null) return def;
        String s = String.valueOf(o);
        return s.isBlank() ? def : s;
    }

    private Long lng(Object o) {
        if (o == null || String.valueOf(o).isBlank()) return null;
        try {
            return Long.valueOf(String.valueOf(o));
        } catch (Exception e) {
            throw BizException.of("数字格式不正确");
        }
    }

    private BigDecimal decimal(Object o) {
        if (o == null || String.valueOf(o).isBlank()) return null;
        try {
            return new BigDecimal(String.valueOf(o));
        } catch (Exception e) {
            throw BizException.of("金额格式不正确");
        }
    }

    private LocalDate date(Object o) {
        if (o == null || String.valueOf(o).isBlank()) return null;
        try {
            return LocalDate.parse(String.valueOf(o).substring(0, 10));
        } catch (Exception e) {
            throw BizException.of("日期格式不正确");
        }
    }
}
