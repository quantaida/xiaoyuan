package com.quantaida.campus.module.errand.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.quantaida.campus.common.*;
import com.quantaida.campus.framework.redis.RedisLock;
import com.quantaida.campus.module.errand.entity.ErrandAppeal;
import com.quantaida.campus.module.errand.entity.ErrandOrder;
import com.quantaida.campus.module.errand.entity.ErrandSettlement;
import com.quantaida.campus.module.errand.mapper.ErrandAppealMapper;
import com.quantaida.campus.module.errand.mapper.ErrandOrderMapper;
import com.quantaida.campus.module.errand.mapper.ErrandSettlementMapper;
import com.quantaida.campus.module.system.entity.SysUser;
import com.quantaida.campus.module.system.mapper.SysUserMapper;
import com.quantaida.campus.module.system.service.NotificationService;
import com.quantaida.campus.module.system.service.ParamService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.*;

@Service
@RequiredArgsConstructor
public class ErrandService {
    private final ErrandOrderMapper orderMapper;
    private final ErrandSettlementMapper settlementMapper;
    private final ErrandAppealMapper appealMapper;
    private final SysUserMapper userMapper;
    private final NotificationService notificationService;
    private final ParamService paramService;
    private final RedisLock redisLock;

    private boolean isOps(LoginUser u) {
        return List.of("学校管理员", "平台运营").contains(u.getUserType());
    }

    private boolean isCourier(LoginUser u) {
        return u.getRoleNames().contains("跑腿接单员") || "跑腿接单员".equals(u.getUserType());
    }

    private void notifyOps(String node, String title, String content, String bizNo) {
        List<SysUser> admins = userMapper.selectList(new LambdaQueryWrapper<SysUser>().in(SysUser::getUserType, List.of("学校管理员", "平台运营")).eq(SysUser::getStatus, 1));
        notificationService.notify(node, title, admins.stream().map(SysUser::getId).toList(), Map.of("内容", content), bizNo);
    }

    public ErrandOrder require(Long id) {
        ErrandOrder o = orderMapper.selectById(id);
        if (o == null) throw BizException.notFound("跑腿订单不存在");
        return o;
    }

    @Transactional
    public Map<String, Object> submit(Map<String, Object> req) {
        LoginUser u = AuthContext.require();
        if (List.of("学校管理员", "平台运营").contains(u.getUserType())) throw BizException.of("管理员账号不支持下跑腿订单");
        SysUser me = userMapper.selectById(u.getUserId());
        if (me == null) throw BizException.of("用户不存在");
        if (me.getCertified() == null || me.getCertified() != 1) throw BizException.of("请先完成实名认证");
        int daily = paramService.getInt("business.errand.dailyLimit", 5);
        long today = orderMapper.selectCount(new LambdaQueryWrapper<ErrandOrder>().eq(ErrandOrder::getUserId, u.getUserId())
                .ge(ErrandOrder::getCreatedAt, LocalDate.now().atStartOfDay()));
        if (today >= daily) throw BizException.of("单日下单数已达上限（" + daily + " 单）");
        String pc = strOr(req.get("pickupCampus"), "主校区"), pb = str(req.get("pickupBuilding")), pd = str(req.get("pickupDetail"));
        String dc = strOr(req.get("deliveryCampus"), "主校区"), db = str(req.get("deliveryBuilding")), dd = str(req.get("deliveryDetail"));
        if (pb == null || pb.isBlank() || db == null || db.isBlank()) throw BizException.of("请填写取件与送达地点");
        String pickup = pc + pb + (pd == null ? "" : pd);
        String delivery = dc + db + (dd == null ? "" : dd);
        if (pickup.equals(delivery)) throw BizException.of("取件地点与送达地点不能相同");
        String itemDesc = str(req.get("itemDesc"));
        if (itemDesc == null || itemDesc.isBlank()) throw BizException.of("请填写物品说明");
        if (itemDesc.length() > 100) throw BizException.of("物品说明不能超过 100 字");
        LocalDateTime expect = dt(req.get("expectTime"));
        if (expect == null) throw BizException.of("请选择期望送达时间");
        if (expect.isBefore(LocalDateTime.now().plusMinutes(30))) throw BizException.of("期望送达时间不得早于当前时间 30 分钟后");
        BigDecimal fee = dec(req.get("errandFee"));
        if (fee == null || fee.compareTo(BigDecimal.ZERO) <= 0) throw BizException.of("请填写大于 0 的跑腿费");
        if (fee.compareTo(new BigDecimal("1000")) > 0) throw BizException.of("跑腿费不能超过 1000 元");
        ErrandOrder o = new ErrandOrder();
        o.setTenantId(TenantContext.get());
        o.setOrderNo(BizNo.gen("PT"));
        o.setUserId(u.getUserId());
        o.setUserName(me.getRealName());
        o.setUserPhone(me.getPhone());
        o.setPickupCampus(pc);
        o.setPickupBuilding(pb);
        o.setPickupDetail(pd);
        o.setDeliveryCampus(dc);
        o.setDeliveryBuilding(db);
        o.setDeliveryDetail(dd);
        o.setItemDesc(itemDesc);
        o.setExpectTime(expect);
        o.setErrandFee(fee);
        o.setRemark(str(req.get("remark")));
        o.setStatus("待接单");
        o.setAutoConfirmed(0);
        o.setCreatedAt(LocalDateTime.now());
        o.setUpdatedAt(LocalDateTime.now());
        o.setDeleted(0);
        orderMapper.insert(o);
        return Map.of("id", o.getId(), "orderNo", o.getOrderNo(), "status", o.getStatus(), "message", "下单成功，订单已进入待接单大厅");
    }

