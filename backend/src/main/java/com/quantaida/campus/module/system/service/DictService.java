package com.quantaida.campus.module.system.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.quantaida.campus.common.TermValidator;
import com.quantaida.campus.common.TenantContext;
import com.quantaida.campus.module.system.entity.SysDictItem;
import com.quantaida.campus.module.system.entity.SysDictType;
import com.quantaida.campus.module.system.mapper.SysDictItemMapper;
import com.quantaida.campus.module.system.mapper.SysDictTypeMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.util.List;

/** 字典与术语翻译层：对外只返回业务术语。 */
@Service
@RequiredArgsConstructor
public class DictService {
    private final SysDictItemMapper itemMapper;
    private final SysDictTypeMapper typeMapper;
    private final StringRedisTemplate redis;
    private final ObjectMapper objectMapper;

    private String cacheKey(String dictCode) {
        return "campus:" + TenantContext.get() + ":dict:" + dictCode;
    }

    public List<SysDictItem> items(String dictCode) {
        String ck = cacheKey(dictCode);
        String cached = redis.opsForValue().get(ck);
        if (cached != null) {
            try {
                return objectMapper.readValue(cached, new TypeReference<List<SysDictItem>>() {
                });
            } catch (Exception ignored) {
            }
        }
        List<SysDictItem> items = itemMapper.selectList(new LambdaQueryWrapper<SysDictItem>()
                .eq(SysDictItem::getDictCode, dictCode)
                .eq(SysDictItem::getEnabled, 1)
                .orderByAsc(SysDictItem::getSortNo));
        try {
            redis.opsForValue().set(ck, objectMapper.writeValueAsString(items), Duration.ofMinutes(5));
        } catch (Exception ignored) {
        }
        return items;
    }

    /** 将内部编码翻译成业务术语；未命中时原样返回（业务表直接存储业务术语）。 */
    public String translate(String dictCode, String value) {
        if (value == null || value.isBlank()) {
            return value;
        }
        return items(dictCode).stream()
                .filter(i -> value.equals(i.getItemValue()))
                .map(SysDictItem::getItemLabel)
                .findFirst()
                .orElse(value);
    }

    public void evict(String dictCode) {
        redis.delete(cacheKey(dictCode));
    }

    public void validateTerm(String label) {
        TermValidator.requireValid(label, "字典项名称");
    }

    public List<SysDictType> types() {
        return typeMapper.selectList(new LambdaQueryWrapper<SysDictType>().orderByAsc(SysDictType::getId));
    }
}
