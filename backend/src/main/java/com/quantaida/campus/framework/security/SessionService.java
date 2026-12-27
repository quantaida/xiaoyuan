package com.quantaida.campus.framework.security;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.quantaida.campus.common.LoginUser;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.util.Set;

@Service
@RequiredArgsConstructor
public class SessionService {
    private final StringRedisTemplate redis;
    private final ObjectMapper objectMapper;

    @Value("${campus.token-ttl-minutes:30}")
    private long ttlMinutes;

    public static long homeTenantOf(String token) {
        if (token == null || !token.startsWith("t")) {
            return -1;
        }
        int idx = token.indexOf('_');
        if (idx <= 1) {
            return -1;
        }
        try {
            return Long.parseLong(token.substring(1, idx));
        } catch (NumberFormatException e) {
            return -1;
        }
    }

    public static String newToken(long homeTenantId) {
        return "t" + homeTenantId + "_" + java.util.UUID.randomUUID().toString().replace("-", "");
    }

    private String sessionKey(long homeTenant, String token) {
        return "campus:" + homeTenant + ":session:" + token;
    }

    private String userSessionsKey(long homeTenant, long userId) {
        return "campus:" + homeTenant + ":user-sessions:" + userId;
    }

    public void save(LoginUser user) {
        long home = user.isPlatform() ? 0L : user.getTenantId();
        try {
            String json = objectMapper.writeValueAsString(user);
            redis.opsForValue().set(sessionKey(home, user.getToken()), json, Duration.ofMinutes(ttlMinutes));
            redis.opsForSet().add(userSessionsKey(home, user.getUserId()), user.getToken());
            redis.expire(userSessionsKey(home, user.getUserId()), Duration.ofDays(7));
        } catch (Exception e) {
            throw new IllegalStateException("会话保存失败", e);
        }
    }

    public LoginUser get(String token) {
        long home = homeTenantOf(token);
        if (home < 0) {
            return null;
        }
        String json = redis.opsForValue().get(sessionKey(home, token));
        if (json == null) {
            return null;
        }
        try {
            LoginUser user = objectMapper.readValue(json, LoginUser.class);
            // 活跃会话续期
            redis.expire(sessionKey(home, token), Duration.ofMinutes(ttlMinutes));
            return user;
        } catch (Exception e) {
            return null;
        }
    }

    public void remove(LoginUser user) {
        long home = user.isPlatform() ? 0L : user.getTenantId();
        redis.delete(sessionKey(home, user.getToken()));
        redis.opsForSet().remove(userSessionsKey(home, user.getUserId()), user.getToken());
    }

    public void removeByToken(String token) {
        long home = homeTenantOf(token);
        if (home >= 0) {
            redis.delete(sessionKey(home, token));
        }
    }

    /** 强制某用户全部会话失效（改密、重置口令、强制下线） */
    public void invalidateUser(long homeTenant, long userId) {
        Set<String> tokens = redis.opsForSet().members(userSessionsKey(homeTenant, userId));
        if (tokens != null) {
            for (String t : tokens) {
                redis.delete(sessionKey(homeTenant, t));
            }
        }
        redis.delete(userSessionsKey(homeTenant, userId));
    }

    public void invalidateByToken(long homeTenant, long userId, String token) {
        redis.delete(sessionKey(homeTenant, token));
        redis.opsForSet().remove(userSessionsKey(homeTenant, userId), token);
    }
}
