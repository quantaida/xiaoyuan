package com.quantaida.campus.module.system.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.quantaida.campus.common.BizException;
import com.quantaida.campus.common.TenantContext;
import com.quantaida.campus.module.system.entity.SysParam;
import com.quantaida.campus.module.system.mapper.SysParamMapper;
import com.quantaida.campus.module.tenant.entity.PlatformParam;
import com.quantaida.campus.module.tenant.mapper.PlatformParamMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.time.Duration;
import java.util.List;
import java.util.Map;

@Service
@RequiredArgsConstructor
public class ParamService {
    private final SysParamMapper sysParamMapper;
    private final PlatformParamMapper platformParamMapper;
    private final StringRedisTemplate redis;
    private final ObjectMapper objectMapper;

    private String cacheKey(String key) {
        return "campus:" + TenantContext.get() + ":param:" + key;
    }

    /** 两层读取：学校覆盖 → 平台默认 */
    public String get(String key) {
        String ck = cacheKey(key);
        String cached = redis.opsForValue().get(ck);
        if (cached != null) {
            return "__NULL__".equals(cached) ? null : cached;
        }
        SysParam sp = sysParamMapper.selectOne(new LambdaQueryWrapper<SysParam>()
                .eq(SysParam::getParamKey, key).last("LIMIT 1"));
        String value = sp == null ? null : sp.getParamValue();
        if (value == null) {
            PlatformParam pp = platformParamMapper.selectOne(new LambdaQueryWrapper<PlatformParam>()
                    .eq(PlatformParam::getParamKey, key).last("LIMIT 1"));
            value = pp == null ? null : pp.getParamValue();
        }
        redis.opsForValue().set(ck, value == null ? "__NULL__" : value, Duration.ofMinutes(5));
        return value;
    }

    public String require(String key) {
        String v = get(key);
        if (v == null || v.isBlank()) {
            throw BizException.of("系统参数尚未配置：" + key);
        }
        return v;
    }

    public int getInt(String key, int defaultValue) {
        String v = get(key);
        if (v == null || v.isBlank()) {
            return defaultValue;
        }
        try {
            return Integer.parseInt(v.trim());
        } catch (NumberFormatException e) {
            return defaultValue;
        }
    }

    public BigDecimal getDecimal(String key, BigDecimal defaultValue) {
        String v = get(key);
        if (v == null || v.isBlank()) {
            return defaultValue;
        }
        try {
            return new BigDecimal(v.trim());
        } catch (NumberFormatException e) {
            return defaultValue;
        }
    }

    public boolean getBool(String key, boolean defaultValue) {
        String v = get(key);
        return v == null || v.isBlank() ? defaultValue : "true".equalsIgnoreCase(v.trim());
    }

    public void update(String tenantIdKey, String paramKey, String value) {
        SysParam sp = sysParamMapper.selectOne(new LambdaQueryWrapper<SysParam>()
                .eq(SysParam::getParamKey, paramKey).last("LIMIT 1"));
        if (sp == null) {
            sp = new SysParam();
            sp.setParamKey(paramKey);
            sp.setParamValue(value);
            sp.setParamGroup(paramKey.contains(".") ? paramKey.substring(0, paramKey.indexOf('.')) : "business");
            sp.setValueType("文本");
            sysParamMapper.insert(sp);
        } else {
            sp.setParamValue(value);
            sysParamMapper.updateById(sp);
        }
        redis.delete(cacheKey(paramKey));
    }

    public List<SysParam> listByGroup(String group) {
        return sysParamMapper.selectList(new LambdaQueryWrapper<SysParam>()
                .eq(group != null && !group.isBlank(), SysParam::getParamGroup, group)
                .orderByAsc(SysParam::getId));
    }
}
