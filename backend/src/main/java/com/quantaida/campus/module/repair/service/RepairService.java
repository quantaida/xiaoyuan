package com.quantaida.campus.module.repair.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.quantaida.campus.common.*;
import com.quantaida.campus.framework.util.IpUtils;
import com.quantaida.campus.module.repair.entity.RepairDispatchRule;
import com.quantaida.campus.module.repair.entity.RepairLog;
import com.quantaida.campus.module.repair.entity.RepairOrder;
import com.quantaida.campus.module.repair.mapper.RepairDispatchRuleMapper;
import com.quantaida.campus.module.repair.mapper.RepairLogMapper;
import com.quantaida.campus.module.repair.mapper.RepairOrderMapper;
import com.quantaida.campus.module.settlement.entity.PaymentOrder;
import com.quantaida.campus.module.settlement.mapper.PaymentOrderMapper;
import com.quantaida.campus.module.system.entity.SysUser;
import com.quantaida.campus.module.system.mapper.SysUserMapper;
import com.quantaida.campus.module.system.service.DictService;
import com.quantaida.campus.module.system.service.NotificationService;
import com.quantaida.campus.module.system.service.ParamService;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.*;

@Service
@RequiredArgsConstructor
public class RepairService {
    private final RepairOrderMapper orderMapper;
    private final RepairLogMapper logMapper;
    private final RepairDispatchRuleMapper ruleMapper;
    private final SysUserMapper userMapper;
    private final PaymentOrderMapper paymentMapper;
    private final NotificationService notificationService;
    private final ParamService paramService;
    private final DictService dictService;

    private boolean isAdmin(LoginUser u) {
        return "学校管理员".equals(u.getUserType()) || "平台运营".equals(u.getUserType());
    }

    private boolean isWorker(LoginUser u) {
        return "维修师傅".equals(u.getUserType()) || u.getRoleNames().contains("维修师傅");
    }

    public RepairOrder require(Long id) {
        RepairOrder o = orderMapper.selectById(id);
        if (o == null) {
            throw BizException.notFound("报修单不存在");
        }
        LoginUser u = AuthContext.require();
        if (isAdmin(u) || "学校领导".equals(u.getUserType())) {
            return o;
        }
        if (isWorker(u) && Objects.equals(o.getWorkerId(), u.getUserId())) {
            return o;
        }
        if (Objects.equals(o.getReporterId(), u.getUserId())) {
            return o;
        }
        // 跨租户/越权资源访问：写安全审计并拒绝
        com.quantaida.campus.module.system.entity.SysAuditLog log = new com.quantaida.campus.module.system.entity.SysAuditLog();
        log.setTenantId(TenantContext.get());
        log.setOperatorId(u.getUserId());
        log.setOperatorName(u.getUsername());
        log.setModule("访问控制");
        log.setAction("越权访问");
        log.setTarget("尝试访问无权报修单 id=" + id);
        log.setResult("拒绝");
        throw BizException.forbidden("无权查看该报修单");
    }