    @Transactional
    public Map<String, Object> grab(Long id) {
        LoginUser u = AuthContext.require();
        if (!isCourier(u)) throw BizException.forbidden("仅跑腿接单员可以接单");
        SysUser me = userMapper.selectById(u.getUserId());
        if (me == null) throw BizException.of("用户不存在");
        if (me.getCertified() == null || me.getCertified() != 1) throw BizException.of("请先完成实名认证");
        if (me.getBanned() != null && me.getBanned() == 1) throw BizException.of("当前账号已被限制接单");
        String lockKey = "campus:" + TenantContext.get() + ":errand:grab:" + id;
        String token = redisLock.tryLock(lockKey, 8);
        if (token == null) throw BizException.conflict("这单被抢走了");
        try {
            ErrandOrder o = require(id);
            if (Objects.equals(o.getUserId(), u.getUserId())) throw BizException.of("不能接自己下的订单");
            if (!"待接单".equals(o.getStatus())) throw BizException.conflict("这单被抢走了");
            int max = paramService.getInt("business.errand.maxHoldingOrders", 5);
            long holding = orderMapper.selectCount(new LambdaQueryWrapper<ErrandOrder>().eq(ErrandOrder::getCourierId, u.getUserId()).in(ErrandOrder::getStatus, List.of("已接单", "已取件")));
            if (holding >= max) throw BizException.of("同时持有的进行中订单已达上限（" + max + " 单），请先完成现有订单");
            LocalDateTime now = LocalDateTime.now();
            int updated = orderMapper.update(null, new LambdaUpdateWrapper<ErrandOrder>().eq(ErrandOrder::getId, id).eq(ErrandOrder::getStatus, "待接单")
                    .set(ErrandOrder::getCourierId, u.getUserId()).set(ErrandOrder::getCourierName, me.getRealName())
                    .set(ErrandOrder::getCourierPhone, me.getPhone()).set(ErrandOrder::getAcceptTime, now)
                    .set(ErrandOrder::getStatus, "已接单").set(ErrandOrder::getUpdatedAt, now));
            if (updated == 0) throw BizException.conflict("这单被抢走了");
            notificationService.notify("errand-grabbed", "跑腿订单已被接单", List.of(o.getUserId()),
                    Map.of("单号", o.getOrderNo(), "接单员", MaskUtils.maskName(me.getRealName())), o.getOrderNo() + "GRAB");
            return Map.of("id", id, "status", "已接单", "message", "接单成功，请尽快取件");
        } finally {
            redisLock.unlock(lockKey, token);
        }
    }

