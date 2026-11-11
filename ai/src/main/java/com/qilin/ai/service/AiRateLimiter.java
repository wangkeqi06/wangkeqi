package com.qilin.ai.service;

import com.qilin.common.exception.BizException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

import java.time.Duration;

@Service
public class AiRateLimiter {

    private final StringRedisTemplate redis;

    public AiRateLimiter(StringRedisTemplate redis) {
        this.redis = redis;
    }

    public void acquire(Long userId) {
        String key = "qilinmall:ai:rate:" + userId;
        Long count = redis.opsForValue().increment(key);
        if (count != null && count == 1) {
            redis.expire(key, Duration.ofMinutes(1));
        }
        if (count != null && count > 20) {
            throw new BizException(429, "AI 请求过于频繁，请稍后再试");
        }
    }
}