    @Transactional
    public Map<String, Object> submit(Map<String, Object> req) {
        LoginUser u = AuthContext.require();
        if (isAdmin(u) || isWorker(u)) {
            throw BizException.of("仅学生与教职工可以提交报修");
        }
        String building = str(req.get("building"));
        String room = str(req.get("room"));
        String faultType = str(req.get("faultType"));
        String description = str(req.get("description"));
        String photos = photosJson(req.get("photos"));
        if (building == null || building.isBlank() || room == null || room.isBlank()) throw BizException.of("请填写校区楼宇与房间");
        if (faultType == null || faultType.isBlank()) throw BizException.of("请选择故障类型");
        if (description == null || description.length() < 5) throw BizException.of("故障描述至少填写 5 个字");
        if (description.length() > 200) throw BizException.of("故障描述不能超过 200 个字");
        if (photos == null || photos.isBlank() || "[]".equals(photos)) throw BizException.of("请至少上传 1 张现场照片");
        // 同一房间同类型 24 小时内重复提交：并入原单
        LocalDateTime since = LocalDateTime.now().minusHours(24);
        RepairOrder exist = orderMapper.selectOne(new LambdaQueryWrapper<RepairOrder>()
                .eq(RepairOrder::getBuilding, building).eq(RepairOrder::getRoom, room).eq(RepairOrder::getFaultType, faultType)
                .ge(RepairOrder::getCreatedAt, since).notIn(RepairOrder::getStatus, List.of("已取消", "已完成"))
                .orderByDesc(RepairOrder::getId).last("LIMIT 1"));
        if (exist != null) {
            addLog(exist.getId(), "重复提交", exist.getStatus(), exist.getStatus(), u, "24 小时内同一房间同类型重复提交，已并入原单", null);
            Map<String, Object> out = new LinkedHashMap<>();
            out.put("id", exist.getId());
            out.put("orderNo", exist.getOrderNo());
            out.put("merged", true);
            out.put("status", exist.getStatus());
            out.put("message", "24 小时内同一房间同一故障类型已有报修单，已为您并入原单 " + exist.getOrderNo());
            return out;
        }
        SysUser reporter = userMapper.selectById(u.getUserId());
        int responseMinutes = paramService.getInt("business.repair.responseMinutes", 30);
        RepairOrder o = new RepairOrder();
        o.setTenantId(TenantContext.get());
        o.setOrderNo(BizNo.gen("BX"));
        o.setReporterId(u.getUserId());
        o.setReporterName(str(req.get("reporterName")) != null ? str(req.get("reporterName")) : (reporter == null ? u.getRealName() : reporter.getRealName()));
        o.setReporterPhone(str(req.get("reporterPhone")) != null ? str(req.get("reporterPhone")) : (reporter == null ? "" : reporter.getPhone()));
        o.setCampusId(longVal(req.get("campusId")));
        o.setCampusName(strOr(req.get("campusName"), "主校区"));
        o.setBuilding(building);
        o.setRoom(room);
        o.setFaultType(faultType);
        o.setDescription(description);
        o.setPhotos(photos);
        o.setExpectTime(str(req.get("expectTime")));
        o.setStatus("待派单");
        o.setResponseDeadline(LocalDateTime.now().plusMinutes(responseMinutes));
        o.setTimeoutFlag(0);
        o.setEscalated(0);
        o.setReturnCount(0);
        o.setAutoAccepted(0);
        o.setMaterialFee(BigDecimal.ZERO);
        o.setCreatedAt(LocalDateTime.now());
        o.setUpdatedAt(LocalDateTime.now());
        o.setDeleted(0);
        orderMapper.insert(o);
        addLog(o.getId(), "提交报修", null, "待派单", u, "报修提交成功，预计 " + responseMinutes + " 分钟内响应", null);
        // 自动派单：命中规则且师傅在岗、未超持单上限
        boolean auto = autoDispatch(o, u, "系统自动派单");
        if (!auto) {
            notifyAdmins("repair-submitted", "报修待派单", o, "报修单 " + o.getOrderNo() + " 等待派单");
        }
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("id", o.getId());
        out.put("orderNo", o.getOrderNo());
        out.put("status", o.getStatus());
        out.put("merged", false);
        out.put("responseMinutes", responseMinutes);
        out.put("autoDispatched", auto);
        out.put("message", auto ? "报修提交成功，已自动派单" : "报修提交成功，预计 " + responseMinutes + " 分钟内响应");
        return out;
    }

    private boolean autoDispatch(RepairOrder o, LoginUser operator, String remark) {
        List<RepairDispatchRule> rules = ruleMapper.selectList(new LambdaQueryWrapper<RepairDispatchRule>()
                .eq(RepairDispatchRule::getEnabled, 1).orderByAsc(RepairDispatchRule::getPriority));
        for (RepairDispatchRule r : rules) {
            boolean matchBuilding = r.getBuilding() == null || r.getBuilding().isBlank() || r.getBuilding().equals(o.getBuilding());
            boolean matchType = r.getFaultType() == null || r.getFaultType().isBlank() || r.getFaultType().equals(o.getFaultType());
            if (matchBuilding && matchType && workerEligible(r.getWorkerId(), null)) {
                doDispatch(o, r.getWorkerId(), remark == null ? "系统自动派单" : remark, operator);
                return true;
            }
        }
        return false;
    }

    private boolean workerEligible(Long workerId, Long excludeOrderId) {
        SysUser w = workerId == null ? null : userMapper.selectById(workerId);
        if (w == null || !"在岗".equals(w.getWorkStatus()) || w.getStatus() == null || w.getStatus() != 1 || (w.getBanned() != null && w.getBanned() == 1)) {
            return false;
        }
        int max = paramService.getInt("business.repair.maxOpenOrders", 8);
        long open = orderMapper.countOpenByWorker(workerId) - (excludeOrderId == null ? 0 : 1);
        return open < max;
    }

    private void doDispatch(RepairOrder o, Long workerId, String remark, LoginUser operator) {
        SysUser w = userMapper.selectById(workerId);
        if (w == null) throw BizException.of("维修师傅不存在");
        if (!"在岗".equals(w.getWorkStatus())) throw BizException.of("该师傅当前不在岗，请另选");
        if (w.getStatus() == null || w.getStatus() != 1 || (w.getBanned() != null && w.getBanned() == 1)) throw BizException.of("该师傅当前不可接单，请另选");
        int max = paramService.getInt("business.repair.maxOpenOrders", 8);
        if (orderMapper.countOpenByWorker(workerId) >= max) {
            throw BizException.of("该师傅当前未完工单已达上限（" + max + " 单），请另选");
        }
        String from = o.getStatus();
        o.setWorkerId(workerId);
        o.setWorkerName(w.getRealName());
        o.setDispatchRemark(remark);
        o.setStatus("已派单");
        o.setDispatchTime(LocalDateTime.now());
        o.setAcceptTime(null);
        o.setUpdatedAt(LocalDateTime.now());
        orderMapper.updateById(o);
        addLog(o.getId(), "派单", from, "已派单", operator, "指派师傅：" + w.getRealName() + (remark == null ? "" : "，备注：" + remark), null);
        notificationService.notify("repair-dispatched", "报修派单", List.of(workerId),
                Map.of("单号", o.getOrderNo(), "位置", o.getBuilding() + o.getRoom()), o.getOrderNo());
    }

