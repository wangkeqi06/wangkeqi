package com.qilin.common.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.redis.connection.RedisConnectionFactory;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.data.redis.serializer.StringRedisSerializer;

@Configuration
public class RedisConfig {

    @Bean
    public RedisTemplate<String, Object> redisTemplate(RedisConnectionFactory factory) {
        RedisTemplate<String, Object> template = new RedisTemplate<>();
        template.setConnectionFactory(factory);

        // 1. Key 和 HashKey 使用 String 序列化
        StringRedisSerializer stringSerializer = new StringRedisSerializer();
        template.setKeySerializer(stringSerializer);
        template.setHashKeySerializer(stringSerializer);

        // 2. Value 和 HashValue 使用 Fastjson2 序列化（带类型信息，反序列化时能还原具体类）
        template.setValueSerializer(FastJson2JsonRedisSerializer.withTypeInfo(Object.class));
        template.setHashValueSerializer(FastJson2JsonRedisSerializer.withTypeInfo(Object.class));

        template.afterPropertiesSet();
        return template;
    }
}
