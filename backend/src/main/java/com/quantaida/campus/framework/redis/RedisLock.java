package com.quantaida.campus.framework.redis;

import lombok.RequiredArgsConstructor;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.Collections;
import java.util.UUID;

/** Redis 分布式锁：SET NX PX + Lua 校验持有者释放。 */
@Component
@RequiredArgsConstructor
public class RedisLock {
    private final StringRedisTemplate redis;
    private static final DefaultRedisScript<Long> UNLOCK = new DefaultRedisScript<>(
            "if redis.call('get', KEYS[1]) == ARGV[1] then return redis.call('del', KEYS[1]) else return 0 end", Long.class);

    public String tryLock(String key, long seconds) {
        String token = UUID.randomUUID().toString();
        Boolean ok = redis.opsForValue().setIfAbsent(key, token, Duration.ofSeconds(seconds));
        return Boolean.TRUE.equals(ok) ? token : null;
    }

    public void unlock(String key, String token) {
        if (token != null) {
            redis.execute(UNLOCK, Collections.singletonList(key), token);
        }
    }
}