    @Transactional
    public void dispatch(Long id, Map<String, Object> req) {
        LoginUser u = AuthContext.require();
        Perm.require("repair:dispatch");
        RepairOrder o = orderMapper.selectById(id);
        if (o == null) throw BizException.notFound("报修单不存在");
        if ("已完成".equals(o.getStatus())) throw BizException.of("该报修单已完工，不能再派单");
        if (!"待派单".equals(o.getStatus())) throw BizException.of("该报修单当前状态为「" + o.getStatus() + "」，不能派单");
        Long workerId = longVal(req.get("workerId"));
        if (workerId == null) throw BizException.of("请选择维修师傅");
        doDispatch(o, workerId, str(req.get("remark")), u);
    }

    @Transactional
    public void autoDispatchById(Long id) {
        Perm.require("repair:dispatch");
        LoginUser u = AuthContext.require();
        RepairOrder o = orderMapper.selectById(id);
        if (o == null) throw BizException.notFound("报修单不存在");
        if (!"待派单".equals(o.getStatus())) throw BizException.of("该报修单当前状态不可自动派单");
        if (!autoDispatch(o, u, "人工触发自动派单")) {
            throw BizException.of("暂无符合条件（在岗且未超持单上限）的师傅，请手动派单");
        }
    }

    @Transactional
    public void reassign(Long id, Map<String, Object> req) {
        LoginUser u = AuthContext.require();
        Perm.require("repair:reassign");
        RepairOrder o = orderMapper.selectById(id);
        if (o == null) throw BizException.notFound("报修单不存在");
        if (!List.of("已派单", "已接单").contains(o.getStatus())) {
            throw BizException.of("该报修单当前状态为「" + o.getStatus() + "」，不能改派");
        }
        String reason = str(req.get("reason"));
        if (reason == null || reason.isBlank()) throw BizException.of("请填写改派原因");
        Long newWorkerId = longVal(req.get("newWorkerId"));
        if (newWorkerId == null) throw BizException.of("请选择新的维修师傅");
        if (newWorkerId.equals(o.getWorkerId())) throw BizException.of("新师傅不能与原师傅相同");
        SysUser nw = userMapper.selectById(newWorkerId);
        if (nw == null) throw BizException.of("维修师傅不存在");
        if (!"在岗".equals(nw.getWorkStatus())) throw BizException.of("该师傅当前不在岗，请另选");
        int max = paramService.getInt("business.repair.maxOpenOrders", 8);
        if (orderMapper.countOpenByWorker(newWorkerId) >= max) throw BizException.of("该师傅当前未完工单已达上限，请另选");
        Long oldWorker = o.getWorkerId();
        String from = o.getStatus();
        o.setWorkerId(newWorkerId);
        o.setWorkerName(nw.getRealName());
        o.setReassignReason(reason);
        o.setStatus("已派单");
        o.setDispatchTime(LocalDateTime.now());
        o.setAcceptTime(null);
        o.setUpdatedAt(LocalDateTime.now());
        orderMapper.updateById(o);
        addLog(o.getId(), "改派", from, "已派单", u, "改派原因：" + reason + "，新师傅：" + nw.getRealName(), null);
        notificationService.notify("repair-reassigned", "报修改派", List.of(newWorkerId), Map.of("单号", o.getOrderNo()), o.getOrderNo() + "N");
        if (oldWorker != null) {
            notificationService.notify("repair-reassigned-old", "报修单已改派", List.of(oldWorker), Map.of("单号", o.getOrderNo()), o.getOrderNo() + "O");
        }
    }

    private RepairOrder workerOrder(Long id, String... allowed) {
        LoginUser u = AuthContext.require();
        RepairOrder o = orderMapper.selectById(id);
        if (o == null) throw BizException.notFound("报修单不存在");
        if (!Objects.equals(o.getWorkerId(), u.getUserId())) throw BizException.forbidden("仅本单指派的维修师傅可以操作");
        if (allowed.length > 0 && !Arrays.asList(allowed).contains(o.getStatus())) {
            throw BizException.of("该报修单当前状态为「" + o.getStatus() + "」，不能执行该操作");
        }
        return o;
    }

