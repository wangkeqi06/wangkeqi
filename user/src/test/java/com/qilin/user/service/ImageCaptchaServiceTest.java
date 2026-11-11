package com.qilin.user.service;

import com.qilin.common.exception.BizException;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.time.Duration;
import java.util.HashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class ImageCaptchaServiceTest {

    @Test
    void generatesReadablePngAndConsumesMatchingCode() throws Exception {
        StringRedisTemplate redis = mock(StringRedisTemplate.class);
        @SuppressWarnings("unchecked")
        ValueOperations<String, String> values = mock(ValueOperations.class);
        Map<String, String> stored = new HashMap<>();
        when(redis.opsForValue()).thenReturn(values);
        doAnswer(invocation -> {
            stored.put(invocation.getArgument(0), invocation.getArgument(1));
            return null;
        }).when(values).set(anyString(), anyString(), any(Duration.class));
        when(values.get(anyString())).thenAnswer(invocation -> stored.get(invocation.getArgument(0)));
        when(values.increment(anyString())).thenReturn(1L);

        ImageCaptchaService service = new ImageCaptchaService(redis, false);
        MockHttpServletResponse response = new MockHttpServletResponse();
        ImageCaptchaService.Challenge challenge = service.generate(response);

        BufferedImage image = ImageIO.read(new ByteArrayInputStream(challenge.image()));
        assertEquals(128, image.getWidth());
        assertEquals(46, image.getHeight());
        assertTrue(response.getHeader("Set-Cookie").contains(ImageCaptchaService.COOKIE_NAME));

        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setCookies(new Cookie(ImageCaptchaService.COOKIE_NAME, challenge.id()));
        service.verifyAndConsume(request, challenge.testCode());

        verify(redis).delete("qilinmall:auth:captcha:" + challenge.id());
    }

    @Test
    void rejectsWrongCodeWithoutConsumingChallenge() {
        StringRedisTemplate redis = mock(StringRedisTemplate.class);
        @SuppressWarnings("unchecked")
        ValueOperations<String, String> values = mock(ValueOperations.class);
        Map<String, String> stored = new HashMap<>();
        when(redis.opsForValue()).thenReturn(values);
        doAnswer(invocation -> {
            stored.put(invocation.getArgument(0), invocation.getArgument(1));
            return null;
        }).when(values).set(anyString(), anyString(), any(Duration.class));
        when(values.get(anyString())).thenAnswer(invocation -> stored.get(invocation.getArgument(0)));
        when(values.increment(anyString())).thenReturn(1L);

        ImageCaptchaService service = new ImageCaptchaService(redis, false);
        ImageCaptchaService.Challenge challenge = service.generate(new MockHttpServletResponse());
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setCookies(new Cookie(ImageCaptchaService.COOKIE_NAME, challenge.id()));

        String wrongCode = challenge.testCode().equals("9999") ? "0000" : "9999";
        BizException exception = assertThrows(BizException.class,
                () -> service.verifyAndConsume(request, wrongCode));
        assertEquals("图形验证码错误，请重新输入", exception.getMessage());
        assertTrue(stored.containsKey("qilinmall:auth:captcha:" + challenge.id()));
    }
}
