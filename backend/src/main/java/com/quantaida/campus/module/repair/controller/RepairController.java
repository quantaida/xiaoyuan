package com.quantaida.campus.module.repair.controller;

import com.quantaida.campus.common.*;
import com.quantaida.campus.framework.audit.Audit;
import com.quantaida.campus.module.repair.entity.RepairOrder;
import com.quantaida.campus.module.repair.service.RepairService;
import com.quantaida.campus.module.system.service.AuditLogService;
import com.quantaida.campus.module.system.service.ExportService;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/tenant/repair")
@RequiredArgsConstructor
public class RepairController {
    private final RepairService repairService;
    private final ExportService exportService;
    private final AuditLogService auditLogService;

    @GetMapping("/list")
    public R<PageResult<Map<String, Object>>> list(@RequestParam(required = false) String keyword,
                                                   @RequestParam(required = false) String faultType,
                                                   @RequestParam(required = false) String status,
                                                   @RequestParam(required = false) String building,
                                                   @RequestParam(required = false) Integer overdue,
                                                   @RequestParam(required = false) String startDate,
                                                   @RequestParam(required = false) String endDate,
                                                   @RequestParam(defaultValue = "1") int page,
                                                   @RequestParam(defaultValue = "20") int size) {
        return R.ok(repairService.list(keyword, faultType, status, building, overdue, startDate, endDate, page, size));
    }

    @GetMapping("/{id}")
    public R<Map<String, Object>> detail(@PathVariable Long id) {
        return R.ok(repairService.detail(id));
    }

    @PostMapping("/submit")
    @Idempotent(value = "repair-submit", minutes = 5)
    @Audit(module = "报修服务", action = "报修提交")
    public R<Map<String, Object>> submit(@RequestBody Map<String, Object> req) {
        return R.ok(repairService.submit(req));
    }

    @PostMapping("/{id}/dispatch")
    @Audit(module = "报修服务", action = "派单")
    public R<Void> dispatch(@PathVariable Long id, @RequestBody Map<String, Object> req) {
        repairService.dispatch(id, req);
        return R.ok();
    }

    @PostMapping("/{id}/auto-dispatch")
    @Audit(module = "报修服务", action = "自动派单")
    public R<Void> autoDispatch(@PathVariable Long id) {
        repairService.autoDispatchById(id);
        return R.ok();
    }

    @PostMapping("/{id}/reassign")
    @Audit(module = "报修服务", action = "改派")
    public R<Void> reassign(@PathVariable Long id, @RequestBody Map<String, Object> req) {
        repairService.reassign(id, req);
        return R.ok();
    }

    @PostMapping("/{id}/accept")
    @Audit(module = "报修服务", action = "接单")
    public R<Void> accept(@PathVariable Long id) {
        repairService.accept(id);
        return R.ok();
    }

    @PostMapping("/{id}/arrive")
    @Audit(module = "报修服务", action = "到场")
    public R<Void> arrive(@PathVariable Long id, @RequestBody(required = false) Map<String, Object> req) {
        repairService.arrive(id, req);
        return R.ok();
    }

    @PostMapping("/{id}/wait-material")
    @Audit(module = "报修服务", action = "申请待料")
    public R<Void> waitMaterial(@PathVariable Long id, @RequestBody Map<String, Object> req) {
        repairService.waitMaterial(id, req);
        return R.ok();
    }

    @PostMapping("/{id}/material-arrive")
    @Audit(module = "报修服务", action = "材料到货")
    public R<Void> materialArrive(@PathVariable Long id, @RequestBody(required = false) Map<String, Object> req) {
        repairService.materialArrive(id, req);
        return R.ok();
    }

    @PostMapping("/{id}/finish")
    @Audit(module = "报修服务", action = "提交完工")
    public R<Void> finish(@PathVariable Long id, @RequestBody Map<String, Object> req) {
        repairService.finish(id, req);
        return R.ok();
    }

    @PostMapping("/{id}/accept-order")
    @Audit(module = "报修服务", action = "验收通过")
    public R<Void> acceptOrder(@PathVariable Long id, @RequestBody(required = false) Map<String, Object> req) {
        repairService.acceptOrder(id, req);
        return R.ok();
    }

    @PostMapping("/{id}/return")
    @Audit(module = "报修服务", action = "退回返工")
    public R<Void> returnOrder(@PathVariable Long id, @RequestBody Map<String, Object> req) {
        repairService.returnOrder(id, req);
        return R.ok();
    }

    @PostMapping("/{id}/cancel")
    @Audit(module = "报修服务", action = "取消报修")
    public R<Void> cancel(@PathVariable Long id, @RequestBody(required = false) Map<String, Object> req) {
        repairService.cancel(id, req, null);
        return R.ok();
    }

    @GetMapping("/workers")
    public R<Map<String, Object>> workers() {
        Perm.require("repair:dispatch");
        return R.ok(repairService.workers());
    }

    @GetMapping("/timeout-board")
    public R<PageResult<Map<String, Object>>> timeoutBoard(@RequestParam(defaultValue = "1") int page, @RequestParam(defaultValue = "20") int size) {
        return R.ok(repairService.list(null, null, null, null, 1, null, null, page, size));
    }

    @GetMapping("/export")
    @Audit(module = "报修服务", action = "导出报修台账")
    public Map<String, Object> export(@RequestParam(required = false) String status, @RequestParam(required = false) String startDate,
                                      @RequestParam(required = false) String endDate, HttpServletResponse response) {
        List<RepairOrder> list = repairService.exportList(status, startDate, endDate);
        List<List<Object>> rows = new ArrayList<>();
        for (RepairOrder o : list) {
            rows.add(List.of(o.getOrderNo(), MaskUtils.maskName(o.getReporterName()), o.getCampusName() + o.getBuilding() + o.getRoom(),
                    o.getFaultType(), o.getStatus(), o.getWorkerName() == null ? "" : o.getWorkerName(),
                    o.getCreatedAt() == null ? "" : o.getCreatedAt().toString(), o.getMaterialFee() == null ? "0" : o.getMaterialFee().toString()));
        }
        return exportService.export("报修台账", List.of("报修单号", "报修人", "位置", "故障类型", "状态", "维修师傅", "报修时间", "材料费"), rows, response);
    }

    @PostMapping("/{id}/print")
    @Audit(module = "报修服务", action = "打印报修单")
    public R<Map<String, Object>> print(@PathVariable Long id) {
        Map<String, Object> d = repairService.detail(id);
        d.put("printTime", LocalDateTime.now().toString());
        return R.ok(d);
    }
}