    @Transactional
    public void accept(Long id) {
        LoginUser u = AuthContext.require();
        RepairOrder o = workerOrder(id, "已派单");
        o.setStatus("已接单");
        o.setAcceptTime(LocalDateTime.now());
        o.setUpdatedAt(LocalDateTime.now());
        orderMapper.updateById(o);
        addLog(o.getId(), "接单", "已派单", "已接单", u, "维修师傅已接单", null);
        notificationService.notify("repair-accepted", "师傅已接单", List.of(o.getReporterId()), Map.of("单号", o.getOrderNo(), "师傅", o.getWorkerName()), o.getOrderNo());
    }

    @Transactional
    public void arrive(Long id, Map<String, Object> req) {
        LoginUser u = AuthContext.require();
        RepairOrder o = workerOrder(id, "已接单");
        o.setStatus("维修中");
        o.setArriveTime(LocalDateTime.now());
        o.setArrivePhotos(photosJson(req == null ? null : req.get("photos")));
        o.setUpdatedAt(LocalDateTime.now());
        orderMapper.updateById(o);
        addLog(o.getId(), "到场", "已接单", "维修中", u, "师傅已到场开始维修", o.getArrivePhotos());
        notificationService.notify("repair-arrived", "师傅已到场", List.of(o.getReporterId()), Map.of("单号", o.getOrderNo()), o.getOrderNo());
    }

    @Transactional
    public void waitMaterial(Long id, Map<String, Object> req) {
        LoginUser u = AuthContext.require();
        RepairOrder o = workerOrder(id, "维修中");
        String name = str(req.get("name"));
        if (name == null || name.isBlank()) throw BizException.of("请填写缺件名称");
        LocalDateTime eta = dateTime(req.get("eta"));
        if (eta == null) throw BizException.of("请填写预计到货时间");
        o.setStatus("待料");
        o.setWaitMaterialName(name);
        o.setWaitMaterialEta(eta);
        o.setWaitMaterialPhotos(photosJson(req.get("photos")));
        o.setUpdatedAt(LocalDateTime.now());
        orderMapper.updateById(o);
        addLog(o.getId(), "申请待料", "维修中", "待料", u, "等待材料：" + name + "，预计到货：" + eta, null);
        notifyAdmins("repair-wait-material", "报修等待材料", o, "报修单 " + o.getOrderNo() + " 等待材料：" + name);
    }

    @Transactional
    public void materialArrive(Long id, Map<String, Object> req) {
        LoginUser u = AuthContext.require();
        RepairOrder o = workerOrder(id, "待料");
        String photos = photosJson(req == null ? null : req.get("photos"));
        boolean required = paramService.getBool("business.repair.materialPhotoRequired", false);
        if (required && (photos == null || "[]".equals(photos))) throw BizException.of("请上传材料到货照片");
        o.setStatus("维修中");
        o.setWaitMaterialPhotos(photos == null ? o.getWaitMaterialPhotos() : photos);
        o.setUpdatedAt(LocalDateTime.now());
        orderMapper.updateById(o);
        addLog(o.getId(), "材料到货", "待料", "维修中", u, "材料已到货，恢复维修", photos);
        notificationService.notify("repair-material-arrived", "材料已到货", List.of(o.getReporterId()), Map.of("单号", o.getOrderNo()), o.getOrderNo());
    }