    private ErrandOrder courierOrder(Long id, String... allowed) {
        LoginUser u = AuthContext.require();
        ErrandOrder o = require(id);
        if (!Objects.equals(o.getCourierId(), u.getUserId())) throw BizException.forbidden("仅本单接单员可以操作");
        if (allowed.length > 0 && !Arrays.asList(allowed).contains(o.getStatus())) {
            throw BizException.of("跑腿订单当前状态为「" + o.getStatus() + "」，不能执行该操作");
        }
        return o;
    }

    @Transactional
    public void pickup(Long id, Map<String, Object> req) {
        ErrandOrder o = courierOrder(id, "已接单");
        String photo = photo(req);
        if (photo == null) throw BizException.of("请上传取件凭证照片");
        o.setStatus("已取件");
        o.setPickupTime(LocalDateTime.now());
        o.setPickupPhoto(photo);
        o.setUpdatedAt(LocalDateTime.now());
        orderMapper.updateById(o);
        notificationService.notify("errand-picked", "跑腿订单已取件", List.of(o.getUserId()), Map.of("单号", o.getOrderNo()), o.getOrderNo() + "PICK");
    }

    @Transactional
    public void deliver(Long id, Map<String, Object> req) {
        ErrandOrder o = courierOrder(id, "已取件");
        String photo = photo(req);
        if (photo == null) throw BizException.of("请上传送达凭证照片");
        o.setStatus("已送达");
        o.setDeliveryTime(LocalDateTime.now());
        o.setDeliveryPhoto(photo);
        o.setUpdatedAt(LocalDateTime.now());
        orderMapper.updateById(o);
        notificationService.notify("errand-delivered", "跑腿订单已送达", List.of(o.getUserId()),
                Map.of("单号", o.getOrderNo()), o.getOrderNo() + "DELIVER");
    }

    private String photo(Map<String, Object> req) {
        if (req == null) return null;
        Object p = req.get("photo") != null ? req.get("photo") : req.get("photos");
        if (p == null) return null;
        if (p instanceof String s) return s.isBlank() ? null : s;
        try {
            return new com.fasterxml.jackson.databind.ObjectMapper().writeValueAsString(p);
        } catch (Exception e) {
            return String.valueOf(p);
        }
    }

    @Transactional
    public void confirm(Long id) {
        LoginUser u = AuthContext.require();
        ErrandOrder o = require(id);
        if (!Objects.equals(o.getUserId(), u.getUserId())) throw BizException.forbidden("仅下单人可以确认完成");
        if (!"已送达".equals(o.getStatus())) throw BizException.of("跑腿订单当前状态为「" + o.getStatus() + "」，不能确认完成");
        doComplete(o, false);
    }

    private void doComplete(ErrandOrder o, boolean auto) {
        LocalDateTime now = LocalDateTime.now();
        o.setStatus("已完成");
        o.setConfirmTime(now);
        o.setAutoConfirmed(auto ? 1 : 0);
        o.setUpdatedAt(now);
        orderMapper.updateById(o);
        if (settlementMapper.selectCount(new LambdaQueryWrapper<ErrandSettlement>().eq(ErrandSettlement::getOrderId, o.getId())) == 0) {
            BigDecimal rate = paramService.getDecimal("business.errand.commissionRate", new BigDecimal("0.1"));
            if (rate.compareTo(BigDecimal.ONE) > 0) rate = rate.divide(BigDecimal.valueOf(100), 4, RoundingMode.HALF_UP);
            BigDecimal fee = o.getErrandFee() == null ? BigDecimal.ZERO : o.getErrandFee();
            BigDecimal commission = fee.multiply(rate).setScale(2, RoundingMode.HALF_UP);
            ErrandSettlement s = new ErrandSettlement();
            s.setTenantId(TenantContext.get());
            s.setOrderId(o.getId());
            s.setOrderNo(o.getOrderNo());
            s.setCourierId(o.getCourierId());
            s.setCourierName(o.getCourierName());
            s.setOrderAmount(fee);
            s.setCommissionRate(rate);
            s.setCommissionAmount(commission);
            s.setCourierIncome(fee.subtract(commission));
            s.setSettleStatus("待结算");
            s.setCreatedAt(now);
            s.setUpdatedAt(now);
            settlementMapper.insert(s);
        }
        if (o.getCourierId() != null) {
            notificationService.notify(auto ? "errand-auto-complete" : "errand-confirmed", auto ? "跑腿订单超时自动完成" : "跑腿订单已完成", List.of(o.getCourierId()),
                    Map.of("单号", o.getOrderNo()), o.getOrderNo() + (auto ? "AUTO" : "DONE"));
        }
    }

