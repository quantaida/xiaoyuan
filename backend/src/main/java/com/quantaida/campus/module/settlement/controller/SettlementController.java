package com.quantaida.campus.module.settlement.controller;

import com.quantaida.campus.common.*;
import com.quantaida.campus.framework.audit.Audit;
import com.quantaida.campus.module.settlement.entity.PaymentOrder;
import com.quantaida.campus.module.settlement.entity.PaymentRefund;
import com.quantaida.campus.module.settlement.service.SettlementService;
import com.quantaida.campus.module.system.service.ExportService;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/tenant/settlement")
@RequiredArgsConstructor
public class SettlementController {
    private final SettlementService settlementService;
    private final ExportService exportService;

    @GetMapping("/payments")
    public R<PageResult<Map<String, Object>>> payments(@RequestParam(required = false) String keyword,
                                                       @RequestParam(required = false) String status,
                                                       @RequestParam(required = false) String feeType,
                                                       @RequestParam(required = false) String bizType,
                                                       @RequestParam(required = false) Boolean mine,
                                                       @RequestParam(defaultValue = "1") int page,
                                                       @RequestParam(defaultValue = "20") int size) {
        return R.ok(settlementService.listPayments(keyword, status, feeType, bizType, mine, page, size));
    }

    @GetMapping("/payments/{id}")
    public R<Map<String, Object>> paymentDetail(@PathVariable Long id) {
        return R.ok(settlementService.paymentDetail(id));
    }

    @PostMapping("/payments/{id}/pay")
    @Idempotent("payment-pay")
    @Audit(module = "缴费与退款", action = "确认支付")
    public R<Void> pay(@PathVariable Long id, @RequestBody(required = false) Map<String, Object> req) {
        settlementService.paySuccess(id, req == null ? null : (String) req.get("paymentMethod"), req == null ? null : (String) req.get("transactionNo"));
        return R.ok();
    }

    @PostMapping("/payments/{id}/close")
    @Audit(module = "缴费与退款", action = "关闭缴费单")
    public R<Void> close(@PathVariable Long id) {
        settlementService.close(id);
        return R.ok();
    }

    @PostMapping("/payments/{id}/refund")
    @Audit(module = "缴费与退款", action = "退款")
    public R<PaymentRefund> refund(@PathVariable Long id, @RequestBody Map<String, Object> req) {
        return R.ok(settlementService.refundById(id, req));
    }

    @GetMapping("/payments/export")
    @Audit(module = "缴费与退款", action = "导出对账单")
    public Map<String, Object> export(@RequestParam(required = false) String status, @RequestParam(required = false) String feeType, HttpServletResponse response) {
        List<PaymentOrder> list = settlementService.exportPayments(status, feeType);
        List<List<Object>> rows = new ArrayList<>();
        for (PaymentOrder o : list) {
            rows.add(List.of(o.getPaymentNo(), o.getBizType(), o.getBizNo() == null ? "" : o.getBizNo(), o.getFeeType(),
                    MaskUtils.maskName(o.getUserName()), o.getAmount() == null ? BigDecimal.ZERO : o.getAmount(),
                    o.getPaidAmount() == null ? BigDecimal.ZERO : o.getPaidAmount(), o.getStatus(),
                    o.getPaymentMethod() == null ? "" : o.getPaymentMethod(),
                    o.getPaidAt() == null ? "" : o.getPaidAt().toString()));
        }
        return exportService.export("缴费对账单", List.of("缴费单号", "业务类型", "关联单号", "费用类型", "缴费人", "应收金额", "已收金额", "状态", "支付方式", "支付时间"), rows, response);
    }

    @GetMapping("/evaluations")
    public R<PageResult<Map<String, Object>>> evaluations(@RequestParam(required = false) String bizType,
                                                          @RequestParam(required = false) String status,
                                                          @RequestParam(required = false) String keyword,
                                                          @RequestParam(defaultValue = "1") int page,
                                                          @RequestParam(defaultValue = "20") int size) {
        LoginUser u = AuthContext.require();
        if (!List.of("学校管理员", "平台运营", "学校领导", "平台财务").contains(u.getUserType())) throw BizException.forbidden("无权查看评价列表");
        return R.ok(settlementService.listEvaluations(bizType, status, keyword, page, size));
    }

    @PostMapping("/evaluations")
    @Audit(module = "评价管理", action = "提交评价")
    public R<Map<String, Object>> submitEvaluation(@RequestBody Map<String, Object> req) {
        return R.ok(settlementService.submitEvaluation(req));
    }

    @PostMapping("/evaluations/{id}/hide")
    @Audit(module = "评价管理", action = "隐藏评价")
    public R<Void> hideEvaluation(@PathVariable Long id, @RequestBody Map<String, Object> req) {
        settlementService.hideEvaluation(id, req);
        return R.ok();
    }

    @PostMapping("/payments/{id}/print")
    @Audit(module = "缴费与退款", action = "打印对账单")
    public R<Map<String, Object>> print(@PathVariable Long id) {
        return R.ok(settlementService.paymentDetail(id));
    }
}
