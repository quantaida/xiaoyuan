package com.quantaida.campus.module.system.controller;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.quantaida.campus.common.*;
import com.quantaida.campus.module.system.entity.SysDictItem;
import com.quantaida.campus.module.system.entity.SysMessage;
import com.quantaida.campus.module.system.entity.SysNotice;
import com.quantaida.campus.module.system.entity.SysOrgUnit;
import com.quantaida.campus.module.system.mapper.SysMessageMapper;
import com.quantaida.campus.module.system.mapper.SysNoticeMapper;
import com.quantaida.campus.module.system.mapper.SysOrgUnitMapper;
import com.quantaida.campus.module.system.service.DictService;
import com.quantaida.campus.module.system.service.NotificationService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

/** 登录用户通用接口：字典下拉、消息中心、公告、组织单元。 */
@RestController
@RequestMapping("/api/tenant")
@RequiredArgsConstructor
public class CommonController {
    private final DictService dictService;
    private final NotificationService notificationService;
    private final SysMessageMapper messageMapper;
    private final SysNoticeMapper noticeMapper;
    private final SysOrgUnitMapper orgMapper;

    @GetMapping("/dicts/{code}")
    public R<List<SysDictItem>> dict(@PathVariable String code) {
        AuthContext.require();
        return R.ok(dictService.items(code));
    }

    @GetMapping("/messages/mine")
    public R<PageResult<SysMessage>> myMessages(@RequestParam(defaultValue = "1") int page,
                                                @RequestParam(defaultValue = "20") int size,
                                                @RequestParam(required = false) Integer readFlag) {
        LoginUser lu = AuthContext.require();
        Page<SysMessage> p = messageMapper.selectPage(new Page<>(Math.max(page, 1), Math.min(Math.max(size, 1), 100)),
                new LambdaQueryWrapper<SysMessage>().eq(SysMessage::getReceiverId, lu.getUserId())
                        .eq(readFlag != null, SysMessage::getReadFlag, readFlag)
                        .orderByDesc(SysMessage::getId));
        return R.ok(PageResult.of(p.getRecords(), p.getTotal(), p.getCurrent(), p.getSize()));
    }

    @GetMapping("/messages/unread-count")
    public R<Map<String, Object>> unreadCount() {
        LoginUser lu = AuthContext.require();
        Long count = messageMapper.selectCount(new LambdaQueryWrapper<SysMessage>()
                .eq(SysMessage::getReceiverId, lu.getUserId()).eq(SysMessage::getReadFlag, 0));
        return R.ok(Map.of("count", count == null ? 0 : count));
    }

    @PostMapping("/messages/{id}/read")
    public R<Void> read(@PathVariable Long id) {
        notificationService.markRead(id, AuthContext.require().getUserId());
        return R.ok();
    }

    @PostMapping("/messages/read-all")
    public R<Void> readAll() {
        LoginUser lu = AuthContext.require();
        messageMapper.update(null, new LambdaUpdateWrapper<SysMessage>()
                .eq(SysMessage::getReceiverId, lu.getUserId()).eq(SysMessage::getReadFlag, 0)
                .set(SysMessage::getReadFlag, 1).set(SysMessage::getUpdatedAt, LocalDateTime.now()));
        return R.ok();
    }

    @GetMapping("/notices/active")
    public R<List<SysNotice>> activeNotices() {
        AuthContext.require();
        return R.ok(noticeMapper.selectList(new LambdaQueryWrapper<SysNotice>()
                .eq(SysNotice::getStatus, "已发布")
                .orderByDesc(SysNotice::getPublishAt).last("LIMIT 20")));
    }

    @GetMapping("/orgs/tree")
    public R<List<SysOrgUnit>> orgs() {
        AuthContext.require();
        return R.ok(orgMapper.selectList(new LambdaQueryWrapper<SysOrgUnit>().orderByAsc(SysOrgUnit::getParentId).orderByAsc(SysOrgUnit::getSortNo)));
    }
}
