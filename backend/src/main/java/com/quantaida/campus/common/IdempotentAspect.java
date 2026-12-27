package com.quantaida.campus.common;

import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import java.time.Duration;

@Slf4j
@Aspect
@Component
@RequiredArgsConstructor
public class IdempotentAspect {
    private final StringRedisTemplate redis;
    private final ObjectMapper objectMapper;

    @Around("@annotation(idempotent)")
    public Object around(ProceedingJoinPoint pjp, Idempotent idempotent) throws Throwable {
        ServletRequestAttributes attrs = (ServletRequestAttributes) RequestContextHolder.getRequestAttributes();
        if (attrs == null) {
            return pjp.proceed();
        }
        HttpServletRequest request = attrs.getRequest();
        String key = request.getHeader("X-Idempotency-Key");
        if (key == null || key.isBlank()) {
            return pjp.proceed();
        }
        String cacheKey = "campus:" + TenantContext.get() + ":idem:" + idempotent.value() + ":" + key.trim();
        Boolean first = redis.opsForValue().setIfAbsent(cacheKey, "__RUNNING__", Duration.ofMinutes(idempotent.minutes()));
        if (!Boolean.TRUE.equals(first)) {
            String cached = redis.opsForValue().get(cacheKey);
            if (cached != null && !"__RUNNING__".equals(cached)) {
                return objectMapper.readValue(cached, Object.class);
            }
            throw BizException.conflict("请勿重复提交，正在处理中");
        }
        try {
            Object result = pjp.proceed();
            try {
                redis.opsForValue().set(cacheKey, objectMapper.writeValueAsString(result), Duration.ofMinutes(idempotent.minutes()));
            } catch (Exception e) {
                log.warn("campus. 幂等结果缓存失败 key={}", cacheKey);
            }
            return result;
        } catch (Throwable t) {
            redis.delete(cacheKey);
            throw t;
        }
    }
}