    @Transactional
    public void cancel(Long id, Map<String, Object> req) {
        LoginUser u = AuthContext.require();
        ErrandOrder o = require(id);
        boolean ops = isOps(u);
        boolean owner = Objects.equals(o.getUserId(), u.getUserId());
        if (!ops && !owner) throw BizException.forbidden("无权取消该订单");
        if (!List.of("待接单", "已接单").contains(o.getStatus())) throw BizException.of("订单已取件，不能取消，如有争议请发起申诉");
        String reason = req == null || req.get("reason") == null ? null : String.valueOf(req.get("reason"));
        if (owner && !ops && "已接单".equals(o.getStatus()) && (reason == null || reason.isBlank())) {
            throw BizException.of("已接单的订单取消必须填写原因");
        }
        o.setStatus("已取消");
        o.setCancelReason(reason == null || reason.isBlank() ? "下单人取消" : reason);
        o.setCancelResponsible(ops ? "平台运营" : ("已接单".equals(o.getStatus()) ? "接单员" : "下单人"));
        o.setUpdatedAt(LocalDateTime.now());
        orderMapper.updateById(o);
        if (o.getCourierId() != null) {
            notificationService.notify("errand-cancelled", "跑腿订单已取消", List.of(o.getCourierId()), Map.of("单号", o.getOrderNo(), "原因", o.getCancelReason()), o.getOrderNo() + "CANCEL");
        }
        if (!Objects.equals(o.getUserId(), u.getUserId())) {
            notificationService.notify("errand-cancelled", "跑腿订单已取消", List.of(o.getUserId()), Map.of("单号", o.getOrderNo(), "原因", o.getCancelReason()), o.getOrderNo() + "CANCEL");
        }
    }

    @Transactional
    public Map<String, Object> appeal(Long id, Map<String, Object> req) {
        LoginUser u = AuthContext.require();
        ErrandOrder o = require(id);
        boolean isOwner = Objects.equals(o.getUserId(), u.getUserId());
        boolean isCourier = Objects.equals(o.getCourierId(), u.getUserId());
        if (!isOwner && !isCourier) throw BizException.forbidden("仅下单人或接单员可以申诉");
        if (!"已完成".equals(o.getStatus())) throw BizException.of("仅已完成的订单可以申诉");
        String reason = req == null || req.get("reason") == null ? null : String.valueOf(req.get("reason"));
        if (reason == null || reason.isBlank()) throw BizException.of("请填写申诉理由");
        if (appealMapper.selectCount(new LambdaQueryWrapper<ErrandAppeal>().eq(ErrandAppeal::getOrderId, id).in(ErrandAppeal::getStatus, List.of("待处理", "已处理"))) > 0) {
            throw BizException.of("该订单已发起过申诉，请等待处理");
        }
        ErrandAppeal a = new ErrandAppeal();
        a.setTenantId(TenantContext.get());
        a.setOrderId(id);
        a.setOrderNo(o.getOrderNo());
        a.setAppellantId(u.getUserId());
        a.setAppellantRole(isOwner ? "下单人" : "接单员");
        a.setReason(reason);
        a.setEvidencePhotos(req.get("evidencePhotos") == null ? null : String.valueOf(req.get("evidencePhotos")));
        a.setStatus("待处理");
        a.setCreatedAt(LocalDateTime.now());
        a.setUpdatedAt(LocalDateTime.now());
        appealMapper.insert(a);
        notifyOps("errand-appeal", "跑腿订单申诉待处理", "订单 " + o.getOrderNo() + " 被 " + a.getAppellantRole() + " 申诉：" + reason, "APPEAL" + a.getId());
        return Map.of("id", a.getId(), "message", "申诉已提交，平台运营将介入处理");
    }

