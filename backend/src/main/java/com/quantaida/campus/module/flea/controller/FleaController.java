package com.quantaida.campus.module.flea.controller;

import com.quantaida.campus.common.*;
import com.quantaida.campus.framework.audit.Audit;
import com.quantaida.campus.module.flea.entity.FleaItem;
import com.quantaida.campus.module.flea.service.FleaService;
import com.quantaida.campus.module.system.service.ExportService;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/tenant/flea")
@RequiredArgsConstructor
public class FleaController {
    private final FleaService fleaService;
    private final ExportService exportService;

    @GetMapping("/list")
    public R<PageResult<Map<String, Object>>> list(@RequestParam(required = false) String keyword, @RequestParam(required = false) String category,
                                                   @RequestParam(required = false) String conditionLevel, @RequestParam(required = false) BigDecimal minPrice,
                                                   @RequestParam(required = false) BigDecimal maxPrice, @RequestParam(required = false) String status,
                                                   @RequestParam(required = false) String campus, @RequestParam(required = false) Boolean publicOnly,
                                                   @RequestParam(required = false) Boolean mine,
                                                   @RequestParam(defaultValue = "1") int page, @RequestParam(defaultValue = "20") int size) {
        return R.ok(fleaService.list(keyword, category, conditionLevel, minPrice, maxPrice, status, campus, publicOnly, mine, page, size));
    }

    @GetMapping("/{id}")
    public R<Map<String, Object>> detail(@PathVariable Long id) {
        return R.ok(fleaService.detail(id));
    }

    @PostMapping("/publish")
    @Audit(module = "校园闲置", action = "发布物品")
    public R<Map<String, Object>> publish(@RequestBody Map<String, Object> req) {
        return R.ok(fleaService.publish(req));
    }

    @PutMapping("/{id}")
    @Audit(module = "校园闲置", action = "编辑物品")
    public R<Void> edit(@PathVariable Long id, @RequestBody Map<String, Object> req) {
        fleaService.edit(id, req);
        return R.ok();
    }

    @PostMapping("/{id}/review")
    @Audit(module = "校园闲置", action = "审核物品")
    public R<Void> review(@PathVariable Long id, @RequestBody Map<String, Object> req) {
        fleaService.review(id, req);
        return R.ok();
    }

    @PostMapping("/{id}/sold")
    @Audit(module = "校园闲置", action = "标记售出")
    public R<Void> sold(@PathVariable Long id) {
        fleaService.markSold(id);
        return R.ok();
    }

    @PostMapping("/{id}/off-shelf")
    @Audit(module = "校园闲置", action = "下架物品")
    public R<Void> offShelf(@PathVariable Long id, @RequestBody(required = false) Map<String, Object> req) {
        fleaService.offShelf(id, req);
        return R.ok();
    }

    @PostMapping("/{id}/report")
    @Audit(module = "校园闲置", action = "举报物品")
    public R<Void> report(@PathVariable Long id, @RequestBody Map<String, Object> req) {
        fleaService.report(id, req);
        return R.ok();
    }

    @PostMapping("/{id}/messages")
    @Audit(module = "校园闲置", action = "提交留言")
    public R<Map<String, Object>> message(@PathVariable Long id, @RequestBody Map<String, Object> req) {
        return R.ok(fleaService.postMessage(id, req));
    }

    @GetMapping("/reports")
    public R<PageResult<Map<String, Object>>> reports(@RequestParam(required = false) String status, @RequestParam(defaultValue = "1") int page,
                                                      @RequestParam(defaultValue = "20") int size) {
        return R.ok(fleaService.reports(status, page, size));
    }

    @PostMapping("/reports/{id}/handle")
    @Audit(module = "校园闲置", action = "处置举报")
    public R<Void> handleReport(@PathVariable Long id, @RequestBody Map<String, Object> req) {
        fleaService.handleReport(id, req);
        return R.ok();
    }

    @PostMapping("/batch-off-shelf")
    @Audit(module = "校园闲置", action = "批量下架")
    public R<Map<String, Object>> batchOffShelf(@RequestBody Map<String, Object> req) {
        return R.ok(fleaService.batchOffShelf(req));
    }

    @GetMapping("/export")
    @Audit(module = "校园闲置", action = "导出清单")
    public Map<String, Object> export(@RequestParam(required = false) String category, @RequestParam(required = false) String status, HttpServletResponse response) {
        List<FleaItem> list = fleaService.exportList(category, status);
        List<List<Object>> rows = new ArrayList<>();
        for (FleaItem i : list) {
            rows.add(List.of(i.getTitle(), i.getCategory(), i.getConditionLevel(), i.getPrice() == null ? "0" : i.getPrice().toString(),
                    MaskUtils.maskName(i.getPublisherName()), i.getCampusName() == null ? "" : i.getCampusName(), i.getTradeLocation() == null ? "" : i.getTradeLocation(),
                    i.getStatus(), i.getViolationCount() == null ? 0 : i.getViolationCount(), i.getCreatedAt() == null ? "" : i.getCreatedAt().toString()));
        }
        return exportService.export("校园闲置清单", List.of("标题", "分类", "成色", "价格", "发布人", "校区", "交易地点", "状态", "违规次数", "发布时间"), rows, response);
    }
}
