package com.quantaida.campus.framework.security;

import com.quantaida.campus.common.TenantContext;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

import javax.imageio.ImageIO;
import java.awt.*;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.security.SecureRandom;
import java.time.Duration;
import java.util.Base64;

@Service
@RequiredArgsConstructor
public class CaptchaService {
    private static final String CHARS = "23456789ABCDEFGHJKLMNPQRSTUVWXYZ";
    private static final SecureRandom RANDOM = new SecureRandom();
    private final StringRedisTemplate redis;

    @Value("${campus.captcha-ttl-minutes:5}")
    private long ttlMinutes;

    public String key(String tenantScope, String captchaId) {
        return "campus:" + tenantScope + ":captcha:" + captchaId;
    }

    public Captcha create(String tenantScope) {
        String id = java.util.UUID.randomUUID().toString().replace("-", "");
        StringBuilder code = new StringBuilder();
        for (int i = 0; i < 4; i++) {
            code.append(CHARS.charAt(RANDOM.nextInt(CHARS.length())));
        }
        redis.opsForValue().set(key(tenantScope, id), code.toString(), Duration.ofMinutes(ttlMinutes));
        return new Captcha(id, "data:image/png;base64," + draw(code.toString()));
    }

    public boolean verify(String tenantScope, String captchaId, String input) {
        if (captchaId == null || input == null) {
            return false;
        }
        String k = key(tenantScope, captchaId);
        String expected = redis.opsForValue().get(k);
        redis.delete(k);
        return expected != null && expected.equalsIgnoreCase(input.trim());
    }

    private String draw(String code) {
        int width = 120, height = 40;
        BufferedImage image = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = image.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setColor(new Color(0xEA, 0xF2, 0xFF));
        g.fillRect(0, 0, width, height);
        for (int i = 0; i < 6; i++) {
            g.setColor(new Color(0x1F + RANDOM.nextInt(120), 0x6F + RANDOM.nextInt(100), 0xEB - RANDOM.nextInt(120)));
            g.drawLine(RANDOM.nextInt(width), RANDOM.nextInt(height), RANDOM.nextInt(width), RANDOM.nextInt(height));
        }
        g.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 26));
        for (int i = 0; i < code.length(); i++) {
            g.setColor(new Color(0x0F + RANDOM.nextInt(40), 0x2A + RANDOM.nextInt(60), 0x5A + RANDOM.nextInt(100)));
            g.drawString(String.valueOf(code.charAt(i)), 14 + i * 24, 29 + RANDOM.nextInt(5) - 2);
        }
        g.dispose();
        try (ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            ImageIO.write(image, "png", out);
            return Base64.getEncoder().encodeToString(out.toByteArray());
        } catch (Exception e) {
            throw new IllegalStateException("验证码生成失败", e);
        }
    }

    public record Captcha(String captchaId, String image) {
    }
}