    @Transactional
    public void finish(Long id, Map<String, Object> req) {
        LoginUser u = AuthContext.require();
        RepairOrder o = workerOrder(id, "维修中");
        String finishPhotos = photosJson(req.get("finishPhotos") != null ? req.get("finishPhotos") : req.get("photos"));
        if (finishPhotos == null || "[]".equals(finishPhotos)) throw BizException.of("请至少上传 1 张完工照片");
        Object hoursObj = req.get("workHours");
        if (hoursObj == null || String.valueOf(hoursObj).isBlank()) throw BizException.of("请填写维修工时");
        BigDecimal hours;
        try {
            hours = new BigDecimal(String.valueOf(hoursObj));
        } catch (Exception e) {
            throw BizException.of("工时格式不正确");
        }
        if (hours.compareTo(BigDecimal.ZERO) < 0 || hours.compareTo(BigDecimal.valueOf(1000)) > 0) throw BizException.of("工时需在 0 到 1000 之间");
        Object materials = req.get("materials");
        if (materials == null && req.get("materialsJson") == null) throw BizException.of("请填写材料清单（无材料请填“无”）");
        String materialsJson = materials == null ? str(req.get("materialsJson")) : toJson(materials);
        BigDecimal fee = BigDecimal.ZERO;
        if (req.get("materialFee") != null && !String.valueOf(req.get("materialFee")).isBlank()) {
            try {
                fee = new BigDecimal(String.valueOf(req.get("materialFee")));
            } catch (Exception e) {
                throw BizException.of("材料费格式不正确");
            }
            if (fee.compareTo(BigDecimal.ZERO) < 0) throw BizException.of("材料费不能小于 0");
        }
        o.setStatus("待验收");
        o.setFinishTime(LocalDateTime.now());
        o.setFinishPhotos(finishPhotos);
        o.setWorkHours(hours);
        o.setMaterialsJson(materialsJson);
        o.setMaterialFee(fee);
        o.setUpdatedAt(LocalDateTime.now());
        orderMapper.updateById(o);
        addLog(o.getId(), "提交完工", "维修中", "待验收", u, "维修完工，工时 " + hours + " 小时，材料费 " + fee + " 元", finishPhotos);
        notificationService.notify("repair-finish", "报修待验收", List.of(o.getReporterId()),
                Map.of("单号", o.getOrderNo(), "材料费", fee.toPlainString()), o.getOrderNo());
        if (fee.compareTo(BigDecimal.ZERO) > 0) {
            Long exists = paymentMapper.selectCount(new LambdaQueryWrapper<PaymentOrder>()
                    .eq(PaymentOrder::getBizType, "报修").eq(PaymentOrder::getBizId, o.getId()).eq(PaymentOrder::getFeeType, "材料费"));
            if (exists == null || exists == 0) {
                PaymentOrder p = new PaymentOrder();
                p.setTenantId(TenantContext.get());
                p.setPaymentNo(BizNo.gen("PAY"));
                p.setBizType("报修");
                p.setBizId(o.getId());
                p.setBizNo(o.getOrderNo());
                p.setFeeType("材料费");
                p.setUserId(o.getReporterId());
                p.setUserName(o.getReporterName());
                p.setAmount(fee);
                p.setPaidAmount(BigDecimal.ZERO);
                p.setRefundAmount(BigDecimal.ZERO);
                p.setStatus("待支付");
                p.setExpireAt(LocalDateTime.now().plusHours(paramService.getInt("business.payment.timeoutHours", 24)));
                p.setCreatedAt(LocalDateTime.now());
                p.setUpdatedAt(LocalDateTime.now());
                p.setDeleted(0);
                paymentMapper.insert(p);
            }
        }
    }

    @Transactional
    public void acceptOrder(Long id, Map<String, Object> req) {
        LoginUser u = AuthContext.require();
        RepairOrder o = orderMapper.selectById(id);
        if (o == null) throw BizException.notFound("报修单不存在");
        if (!isAdmin(u) && !Objects.equals(o.getReporterId(), u.getUserId())) {
            throw BizException.forbidden("仅报修人或后勤管理员可以验收");
        }
        if (!"待验收".equals(o.getStatus())) throw BizException.of("该报修单当前状态为「" + o.getStatus() + "」，不能验收");
        o.setStatus("已完成");
        o.setAcceptConclusion(strOr(req == null ? null : req.get("conclusion"), "验收通过"));
        o.setCompletedAt(LocalDateTime.now());
        o.setUpdatedAt(LocalDateTime.now());
        orderMapper.updateById(o);
        addLog(o.getId(), "验收通过", "待验收", "已完成", u, "验收通过，报修完成", null);
        if (o.getWorkerId() != null) {
            notificationService.notify("repair-accepted-done", "报修已验收", List.of(o.getWorkerId()), Map.of("单号", o.getOrderNo()), o.getOrderNo());
        }
    }

    @Transactional
    public void returnOrder(Long id, Map<String, Object> req) {
        LoginUser u = AuthContext.require();
        RepairOrder o = orderMapper.selectById(id);
        if (o == null) throw BizException.notFound("报修单不存在");
        if (!isAdmin(u) && !Objects.equals(o.getReporterId(), u.getUserId())) {
            throw BizException.forbidden("仅报修人或后勤管理员可以退回返工");
        }
        if (!"待验收".equals(o.getStatus())) throw BizException.of("该报修单当前状态为「" + o.getStatus() + "」，不能退回返工");
        String reason = str(req.get("reason"));
        String photos = photosJson(req.get("photos"));
        if (reason == null || reason.isBlank()) throw BizException.of("请填写退回原因");
        if (photos == null || "[]".equals(photos)) throw BizException.of("请上传退回现场照片");
        int count = (o.getReturnCount() == null ? 0 : o.getReturnCount()) + 1;
        o.setReturnCount(count);
        o.setReturnReason(reason);
        o.setReturnPhotos(photos);
        if (count >= 2) o.setEscalated(1);
        o.setUpdatedAt(LocalDateTime.now());
        orderMapper.updateById(o);
        addLog(o.getId(), "退回返工", "待验收", "待验收", u, "第 " + count + " 次退回返工：" + reason + (count >= 2 ? "（已升级）" : ""), photos);
        if (o.getWorkerId() != null) {
            notificationService.notify("repair-returned", "报修退回返工", List.of(o.getWorkerId()),
                    Map.of("单号", o.getOrderNo(), "原因", reason), o.getOrderNo() + "R" + count);
        }
        if (count >= 2) notifyAdmins("repair-escalated", "报修返工升级", o, "报修单 " + o.getOrderNo() + " 已退回返工 " + count + " 次，请关注");
    }

