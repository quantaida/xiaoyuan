package com.quantaida.campus.module.lost.controller;

import com.quantaida.campus.common.*;
import com.quantaida.campus.framework.audit.Audit;
import com.quantaida.campus.module.lost.entity.LostItem;
import com.quantaida.campus.module.lost.service.LostService;
import com.quantaida.campus.module.system.service.ExportService;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/tenant/lost")
@RequiredArgsConstructor
public class LostController {
    private final LostService lostService;
    private final ExportService exportService;

    @GetMapping("/list")
    public R<PageResult<Map<String, Object>>> list(@RequestParam(required = false) String keyword, @RequestParam(required = false) String itemType,
                                                   @RequestParam(required = false) String category, @RequestParam(required = false) String location,
                                                   @RequestParam(required = false) String status, @RequestParam(required = false) Boolean publicOnly,
                                                   @RequestParam(required = false) Boolean mine,
                                                   @RequestParam(defaultValue = "1") int page, @RequestParam(defaultValue = "20") int size) {
        return R.ok(lostService.list(keyword, itemType, category, location, status, publicOnly, mine, page, size));
    }

    @GetMapping("/{id}")
    public R<Map<String, Object>> detail(@PathVariable Long id) {
        return R.ok(lostService.detail(id));
    }

    @PostMapping("/publish")
    @Audit(module = "失物招领", action = "发布启事")
    public R<Map<String, Object>> publish(@RequestBody Map<String, Object> req) {
        return R.ok(lostService.publish(req));
    }

    @PutMapping("/{id}")
    @Audit(module = "失物招领", action = "修改启事")
    public R<Void> edit(@PathVariable Long id, @RequestBody Map<String, Object> req) {
        lostService.edit(id, req);
        return R.ok();
    }

    @PostMapping("/{id}/review")
    @Audit(module = "失物招领", action = "审核启事")
    public R<Void> review(@PathVariable Long id, @RequestBody Map<String, Object> req) {
        lostService.review(id, req);
        return R.ok();
    }

    @PostMapping("/{id}/claim")
    @Audit(module = "失物招领", action = "认领确认")
    public R<Void> claim(@PathVariable Long id, @RequestBody(required = false) Map<String, Object> req) {
        lostService.claim(id, req);
        return R.ok();
    }

    @PostMapping("/{id}/close")
    @Audit(module = "失物招领", action = "关闭启事")
    public R<Void> close(@PathVariable Long id, @RequestBody Map<String, Object> req) {
        lostService.close(id, req);
        return R.ok();
    }

    @GetMapping("/export")
    @Audit(module = "失物招领", action = "导出统计")
    public Map<String, Object> export(@RequestParam(required = false) String itemType, @RequestParam(required = false) String status,
                                      @RequestParam(required = false) String startDate, @RequestParam(required = false) String endDate,
                                      HttpServletResponse response) {
        List<LostItem> list = lostService.exportList(itemType, status, startDate, endDate);
        List<List<Object>> rows = new ArrayList<>();
        for (LostItem i : list) {
            rows.add(List.of(i.getItemType(), i.getItemName(), i.getCategory(), i.getLocation() == null ? "" : i.getLocation(),
                    i.getLostTime() == null ? "" : i.getLostTime(), MaskUtils.maskName(i.getPublisherName()), i.getStatus(),
                    i.getCreatedAt() == null ? "" : i.getCreatedAt().toString()));
        }
        return exportService.export("失物招领统计", List.of("类型", "物品名称", "分类", "地点", "时间", "发布人", "状态", "发布时间"), rows, response);
    }
}
