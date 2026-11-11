package com.qilin.user.service;

import com.qilin.common.exception.BizException;
import com.qilin.user.config.MailProperties;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;
import org.springframework.mail.javamail.JavaMailSender;

import java.time.Duration;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class VerificationCodeServiceTest {

    private StringRedisTemplate redis;
    private ValueOperations<String, String> valueOps;
    private VerificationCodeService service;

    @BeforeEach
    @SuppressWarnings("unchecked")
    void setUp() {
        redis = mock(StringRedisTemplate.class);
        valueOps = mock(ValueOperations.class);
        when(redis.opsForValue()).thenReturn(valueOps);
        when(valueOps.setIfAbsent(anyString(), anyString(), any(Duration.class))).thenReturn(true);
        when(valueOps.increment(anyString())).thenReturn(1L);
        ObjectProvider<JavaMailSender> provider = mock(ObjectProvider.class);
        MailProperties properties = new MailProperties();
        properties.setMock(true);
        service = new VerificationCodeService(redis, provider, properties);
    }

    @Test
    void mockMailReturnsCodeForLocalEndToEndAndConsumesItOnce() {
        Map<String, Object> sent = service.send("buyer@qq.com", "REGISTER");
        String code = String.valueOf(sent.get("mockCode"));
        assertTrue(code.matches("\\d{6}"));

        ArgumentCaptor<String> key = ArgumentCaptor.forClass(String.class);
        ArgumentCaptor<String> value = ArgumentCaptor.forClass(String.class);
        verify(valueOps).set(key.capture(), value.capture(), any(Duration.class));
        when(valueOps.get(key.getValue())).thenReturn(value.getValue());

        service.verifyAndConsume("buyer@qq.com", "REGISTER", code);
        verify(redis).delete(key.getValue());
    }

    @Test
    void rejectsNonQqMailAndSendCooldown() {
        BizException invalid = assertThrows(BizException.class,
                () -> service.send("buyer@example.com", "REGISTER"));
        assertEquals(400, invalid.getCode());

        when(valueOps.setIfAbsent(anyString(), anyString(), any(Duration.class))).thenReturn(false);
        BizException limited = assertThrows(BizException.class,
                () -> service.send("buyer@qq.com", "REGISTER"));
        assertEquals(429, limited.getCode());
    }
}