    @Transactional
    public void cancel(Long id, Map<String, Object> req, String reasonInput) {
        LoginUser u = AuthContext.require();
        RepairOrder o = orderMapper.selectById(id);
        if (o == null) throw BizException.notFound("报修单不存在");
        boolean admin = isAdmin(u);
        boolean reporter = Objects.equals(o.getReporterId(), u.getUserId());
        if (!admin && !reporter) throw BizException.forbidden("无权取消该报修单");
        String reason = reasonInput != null ? reasonInput : str(req == null ? null : req.get("reason"));
        if (!admin && !List.of("待派单", "已派单").contains(o.getStatus())) {
            throw BizException.of("报修单已接单，不能自行取消，请联系后勤管理员");
        }
        if (!List.of("待派单", "已派单", "已接单").contains(o.getStatus())) {
            throw BizException.of("该报修单当前状态为「" + o.getStatus() + "」，不能取消");
        }
        if ("已接单".equals(o.getStatus()) && (reason == null || reason.isBlank())) {
            throw BizException.of("已接单的报修单取消必须填写原因");
        }
        String from = o.getStatus();
        o.setStatus("已取消");
        o.setCancelReason(reason);
        o.setCancelledBy(u.getUserId());
        o.setUpdatedAt(LocalDateTime.now());
        orderMapper.updateById(o);
        addLog(o.getId(), "取消报修", from, "已取消", u, "取消原因：" + (reason == null ? "未填写" : reason), null);
        if (o.getWorkerId() != null) {
            notificationService.notify("repair-cancelled", "报修已取消", List.of(o.getWorkerId()), Map.of("单号", o.getOrderNo()), o.getOrderNo() + "C");
        }
        if (!Objects.equals(o.getReporterId(), u.getUserId())) {
            notificationService.notify("repair-cancelled", "报修已取消", List.of(o.getReporterId()), Map.of("单号", o.getOrderNo()), o.getOrderNo() + "C");
        }
    }

    private void notifyAdmins(String node, String title, RepairOrder o, String content) {
        List<SysUser> admins = userMapper.selectList(new LambdaQueryWrapper<SysUser>().in(SysUser::getUserType, List.of("学校管理员", "平台运营")).eq(SysUser::getStatus, 1));
        List<Long> ids = admins.stream().map(SysUser::getId).toList();
        notificationService.notify(node, title, ids, Map.of("单号", o.getOrderNo(), "位置", o.getBuilding() + o.getRoom()), o.getOrderNo());
    }

    private void addLog(Long orderId, String action, String from, String to, LoginUser u, String remark, String photos) {
        RepairLog l = new RepairLog();
        l.setTenantId(TenantContext.get());
        l.setOrderId(orderId);
        l.setAction(action);
        l.setFromStatus(from);
        l.setToStatus(to);
        l.setOperatorId(u == null ? 0L : u.getUserId());
        l.setOperatorName(u == null ? "系统" : u.getUsername());
        l.setRemark(remark);
        l.setPhotos(photos);
        l.setCreatedAt(LocalDateTime.now());
        logMapper.insert(l);
    }

    public PageResult<Map<String, Object>> list(String keyword, String faultType, String status, String building,
                                                Integer overdue, String startDate, String endDate, int page, int size) {
        LoginUser u = AuthContext.require();
        LambdaQueryWrapper<RepairOrder> w = new LambdaQueryWrapper<>();
        if (!isAdmin(u) && !"学校领导".equals(u.getUserType())) {
            if (isWorker(u)) {
                w.eq(RepairOrder::getWorkerId, u.getUserId());
            } else {
                w.eq(RepairOrder::getReporterId, u.getUserId());
            }
        }
        w.and(keyword != null && !keyword.isBlank(), q -> q.like(RepairOrder::getOrderNo, keyword).or().like(RepairOrder::getRoom, keyword).or().like(RepairOrder::getReporterName, keyword))
                .eq(faultType != null && !faultType.isBlank(), RepairOrder::getFaultType, faultType)
                .eq(status != null && !status.isBlank(), RepairOrder::getStatus, status)
                .like(building != null && !building.isBlank(), RepairOrder::getBuilding, building)
                .eq(overdue != null && overdue == 1, RepairOrder::getTimeoutFlag, 1)
                .ge(startDate != null && !startDate.isBlank(), RepairOrder::getCreatedAt, startDate == null ? null : startDate + " 00:00:00")
                .le(endDate != null && !endDate.isBlank(), RepairOrder::getCreatedAt, endDate == null ? null : endDate + " 23:59:59")
                .orderByDesc(RepairOrder::getId);
        Page<RepairOrder> p = orderMapper.selectPage(new Page<>(Math.max(page, 1), Math.min(Math.max(size, 1), 100)), w);
        List<Map<String, Object>> rows = new ArrayList<>();
        for (RepairOrder o : p.getRecords()) {
            rows.add(toRow(o, false));
        }
        return PageResult.of(rows, p.getTotal(), p.getCurrent(), p.getSize());
    }

