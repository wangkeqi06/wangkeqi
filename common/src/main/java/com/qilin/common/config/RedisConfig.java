package com.qilin.common.config;

import com.alibaba.fastjson2.JSONReader;
import com.alibaba.fastjson2.JSONWriter;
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

        // 2. Value 和 HashValue 使用 Fastjson2 序列化
        // 创建序列化器，并开启 WriteClassName 以支持多态和类型还原
        FastJson2JsonRedisSerializer<Object> fastJsonSerializer = 
                new FastJson2JsonRedisSerializer<>(Object.class);
        
        // 配置序列化特性 (可选，但推荐)
        // 开启类型信息写入，这样反序列化时不需要指定具体类就能还原
        // 注意：生产环境建议配置白名单 (AutoTypeSupport) 以保证安全
        fastJsonSerializer.setJsonWriterFeatures(JSONWriter.Feature.WriteClassName);
        fastJsonSerializer.setJsonReaderFeatures(JSONReader.Feature.SupportAutoType);

        template.setValueSerializer(fastJsonSerializer);
        template.setHashValueSerializer(fastJsonSerializer);

        template.afterPropertiesSet();
        return template;
    }
}
