package com.quantaida.campus.module.venue.controller;

import com.quantaida.campus.common.*;
import com.quantaida.campus.framework.audit.Audit;
import com.quantaida.campus.module.system.service.ExportService;
import com.quantaida.campus.module.venue.entity.Venue;
import com.quantaida.campus.module.venue.entity.VenueBooking;
import com.quantaida.campus.module.venue.service.VenueService;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/tenant/venue")
@RequiredArgsConstructor
public class VenueController {
    private final VenueService venueService;
    private final ExportService exportService;

    @GetMapping("/list")
    public R<List<Venue>> list(@RequestParam(required = false) String keyword, @RequestParam(required = false) String venueType,
                               @RequestParam(required = false) String status, @RequestParam(required = false) Boolean onlyOpen) {
        return R.ok(venueService.venues(keyword, venueType, status, Boolean.TRUE.equals(onlyOpen)));
    }

    @PostMapping("/save")
    @Audit(module = "场馆管理", action = "维护场馆")
    public R<Venue> save(@RequestBody Map<String, Object> req) {
        return R.ok(venueService.saveVenue(req));
    }

    @PostMapping("/{id}/status")
    @Audit(module = "场馆管理", action = "变更场馆状态")
    public R<Void> status(@PathVariable Long id, @RequestBody Map<String, Object> req) {
        venueService.changeVenueStatus(id, String.valueOf(req.get("status")));
        return R.ok();
    }

    @PostMapping("/{id}/generate-slots")
    @Audit(module = "场馆管理", action = "放号")
    public R<Map<String, Object>> generateSlots(@PathVariable Long id, @RequestBody Map<String, Object> req) {
        return R.ok(venueService.generateSlots(id, req));
    }

    @GetMapping("/{id}/grid")
    public R<Map<String, Object>> grid(@PathVariable Long id, @RequestParam(required = false) String startDate,
                                       @RequestParam(defaultValue = "7") int days) {
        return R.ok(venueService.grid(id, startDate == null || startDate.isBlank() ? null : java.time.LocalDate.parse(startDate), days));
    }

    @PostMapping("/{id}/closures")
    @Audit(module = "场馆管理", action = "临时闭馆")
    public R<Map<String, Object>> closure(@PathVariable Long id, @RequestBody Map<String, Object> req) {
        return R.ok(venueService.closeVenue(id, req));
    }

    @GetMapping("/bookings")
    public R<PageResult<Map<String, Object>>> bookings(@RequestParam(required = false) String keyword,
                                                       @RequestParam(required = false) Long venueId,
                                                       @RequestParam(required = false) String status,
                                                       @RequestParam(required = false) String userType,
                                                       @RequestParam(required = false) String date,
                                                       @RequestParam(required = false) Boolean mine,
                                                       @RequestParam(defaultValue = "1") int page,
                                                       @RequestParam(defaultValue = "20") int size) {
        return R.ok(venueService.bookings(keyword, venueId, status, userType, date, mine, page, size));
    }

    @GetMapping("/bookings/{id}")
    public R<Map<String, Object>> bookingDetail(@PathVariable Long id) {
        return R.ok(venueService.detail(id));
    }

    @PostMapping("/bookings")
    @Idempotent("venue-submit")
    @Audit(module = "场馆管理", action = "提交预约")
    public R<Map<String, Object>> submit(@RequestBody Map<String, Object> req) {
        return R.ok(venueService.submit(req));
    }

    @PostMapping("/bookings/{id}/review")
    @Audit(module = "场馆管理", action = "审核预约")
    public R<Void> review(@PathVariable Long id, @RequestBody Map<String, Object> req) {
        venueService.review(id, req);
        return R.ok();
    }

    @PostMapping("/bookings/{id}/appeal")
    @Audit(module = "场馆管理", action = "预约申诉")
    public R<Void> appeal(@PathVariable Long id, @RequestBody Map<String, Object> req) {
        venueService.appeal(id, req);
        return R.ok();
    }

    @PostMapping("/bookings/{id}/checkin")
    @Idempotent("venue-checkin")
    @Audit(module = "场馆管理", action = "核销开场")
    public R<Void> checkin(@PathVariable Long id, @RequestBody(required = false) Map<String, Object> req) {
        venueService.checkin(id, req);
        return R.ok();
    }

    @PostMapping("/bookings/{id}/finish")
    @Audit(module = "场馆管理", action = "结束使用")
    public R<Void> finish(@PathVariable Long id, @RequestBody(required = false) Map<String, Object> req) {
        venueService.finish(id, req);
        return R.ok();
    }

    @PostMapping("/bookings/{id}/cancel")
    @Audit(module = "场馆管理", action = "取消预约")
    public R<Void> cancel(@PathVariable Long id, @RequestBody(required = false) Map<String, Object> req) {
        venueService.cancel(id, req);
        return R.ok();
    }

    @PostMapping("/bookings/{id}/no-show")
    @Audit(module = "场馆管理", action = "记爽约")
    public R<Void> noShow(@PathVariable Long id) {
        venueService.noShow(id);
        return R.ok();
    }

    @PostMapping("/bookings/{id}/print")
    @Audit(module = "场馆管理", action = "打印核销单")
    public R<Map<String, Object>> print(@PathVariable Long id) {
        return R.ok(venueService.detail(id));
    }

    @GetMapping("/bookings/export")
    @Audit(module = "场馆管理", action = "导出台账")
    public Map<String, Object> export(@RequestParam(required = false) String status, @RequestParam(required = false) String startDate,
                                      @RequestParam(required = false) String endDate, HttpServletResponse response) {
        List<VenueBooking> list = venueService.exportList(status, startDate, endDate);
        List<List<Object>> rows = new ArrayList<>();
        for (VenueBooking b : list) {
            rows.add(List.of(b.getBookingNo(), b.getVenueName(), b.getSlotDate().toString(), b.getStartTime() + "-" + b.getEndTime(),
                    MaskUtils.maskName(b.getUserName()), b.getUserType(), b.getPersons() == null ? 0 : b.getPersons(),
                    b.getFee() == null ? "0" : b.getFee().toString(), b.getDeposit() == null ? "0" : b.getDeposit().toString(), b.getStatus()));
        }
        return exportService.export("场馆使用台账", List.of("预约单号", "场馆", "日期", "时段", "使用人", "身份", "人数", "场地费", "押金", "状态"), rows, response);
    }
}
