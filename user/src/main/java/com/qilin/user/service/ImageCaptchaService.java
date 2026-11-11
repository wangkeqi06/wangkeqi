package com.qilin.user.service;

import com.qilin.common.exception.BizException;
import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.apache.commons.codec.digest.DigestUtils;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseCookie;
import org.springframework.stereotype.Service;

import javax.imageio.ImageIO;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.geom.AffineTransform;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.Duration;
import java.util.UUID;

@Service
public class ImageCaptchaService {

    public static final String COOKIE_NAME = "qilin_captcha";
    private static final String KEY_PREFIX = "qilinmall:auth:captcha:";
    private static final String ATTEMPT_PREFIX = "qilinmall:auth:captcha-attempt:";
    private static final int WIDTH = 128;
    private static final int HEIGHT = 46;
    private static final int MAX_ATTEMPTS = 5;
    private static final Duration TTL = Duration.ofMinutes(5);
    private static final SecureRandom RANDOM = new SecureRandom();

    private final StringRedisTemplate redis;
    private final boolean secureCookie;

    public ImageCaptchaService(StringRedisTemplate redis,
                               @Value("${qilin.cookie.secure:false}") boolean secureCookie) {
        this.redis = redis;
        this.secureCookie = secureCookie;
    }

    public Challenge generate(HttpServletResponse response) {
        String id = UUID.randomUUID().toString();
        String code = String.format("%04d", RANDOM.nextInt(10_000));
        redis.opsForValue().set(KEY_PREFIX + id, hash(id, code), TTL);
        redis.delete(ATTEMPT_PREFIX + id);

        ResponseCookie cookie = ResponseCookie.from(COOKIE_NAME, id)
                .httpOnly(true)
                .secure(secureCookie)
                .sameSite("Lax")
                .path("/api/user/v1")
                .maxAge(TTL)
                .build();
        response.addHeader(HttpHeaders.SET_COOKIE, cookie.toString());
        return new Challenge(id, code, render(code));
    }

    public void verifyAndConsume(HttpServletRequest request, String input) {
        String id = cookieValue(request);
        if (id == null || id.isBlank()) {
            throw new BizException(400, "请先获取图形验证码");
        }
        String code = input == null ? "" : input.trim();
        if (!code.matches("\\d{4}")) {
            throw new BizException(400, "请输入 4 位图形验证码");
        }

        String key = KEY_PREFIX + id;
        String stored = redis.opsForValue().get(key);
        if (stored == null) {
            throw new BizException(400, "图形验证码已过期，请刷新后重试");
        }

        String attemptKey = ATTEMPT_PREFIX + id;
        Long attempts = redis.opsForValue().increment(attemptKey);
        if (attempts != null && attempts == 1L) {
            redis.expire(attemptKey, TTL);
        }
        if (attempts != null && attempts > MAX_ATTEMPTS) {
            redis.delete(key);
            redis.delete(attemptKey);
            throw new BizException(429, "图形验证码错误次数过多，请刷新后重试");
        }

        byte[] expected = stored.getBytes(StandardCharsets.UTF_8);
        byte[] actual = hash(id, code).getBytes(StandardCharsets.UTF_8);
        if (!MessageDigest.isEqual(expected, actual)) {
            throw new BizException(400, "图形验证码错误，请重新输入");
        }
        redis.delete(key);
        redis.delete(attemptKey);
    }

    private String cookieValue(HttpServletRequest request) {
        Cookie[] cookies = request.getCookies();
        if (cookies == null) {
            return null;
        }
        for (Cookie cookie : cookies) {
            if (COOKIE_NAME.equals(cookie.getName())) {
                return cookie.getValue();
            }
        }
        return null;
    }

    private String hash(String id, String code) {
        return DigestUtils.sha256Hex(id + ":" + code);
    }

    private byte[] render(String code) {
        BufferedImage image = new BufferedImage(WIDTH, HEIGHT, BufferedImage.TYPE_INT_RGB);
        Graphics2D graphics = image.createGraphics();
        try {
            graphics.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            graphics.setColor(new Color(246, 242, 233));
            graphics.fillRect(0, 0, WIDTH, HEIGHT);

            for (int i = 0; i < 7; i++) {
                graphics.setColor(new Color(160 + RANDOM.nextInt(70),
                        150 + RANDOM.nextInt(70), 130 + RANDOM.nextInt(80), 150));
                graphics.setStroke(new BasicStroke(1 + RANDOM.nextFloat()));
                graphics.drawLine(RANDOM.nextInt(WIDTH), RANDOM.nextInt(HEIGHT),
                        RANDOM.nextInt(WIDTH), RANDOM.nextInt(HEIGHT));
            }

            graphics.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 29));
            for (int i = 0; i < code.length(); i++) {
                AffineTransform original = graphics.getTransform();
                double angle = Math.toRadians(-10 + RANDOM.nextInt(21));
                int x = 14 + i * 27;
                int y = 34 + RANDOM.nextInt(5) - 2;
                graphics.rotate(angle, x, y);
                graphics.setColor(new Color(45 + RANDOM.nextInt(45),
                        52 + RANDOM.nextInt(45), 48 + RANDOM.nextInt(45)));
                graphics.drawString(String.valueOf(code.charAt(i)), x, y);
                graphics.setTransform(original);
            }

            for (int i = 0; i < 45; i++) {
                graphics.setColor(new Color(90 + RANDOM.nextInt(100),
                        90 + RANDOM.nextInt(100), 80 + RANDOM.nextInt(100), 110));
                graphics.fillOval(RANDOM.nextInt(WIDTH), RANDOM.nextInt(HEIGHT), 1, 1);
            }
        } finally {
            graphics.dispose();
        }

        try (ByteArrayOutputStream output = new ByteArrayOutputStream()) {
            ImageIO.write(image, "png", output);
            return output.toByteArray();
        } catch (IOException e) {
            throw new IllegalStateException("图形验证码生成失败", e);
        }
    }

    public record Challenge(String id, String testCode, byte[] image) {
    }
}