    @Transactional
    public void handleAppeal(Long appealId, Map<String, Object> req) {
        LoginUser u = AuthContext.require();
        if (!isOps(u)) throw BizException.forbidden("仅平台运营可以处置申诉");
        ErrandAppeal a = appealMapper.selectById(appealId);
        if (a == null) throw BizException.notFound("申诉记录不存在");
        if (!"待处理".equals(a.getStatus())) throw BizException.of("该申诉已处理");
        String conclusion = req == null || req.get("conclusion") == null ? null : String.valueOf(req.get("conclusion"));
        String responsibility = req == null || req.get("responsibility") == null ? null : String.valueOf(req.get("responsibility"));
        if (conclusion == null || conclusion.isBlank()) throw BizException.of("请填写仲裁结论");
        if (!List.of("接单员责任", "下单人责任", "双方无责").contains(responsibility)) throw BizException.of("请判定责任方（接单员责任 / 下单人责任 / 双方无责）");
        a.setStatus("已处理");
        a.setConclusion(conclusion);
        a.setResponsibility(responsibility);
        a.setHandlerId(u.getUserId());
        a.setHandlerName(u.getRealName());
        a.setHandledAt(LocalDateTime.now());
        a.setUpdatedAt(LocalDateTime.now());
        appealMapper.updateById(a);
        notificationService.notify("errand-appeal-done", "申诉处理结果", List.of(a.getAppellantId()),
                Map.of("订单", a.getOrderNo(), "结论", conclusion), "APPEAL" + a.getId() + "DONE");
    }

    public PageResult<Map<String, Object>> list(String mode, String keyword, String status, Long courierId, int page, int size) {
        LoginUser u = AuthContext.require();
        LambdaQueryWrapper<ErrandOrder> w = new LambdaQueryWrapper<>();
        String m = mode == null ? "auto" : mode;
        if ("hall".equals(m)) {
            w.eq(ErrandOrder::getStatus, "待接单");
        } else if ("mine".equals(m) || ("auto".equals(m) && !isOps(u) && !isCourier(u))) {
            w.eq(ErrandOrder::getUserId, u.getUserId());
        } else if ("taken".equals(m) || ("auto".equals(m) && isCourier(u))) {
            if (isCourier(u) && !isOps(u)) w.eq(ErrandOrder::getCourierId, u.getUserId());
        }
        w.like(keyword != null && !keyword.isBlank(), ErrandOrder::getOrderNo, keyword)
                .eq(status != null && !status.isBlank(), ErrandOrder::getStatus, status)
                .eq(courierId != null, ErrandOrder::getCourierId, courierId)
                .orderByDesc(ErrandOrder::getId);
        Page<ErrandOrder> p = orderMapper.selectPage(new Page<>(Math.max(page, 1), Math.min(Math.max(size, 1), 100)), w);
        List<Map<String, Object>> rows = new ArrayList<>();
        for (ErrandOrder o : p.getRecords()) rows.add(toRow(o, isOps(u) || Objects.equals(o.getUserId(), u.getUserId()) || Objects.equals(o.getCourierId(), u.getUserId())));
        return PageResult.of(rows, p.getTotal(), p.getCurrent(), p.getSize());
    }

