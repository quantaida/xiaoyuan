package com.quantaida.campus.module.errand.controller;

import com.quantaida.campus.common.*;
import com.quantaida.campus.framework.audit.Audit;
import com.quantaida.campus.module.errand.entity.ErrandAppeal;
import com.quantaida.campus.module.errand.entity.ErrandOrder;
import com.quantaida.campus.module.errand.entity.ErrandSettlement;
import com.quantaida.campus.module.errand.mapper.ErrandAppealMapper;
import com.quantaida.campus.module.errand.mapper.ErrandSettlementMapper;
import com.quantaida.campus.module.errand.service.ErrandService;
import com.quantaida.campus.module.system.service.ExportService;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/tenant/errand")
@RequiredArgsConstructor
public class ErrandController {
    private final ErrandService errandService;
    private final ErrandSettlementMapper settlementMapper;
    private final ExportService exportService;

    @GetMapping("/list")
    public R<PageResult<Map<String, Object>>> list(@RequestParam(required = false) String mode, @RequestParam(required = false) String keyword,
                                                   @RequestParam(required = false) String status, @RequestParam(required = false) Long courierId,
                                                   @RequestParam(defaultValue = "1") int page, @RequestParam(defaultValue = "20") int size) {
        return R.ok(errandService.list(mode, keyword, status, courierId, page, size));
    }

    @GetMapping("/hall")
    public R<PageResult<Map<String, Object>>> hall(@RequestParam(required = false) String keyword, @RequestParam(defaultValue = "1") int page,
                                                   @RequestParam(defaultValue = "20") int size) {
        return R.ok(errandService.list("hall", keyword, "待接单", null, page, size));
    }

    @GetMapping("/{id}")
    public R<Map<String, Object>> detail(@PathVariable Long id) {
        return R.ok(errandService.detail(id));
    }

    @PostMapping("/submit")
    @Idempotent("errand-submit")
    @Audit(module = "跑腿代办", action = "跑腿下单")
    public R<Map<String, Object>> submit(@RequestBody Map<String, Object> req) {
        return R.ok(errandService.submit(req));
    }

    @PostMapping("/{id}/grab")
    @Idempotent("errand-grab")
    @Audit(module = "跑腿代办", action = "跑腿接单")
    public R<Map<String, Object>> grab(@PathVariable Long id) {
        return R.ok(errandService.grab(id));
    }

    @PostMapping("/{id}/pickup")
    @Audit(module = "跑腿代办", action = "取件")
    public R<Void> pickup(@PathVariable Long id, @RequestBody Map<String, Object> req) {
        errandService.pickup(id, req);
        return R.ok();
    }

    @PostMapping("/{id}/deliver")
    @Audit(module = "跑腿代办", action = "送达")
    public R<Void> deliver(@PathVariable Long id, @RequestBody Map<String, Object> req) {
        errandService.deliver(id, req);
        return R.ok();
    }

    @PostMapping("/{id}/confirm")
    @Audit(module = "跑腿代办", action = "确认完成")
    public R<Void> confirm(@PathVariable Long id) {
        errandService.confirm(id);
        return R.ok();
    }

    @PostMapping("/{id}/cancel")
    @Audit(module = "跑腿代办", action = "取消订单")
    public R<Void> cancel(@PathVariable Long id, @RequestBody(required = false) Map<String, Object> req) {
        errandService.cancel(id, req);
        return R.ok();
    }

    @PostMapping("/{id}/appeal")
    @Audit(module = "跑腿代办", action = "订单申诉")
    public R<Map<String, Object>> appeal(@PathVariable Long id, @RequestBody Map<String, Object> req) {
        return R.ok(errandService.appeal(id, req));
    }

    @GetMapping("/appeals")
    public R<PageResult<Map<String, Object>>> appeals(@RequestParam(required = false) String status, @RequestParam(defaultValue = "1") int page,
                                                      @RequestParam(defaultValue = "20") int size) {
        return R.ok(errandService.appeals(status, page, size));
    }

    @PostMapping("/appeals/{id}/handle")
    @Audit(module = "跑腿代办", action = "处置申诉")
    public R<Void> handleAppeal(@PathVariable Long id, @RequestBody Map<String, Object> req) {
        errandService.handleAppeal(id, req);
        return R.ok();
    }

    @GetMapping("/settlements")
    public R<List<ErrandSettlement>> settlements(@RequestParam(required = false) Long courierId) {
        return R.ok(settlementMapper.selectList(new LambdaQueryWrapper<ErrandSettlement>().eq(courierId != null, ErrandSettlement::getCourierId, courierId).orderByDesc(ErrandSettlement::getId)));
    }

    @GetMapping("/export")
    @Audit(module = "跑腿代办", action = "导出流水")
    public Map<String, Object> export(@RequestParam(required = false) String status, @RequestParam(required = false) Long courierId,
                                      @RequestParam(required = false) String startDate, @RequestParam(required = false) String endDate,
                                      HttpServletResponse response) {
        List<ErrandOrder> list = errandService.exportList(status, courierId, startDate, endDate);
        List<List<Object>> rows = new ArrayList<>();
        for (ErrandOrder o : list) {
            BigDecimal commission = errandService.commissionOf(o);
            rows.add(List.of(o.getOrderNo(), MaskUtils.maskName(o.getUserName()), o.getCourierName() == null ? "" : MaskUtils.maskName(o.getCourierName()),
                    o.getStatus(), o.getErrandFee() == null ? "0" : o.getErrandFee().toString(), commission.toPlainString(),
                    o.getCreatedAt() == null ? "" : o.getCreatedAt().toString(), o.getConfirmTime() == null ? "" : o.getConfirmTime().toString()));
        }
        return exportService.export("跑腿流水", List.of("订单号", "下单人", "接单员", "状态", "跑腿费", "抽成金额", "下单时间", "完成时间"), rows, response);
    }
}
