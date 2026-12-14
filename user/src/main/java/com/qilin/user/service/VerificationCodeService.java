package com.qilin.user.service;

import com.qilin.common.exception.BizException;
import com.qilin.user.config.MailProperties;
import jakarta.mail.MessagingException;
import jakarta.mail.internet.MimeMessage;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.mail.MailException;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.stereotype.Service;
import org.springframework.util.DigestUtils;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

@Slf4j
@Service
public class VerificationCodeService {

    private static final int CODE_TTL_SECONDS = 300;
    private static final int COOLDOWN_SECONDS = 60;
    private static final int MAX_ATTEMPTS = 5;
    private static final SecureRandom RANDOM = new SecureRandom();

    /** 允许的验证码场景 */
    private static final Set<String> SCENES = Set.of("REGISTER", "RESET_PASSWORD", "BIND_EMAIL", "CHANGE_EMAIL");

    private final StringRedisTemplate redis;
    private final ObjectProvider<JavaMailSender> mailSenderProvider;
    private final MailProperties properties;

    public VerificationCodeService(StringRedisTemplate redis,
                                   ObjectProvider<JavaMailSender> mailSenderProvider,
                                   MailProperties properties) {
        this.redis = redis;
        this.mailSenderProvider = mailSenderProvider;
        this.properties = properties;
    }

    public Map<String, Object> send(String rawMail, String rawScene) {
        String mail = normalizeMail(rawMail);
        String scene = normalizeScene(rawScene);
        String mailKey = shortHash(mail);
        Boolean accepted = redis.opsForValue().setIfAbsent(
                cooldownKey(scene, mailKey), "1", Duration.ofSeconds(COOLDOWN_SECONDS));
        if (!Boolean.TRUE.equals(accepted)) {
            throw new BizException(429, "验证码发送过于频繁，请稍后再试");
        }

        String code = String.format("%06d", RANDOM.nextInt(1_000_000));
        redis.opsForValue().set(codeKey(scene, mailKey), hashCode(scene, mailKey, code), Duration.ofSeconds(CODE_TTL_SECONDS));
        redis.delete(attemptKey(scene, mailKey));

        if (!properties.isMock()) {
            sendRealMail(mail, scene, code);
        }

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("expiresIn", CODE_TTL_SECONDS);
        result.put("cooldown", COOLDOWN_SECONDS);
        result.put("mock", properties.isMock());
        if (properties.isMock()) {
            result.put("mockCode", code);
            result.put("notice", "当前为开发环境 Mock 邮件，验证码仅用于本地验收");
        }
        return result;
    }

    public void verifyAndConsume(String rawMail, String rawScene, String code) {
        String mail = normalizeMail(rawMail);
        String scene = normalizeScene(rawScene);
        if (code == null || !code.matches("\\d{6}")) {
            throw new BizException(400, "请输入 6 位邮箱验证码");
        }
        String mailKey = shortHash(mail);
        String attemptKey = attemptKey(scene, mailKey);
        Long attempts = redis.opsForValue().increment(attemptKey);
        if (attempts != null && attempts == 1L) {
            redis.expire(attemptKey, Duration.ofSeconds(CODE_TTL_SECONDS));
        }
        if (attempts != null && attempts > MAX_ATTEMPTS) {
            redis.delete(codeKey(scene, mailKey));
            throw new BizException(429, "验证码错误次数过多，请重新获取");
        }

        String stored = redis.opsForValue().get(codeKey(scene, mailKey));
        if (stored == null) {
            throw new BizException(400, "验证码已过期，请重新获取");
        }
        byte[] expected = stored.getBytes(StandardCharsets.UTF_8);
        byte[] actual = hashCode(scene, mailKey, code).getBytes(StandardCharsets.UTF_8);
        if (!MessageDigest.isEqual(expected, actual)) {
            throw new BizException(400, "验证码错误");
        }
        redis.delete(codeKey(scene, mailKey));
        redis.delete(attemptKey);
        redis.delete(cooldownKey(scene, mailKey));
    }

    private void sendRealMail(String mail, String scene, String code) {
        JavaMailSender sender = mailSenderProvider.getIfAvailable();
        if (sender == null || isBlank(properties.getUsername()) || isBlank(properties.getPassword())) {
            throw new BizException(503, "邮件服务未配置，请设置 MAIL_USERNAME 和 MAIL_PASSWORD");
        }
        String action = switch (scene) {
            case "REGISTER" -> "注册";
            case "RESET_PASSWORD" -> "重置密码";
            case "BIND_EMAIL" -> "绑定邮箱";
            default -> "账户安全验证";
        };
        try {
            MimeMessage message = sender.createMimeMessage();
            MimeMessageHelper helper = new MimeMessageHelper(message, false, StandardCharsets.UTF_8.name());
            helper.setFrom(properties.getUsername());
            helper.setTo(mail);
            helper.setSubject("麒麟商城 - " + action + "验证码");
            helper.setText("您正在进行" + action + "，验证码为 " + code
                    + "，5 分钟内有效。若非本人操作，请忽略本邮件。", false);
            sender.send(message);
        } catch (MessagingException | MailException e) {
            log.error("验证码邮件发送失败，scene={}", scene, e);
            throw new BizException(502, "邮件发送失败，请检查 QQ 邮箱授权码与 SMTP 配置");
        }
    }

    private String codeKey(String scene, String mailKey) {
        return "qilinmall:auth:code:" + scene + ":" + mailKey;
    }

    private String attemptKey(String scene, String mailKey) {
        return "qilinmall:auth:attempt:" + scene + ":" + mailKey;
    }

    private String cooldownKey(String scene, String mailKey) {
        return "qilinmall:auth:cooldown:" + scene + ":" + mailKey;
    }

    private String hashCode(String scene, String mailKey, String code) {
        return DigestUtils.md5DigestAsHex((scene + ":" + mailKey + ":" + code).getBytes(StandardCharsets.UTF_8));
    }

    private String shortHash(String value) {
        return DigestUtils.md5DigestAsHex(value.getBytes(StandardCharsets.UTF_8));
    }

    private String normalizeMail(String mail) {
        if (isBlank(mail)) {
            throw new BizException(400, "邮箱不能为空");
        }
        String normalized = mail.trim().toLowerCase(Locale.ROOT);
        if (!normalized.matches("^[A-Za-z0-9._%+-]+@qq\\.com$")) {
            throw new BizException(400, "请使用有效的 QQ 邮箱");
        }
        return normalized;
    }

    private String normalizeScene(String scene) {
        String value = scene == null ? "REGISTER" : scene.trim().toUpperCase(Locale.ROOT);
        if (!SCENES.contains(value)) {
            throw new BizException(400, "不支持的验证码场景");
        }
        return value;
    }

    private boolean isBlank(String value) {
        return value == null || value.isBlank();
    }
}