    public Map<String, Object> detail(Long id) {
        RepairOrder o = require(id);
        Map<String, Object> m = toRow(o, true);
        List<RepairLog> logs = logMapper.selectList(new LambdaQueryWrapper<RepairLog>().eq(RepairLog::getOrderId, id).orderByAsc(RepairLog::getId));
        m.put("logs", logs);
        boolean admin = isAdmin(AuthContext.require());
        m.put("canAccept", !admin ? Objects.equals(o.getReporterId(), AuthContext.require().getUserId()) : false);
        return m;
    }

    private Map<String, Object> toRow(RepairOrder o, boolean detail) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", o.getId());
        m.put("orderNo", o.getOrderNo());
        m.put("reporterId", o.getReporterId());
        m.put("reporterName", MaskUtils.maskName(o.getReporterName()));
        m.put("reporterPhone", MaskUtils.maskPhone(o.getReporterPhone()));
        m.put("campusId", o.getCampusId());
        m.put("campusName", o.getCampusName());
        m.put("building", o.getBuilding());
        m.put("room", o.getRoom());
        m.put("faultType", o.getFaultType());
        m.put("description", o.getDescription());
        m.put("photos", o.getPhotos());
        m.put("expectTime", o.getExpectTime());
        m.put("status", o.getStatus());
        m.put("workerId", o.getWorkerId());
        m.put("workerName", o.getWorkerName());
        m.put("dispatchRemark", o.getDispatchRemark());
        m.put("reassignReason", o.getReassignReason());
        m.put("dispatchTime", o.getDispatchTime());
        m.put("acceptTime", o.getAcceptTime());
        m.put("arriveTime", o.getArriveTime());
        m.put("arrivePhotos", o.getArrivePhotos());
        m.put("waitMaterialName", o.getWaitMaterialName());
        m.put("waitMaterialEta", o.getWaitMaterialEta());
        m.put("finishTime", o.getFinishTime());
        m.put("finishPhotos", o.getFinishPhotos());
        m.put("workHours", o.getWorkHours());
        m.put("materialsJson", o.getMaterialsJson());
        m.put("materialFee", o.getMaterialFee());
        m.put("acceptConclusion", o.getAcceptConclusion());
        m.put("returnCount", o.getReturnCount());
        m.put("returnReason", o.getReturnReason());
        m.put("returnPhotos", o.getReturnPhotos());
        m.put("autoAccepted", o.getAutoAccepted());
        m.put("cancelReason", o.getCancelReason());
        m.put("responseDeadline", o.getResponseDeadline());
        m.put("timeoutFlag", o.getTimeoutFlag());
        m.put("escalated", o.getEscalated());
        m.put("completedAt", o.getCompletedAt());
        m.put("createdAt", o.getCreatedAt());
        m.put("updatedAt", o.getUpdatedAt());
        return m;
    }

    public List<RepairOrder> exportList(String status, String startDate, String endDate) {
        LoginUser u = AuthContext.require();
        Perm.require("repair:export");
        return orderMapper.selectList(new LambdaQueryWrapper<RepairOrder>()
                .eq(status != null && !status.isBlank(), RepairOrder::getStatus, status)
                .ge(startDate != null && !startDate.isBlank(), RepairOrder::getCreatedAt, startDate == null ? null : startDate + " 00:00:00")
                .le(endDate != null && !endDate.isBlank(), RepairOrder::getCreatedAt, endDate == null ? null : endDate + " 23:59:59")
                .orderByDesc(RepairOrder::getId).last("LIMIT 5001"));
    }

    /** 定时任务：超时标记、派单未接自动改派、待验收超时自动验收。按租户分片调用。 */
    @Transactional
    public Map<String, Integer> processTimeouts() {
        int timeout = 0, autoAccepted = 0, reassign = 0;
        LocalDateTime now = LocalDateTime.now();
        List<RepairOrder> open = orderMapper.selectList(new LambdaQueryWrapper<RepairOrder>()
                .in(RepairOrder::getStatus, List.of("待派单", "已派单", "已接单", "维修中", "待料")));
        for (RepairOrder o : open) {
            boolean flag = false;
            if ("待派单".equals(o.getStatus()) && o.getResponseDeadline() != null && o.getResponseDeadline().isBefore(now)) flag = true;
            int acceptMinutes = paramService.getInt("business.repair.acceptMinutes", 30);
            if ("已派单".equals(o.getStatus()) && o.getDispatchTime() != null && o.getDispatchTime().plusMinutes(acceptMinutes).isBefore(now)) {
                flag = true;
                // 派单未接自动改派：找其他在岗师傅
                if (autoReassign(o)) reassign++;
            }
            int arriveHours = paramService.getInt("business.repair.arriveHours", 4);
            if ("已接单".equals(o.getStatus()) && o.getAcceptTime() != null && o.getAcceptTime().plusHours(arriveHours).isBefore(now)) flag = true;
            int finishHours = paramService.getInt("business.repair.finishHours", 8);
            if ("维修中".equals(o.getStatus()) && o.getArriveTime() != null && o.getArriveTime().plusHours(finishHours).isBefore(now)) flag = true;
            if (flag && (o.getTimeoutFlag() == null || o.getTimeoutFlag() == 0)) {
                o.setTimeoutFlag(1);
                o.setUpdatedAt(now);
                orderMapper.updateById(o);
                timeout++;
            }
            int autoDays = paramService.getInt("business.repair.autoAcceptDays", 3);
            if ("待验收".equals(o.getStatus()) && o.getFinishTime() != null && o.getFinishTime().plusDays(autoDays).isBefore(now)) {
                o.setStatus("已完成");
                o.setAcceptConclusion("超时未验收自动通过");
                o.setAutoAccepted(1);
                o.setCompletedAt(now);
                o.setUpdatedAt(now);
                orderMapper.updateById(o);
                LoginUser system = new LoginUser();
                system.setUserId(0L);
                system.setUsername("系统");
                addLog(o.getId(), "自动验收", "待验收", "已完成", system, "超过 " + autoDays + " 天未验收，系统自动通过并标注", null);
                autoAccepted++;
            }
        }
        return Map.of("timeout", timeout, "autoAccepted", autoAccepted, "reassigned", reassign);
    }

    private boolean autoReassign(RepairOrder o) {
        List<SysUser> workers = userMapper.selectList(new LambdaQueryWrapper<SysUser>().eq(SysUser::getWorkStatus, "在岗").eq(SysUser::getStatus, 1));
        for (SysUser w : workers) {
            if (Objects.equals(w.getId(), o.getWorkerId())) continue;
            if (!"维修师傅".equals(w.getUserType()) && (w.getSkills() == null || w.getSkills().isBlank())) continue;
            if (workerEligible(w.getId(), o.getId())) {
                Long old = o.getWorkerId();
                o.setWorkerId(w.getId());
                o.setWorkerName(w.getRealName());
                o.setStatus("已派单");
                o.setDispatchTime(LocalDateTime.now());
                o.setAcceptTime(null);
                o.setReassignReason("派单超时未接，系统自动改派");
                o.setUpdatedAt(LocalDateTime.now());
                orderMapper.updateById(o);
                LoginUser system = new LoginUser();
                system.setUserId(0L);
                system.setUsername("系统");
                addLog(o.getId(), "自动改派", "已派单", "已派单", system, "原师傅超时未接单，自动改派给 " + w.getRealName(), null);
                notificationService.notify("repair-reassigned", "报修自动改派", List.of(w.getId()), Map.of("单号", o.getOrderNo()), o.getOrderNo() + "A" + System.currentTimeMillis());
                if (old != null) notificationService.notify("repair-reassigned-old", "报修单已改派", List.of(old), Map.of("单号", o.getOrderNo()), o.getOrderNo() + "AO" + System.currentTimeMillis());
                return true;
            }
        }
        return false;
    }

    public Map<String, Object> workers() {
        List<SysUser> workers = userMapper.selectList(new LambdaQueryWrapper<SysUser>()
                .and(w -> w.eq(SysUser::getUserType, "维修师傅").or().eq(SysUser::getUserType, "教职工"))
                .eq(SysUser::getStatus, 1).orderByAsc(SysUser::getId));
        List<Map<String, Object>> out = new ArrayList<>();
        for (SysUser w : workers) {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("id", w.getId());
            m.put("realName", w.getRealName());
            m.put("workStatus", w.getWorkStatus());
            m.put("openOrders", orderMapper.countOpenByWorker(w.getId()));
            m.put("skills", w.getSkills());
            out.add(m);
        }
        return Map.of("list", out);
    }

    private String photosJson(Object o) {
        if (o == null) return null;
        if (o instanceof String s) return s.isBlank() ? null : s;
        return toJson(o);
    }

    private String toJson(Object o) {
        try {
            return new com.fasterxml.jackson.databind.ObjectMapper().writeValueAsString(o);
        } catch (Exception e) {
            return String.valueOf(o);
        }
    }

    private LocalDateTime dateTime(Object o) {
        if (o == null) return null;
        try {
            String s = String.valueOf(o).trim().replace('T', ' ');
            if (s.length() == 16) s = s + ":00";
            return LocalDateTime.parse(s, java.time.format.DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss"));
        } catch (Exception e) {
            return null;
        }
    }

    private String str(Object o) {
        return o == null ? null : String.valueOf(o).trim();
    }

    private String strOr(Object o, String def) {
        String s = str(o);
        return s == null || s.isBlank() ? def : s;
    }

    private Long longVal(Object o) {
        if (o == null || String.valueOf(o).isBlank()) return null;
        try {
            return Long.parseLong(String.valueOf(o).trim());
        } catch (Exception e) {
            return null;
        }
    }
}