    public Map<String, Object> detail(Long id) {
        ErrandOrder o = require(id);
        LoginUser u = AuthContext.require();
        boolean privileged = isOps(u) || "学校领导".equals(u.getUserType()) || Objects.equals(o.getUserId(), u.getUserId()) || Objects.equals(o.getCourierId(), u.getUserId());
        if (!privileged) throw BizException.forbidden("无权查看该跑腿订单");
        Map<String, Object> m = toRow(o, true);
        m.put("appeals", appealMapper.selectList(new LambdaQueryWrapper<ErrandAppeal>().eq(ErrandAppeal::getOrderId, id).orderByDesc(ErrandAppeal::getId)));
        return m;
    }

    private Map<String, Object> toRow(ErrandOrder o, boolean privileged) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", o.getId());
        m.put("orderNo", o.getOrderNo());
        m.put("userId", o.getUserId());
        m.put("userName", MaskUtils.maskName(o.getUserName()));
        m.put("userPhone", MaskUtils.maskPhone(o.getUserPhone()));
        m.put("pickupCampus", o.getPickupCampus());
        m.put("pickupBuilding", o.getPickupBuilding());
        m.put("pickupDetail", o.getPickupDetail());
        m.put("deliveryCampus", o.getDeliveryCampus());
        m.put("deliveryBuilding", o.getDeliveryBuilding());
        m.put("deliveryDetail", o.getDeliveryDetail());
        m.put("itemDesc", o.getItemDesc());
        m.put("expectTime", o.getExpectTime());
        m.put("errandFee", o.getErrandFee());
        m.put("remark", o.getRemark());
        m.put("status", o.getStatus());
        m.put("courierId", o.getCourierId());
        m.put("courierName", o.getCourierName() == null ? null : MaskUtils.maskName(o.getCourierName()));
        m.put("courierPhone", o.getCourierPhone() == null ? null : MaskUtils.maskPhone(o.getCourierPhone()));
        m.put("acceptTime", o.getAcceptTime());
        m.put("pickupTime", o.getPickupTime());
        m.put("pickupPhoto", o.getPickupPhoto());
        m.put("deliveryTime", o.getDeliveryTime());
        m.put("deliveryPhoto", o.getDeliveryPhoto());
        m.put("confirmTime", o.getConfirmTime());
        m.put("autoConfirmed", o.getAutoConfirmed());
        m.put("cancelReason", o.getCancelReason());
        m.put("cancelResponsible", o.getCancelResponsible());
        m.put("createdAt", o.getCreatedAt());
        return m;
    }

    public PageResult<Map<String, Object>> appeals(String status, int page, int size) {
        LoginUser u = AuthContext.require();
        if (!isOps(u) && !"学校领导".equals(u.getUserType())) throw BizException.forbidden("无权查看申诉列表");
        Page<ErrandAppeal> p = appealMapper.selectPage(new Page<>(Math.max(page, 1), Math.min(Math.max(size, 1), 100)),
                new LambdaQueryWrapper<ErrandAppeal>().eq(status != null && !status.isBlank(), ErrandAppeal::getStatus, status).orderByDesc(ErrandAppeal::getId));
        List<Map<String, Object>> rows = new ArrayList<>();
        for (ErrandAppeal a : p.getRecords()) {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("id", a.getId());
            m.put("orderId", a.getOrderId());
            m.put("orderNo", a.getOrderNo());
            m.put("appellantRole", a.getAppellantRole());
            m.put("reason", a.getReason());
            m.put("evidencePhotos", a.getEvidencePhotos());
            m.put("status", a.getStatus());
            m.put("conclusion", a.getConclusion());
            m.put("responsibility", a.getResponsibility());
            m.put("handlerName", a.getHandlerName());
            m.put("handledAt", a.getHandledAt());
            m.put("createdAt", a.getCreatedAt());
            rows.add(m);
        }
        return PageResult.of(rows, p.getTotal(), p.getCurrent(), p.getSize());
    }

    public List<ErrandOrder> exportList(String status, Long courierId, String startDate, String endDate) {
        LoginUser u = AuthContext.require();
        if (!isOps(u) && !"学校领导".equals(u.getUserType())) throw BizException.forbidden("无权导出跑腿流水");
        return orderMapper.selectList(new LambdaQueryWrapper<ErrandOrder>()
                .eq(status != null && !status.isBlank(), ErrandOrder::getStatus, status)
                .eq(courierId != null, ErrandOrder::getCourierId, courierId)
                .ge(startDate != null && !startDate.isBlank(), ErrandOrder::getCreatedAt, startDate == null ? null : startDate + " 00:00:00")
                .le(endDate != null && !endDate.isBlank(), ErrandOrder::getCreatedAt, endDate == null ? null : endDate + " 23:59:59")
                .orderByDesc(ErrandOrder::getId).last("LIMIT 5001"));
    }

    public BigDecimal commissionOf(ErrandOrder o) {
        ErrandSettlement s = settlementMapper.selectOne(new LambdaQueryWrapper<ErrandSettlement>().eq(ErrandSettlement::getOrderId, o.getId()).last("LIMIT 1"));
        return s == null ? BigDecimal.ZERO : s.getCommissionAmount();
    }

    // ==================== 定时任务 ====================
    @Transactional
    public Map<String, Integer> processTimeouts() {
        int remind = 0, autoComplete = 0;
        LocalDateTime now = LocalDateTime.now();
        int grabMinutes = paramService.getInt("business.errand.grabTimeoutMinutes", 30);
        for (ErrandOrder o : orderMapper.selectList(new LambdaQueryWrapper<ErrandOrder>().eq(ErrandOrder::getStatus, "待接单").lt(ErrandOrder::getCreatedAt, now.minusMinutes(grabMinutes)))) {
            notificationService.notify("errand-grab-timeout", "跑腿订单暂无人接单", List.of(o.getUserId()),
                    Map.of("单号", o.getOrderNo()), o.getOrderNo() + "GRABTO");
            remind++;
        }
        for (ErrandOrder o : orderMapper.selectList(new LambdaQueryWrapper<ErrandOrder>().eq(ErrandOrder::getStatus, "已接单").lt(ErrandOrder::getAcceptTime, now.minusHours(1)))) {
            if (o.getCourierId() != null) notificationService.notify("errand-pickup-timeout", "请尽快取件", List.of(o.getCourierId()), Map.of("单号", o.getOrderNo()), o.getOrderNo() + "PICKTO");
            remind++;
        }
        for (ErrandOrder o : orderMapper.selectList(new LambdaQueryWrapper<ErrandOrder>().eq(ErrandOrder::getStatus, "已取件").lt(ErrandOrder::getPickupTime, now.minusHours(2)))) {
            List<Long> ids = new ArrayList<>();
            if (o.getCourierId() != null) ids.add(o.getCourierId());
            ids.add(o.getUserId());
            notificationService.notify("errand-deliver-timeout", "跑腿订单请尽快送达", ids, Map.of("单号", o.getOrderNo()), o.getOrderNo() + "DELTO");
            remind++;
        }
        int autoHours = paramService.getInt("business.errand.autoConfirmHours", 24);
        for (ErrandOrder o : orderMapper.selectList(new LambdaQueryWrapper<ErrandOrder>().eq(ErrandOrder::getStatus, "已送达").lt(ErrandOrder::getDeliveryTime, now.minusHours(autoHours)))) {
            doComplete(o, true);
            autoComplete++;
        }
        return Map.of("remind", remind, "autoComplete", autoComplete);
    }

    private String str(Object o) {
        return o == null ? null : String.valueOf(o);
    }

    private String strOr(Object o, String def) {
        if (o == null) return def;
        String s = String.valueOf(o);
        return s.isBlank() ? def : s;
    }

    private BigDecimal dec(Object o) {
        if (o == null || String.valueOf(o).isBlank()) return null;
        try {
            return new BigDecimal(String.valueOf(o));
        } catch (Exception e) {
            throw BizException.of("金额格式不正确");
        }
    }

    private LocalDateTime dt(Object o) {
        if (o == null || String.valueOf(o).isBlank()) return null;
        try {
            return LocalDateTime.parse(String.valueOf(o).replace(' ', 'T'));
        } catch (Exception e) {
            throw BizException.of("时间格式不正确");
        }
    }
}
