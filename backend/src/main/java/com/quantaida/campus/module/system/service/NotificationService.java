package com.quantaida.campus.module.system.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.quantaida.campus.common.BizException;
import com.quantaida.campus.common.PageResult;
import com.quantaida.campus.common.TenantContext;
import com.quantaida.campus.module.system.entity.SysMessage;
import com.quantaida.campus.module.system.entity.SysMessageChannel;
import com.quantaida.campus.module.system.entity.SysMessageTemplate;
import com.quantaida.campus.module.system.mapper.SysMessageChannelMapper;
import com.quantaida.campus.module.system.mapper.SysMessageMapper;
import com.quantaida.campus.module.system.mapper.SysMessageTemplateMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Map;

@Slf4j
@Service
@RequiredArgsConstructor
public class NotificationService {
    private final SysMessageMapper messageMapper;
    private final SysMessageTemplateMapper templateMapper;
    private final SysMessageChannelMapper channelMapper;
    private final StringRedisTemplate redis;

    /** 触发节点通知：站内信兜底 + 已启用模板通道（短信/小程序订阅消息）。同一事件同一收件人防重。 */
    public void notify(String nodeCode, String nodeName, Collection<Long> receiverIds, Map<String, String> params, String bizNo) {
        if (receiverIds == null || receiverIds.isEmpty()) {
            return;
        }
        List<SysMessageTemplate> templates = templateMapper.selectList(new LambdaQueryWrapper<SysMessageTemplate>()
                .eq(SysMessageTemplate::getNodeCode, nodeCode)
                .eq(SysMessageTemplate::getEnabled, 1));
        String title = nodeName;
        String content = nodeName + render(params);
        for (Long receiverId : receiverIds) {
            if (receiverId == null) {
                continue;
            }
            String dedupKey = "campus:" + TenantContext.get() + ":notify:" + bizNo + ":" + nodeCode + ":" + receiverId;
            Boolean first = redis.opsForValue().setIfAbsent(dedupKey, "1", Duration.ofHours(24));
            if (!Boolean.TRUE.equals(first)) {
                continue;
            }
            // 站内信必带，作为消息失败兜底
            saveMessage(receiverId, title, content, "站内信", nodeCode, bizNo, "已发送", null);
            for (SysMessageTemplate t : templates) {
                if ("站内信".equals(t.getChannel())) {
                    String c = t.getTemplateContent() == null ? content : render(t.getTemplateContent(), params);
                    saveMessage(receiverId, title, c, "站内信", nodeCode, bizNo, "已发送", null);
                } else if ("短信".equals(t.getChannel())) {
                    deliverSms(receiverId, title, t.getTemplateContent() == null ? content : render(t.getTemplateContent(), params), nodeCode, bizNo);
                } else {
                    String c = t.getTemplateContent() == null ? content : render(t.getTemplateContent(), params);
                    log.info("campus. 订阅消息发送 node={} receiver={} bizNo={} content={}", nodeCode, receiverId, bizNo, c);
                    saveMessage(receiverId, title, c, "小程序订阅消息", nodeCode, bizNo, "已发送", null);
                }
            }
        }
    }

    private void deliverSms(Long receiverId, String title, String content, String nodeCode, String bizNo) {
        SysMessageChannel channel = channelMapper.selectList(new LambdaQueryWrapper<SysMessageChannel>()
                        .eq(SysMessageChannel::getChannelType, "短信").eq(SysMessageChannel::getEnabled, 1))
                .stream().findFirst().orElse(null);
        if (channel == null || "LOCAL_LOG".equalsIgnoreCase(channel.getProvider())) {
            log.info("campus. 短信通道未启用，仅写日志 receiver={} content={}", receiverId, content);
            saveMessage(receiverId, title, content, "短信", nodeCode, bizNo, "仅记录", "未启用短信通道，已降级为站内信");
            return;
        }
        log.info("campus. 短信发送 provider={} receiver={} content={}", channel.getProvider(), receiverId, content);
        saveMessage(receiverId, title, content, "短信", nodeCode, bizNo, "已发送", null);
    }

    private void saveMessage(Long receiverId, String title, String content, String channel, String nodeCode, String bizNo,
                             String status, String failReason) {
        SysMessage m = new SysMessage();
        m.setTenantId(TenantContext.get());
        m.setReceiverId(receiverId);
        m.setTitle(title);
        m.setContent(content);
        m.setChannel(channel);
        m.setNodeCode(nodeCode);
        m.setBizNo(bizNo);
        m.setReadFlag(0);
        m.setRetryCount(0);
        m.setSendStatus(status);
        m.setFailReason(failReason);
        m.setCreatedAt(LocalDateTime.now());
        m.setUpdatedAt(LocalDateTime.now());
        messageMapper.insert(m);
    }

    private String render(Map<String, String> params) {
        if (params == null || params.isEmpty()) {
            return "";
        }
        StringBuilder sb = new StringBuilder("：");
        params.forEach((k, v) -> sb.append(k).append(" ").append(v).append(" "));
        return sb.toString().trim();
    }

    private String render(String template, Map<String, String> params) {
        String out = template;
        if (params != null) {
            for (Map.Entry<String, String> e : params.entrySet()) {
                out = out.replace("{" + e.getKey() + "}", e.getValue() == null ? "" : e.getValue());
            }
        }
        return out;
    }

    public PageResult<SysMessage> myMessages(Long userId, int page, int size) {
        Page<SysMessage> p = messageMapper.selectPage(new Page<>(Math.max(page, 1), Math.min(Math.max(size, 1), 100)),
                new LambdaQueryWrapper<SysMessage>().eq(SysMessage::getReceiverId, userId).orderByDesc(SysMessage::getId));
        return PageResult.of(p.getRecords(), p.getTotal(), p.getCurrent(), p.getSize());
    }

    public void markRead(Long id, Long userId) {
        SysMessage m = messageMapper.selectById(id);
        if (m == null || !m.getReceiverId().equals(userId)) {
            throw BizException.forbidden("无权操作该消息");
        }
        m.setReadFlag(1);
        messageMapper.updateById(m);
    }
}
