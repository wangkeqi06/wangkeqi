package com.qilin.common.config;

import com.alibaba.fastjson2.JSONReader;
import com.alibaba.fastjson2.JSONWriter;
import org.springframework.cache.annotation.EnableCaching;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.redis.cache.RedisCacheConfiguration;
import org.springframework.data.redis.cache.RedisCacheManager;
import org.springframework.data.redis.connection.RedisConnectionFactory;
import org.springframework.data.redis.serializer.RedisSerializationContext;
import org.springframework.data.redis.serializer.StringRedisSerializer;

import java.time.Duration;

/**
 * Spring Cache 配置：让 @Cacheable / @CacheEvict 把数据存到 Redis
 *
 * 为什么要自己配序列化器？
 * 默认的 JDK 序列化会把对象写成二进制，用 redis-cli 看是一堆乱码，也没法和别的语言互通。
 * 用 JSON 存，人看得懂、别的服务也能读。
 */
@Configuration
@EnableCaching
public class CacheConfig {

    @Bean
    public RedisCacheManager cacheManager(RedisConnectionFactory connectionFactory) {
        FastJson2JsonRedisSerializer<Object> fastJsonSerializer =
                new FastJson2JsonRedisSerializer<>(Object.class);

        // 写：把类名一起写进 JSON（@type 字段）
        fastJsonSerializer.setJsonWriterFeatures(JSONWriter.Feature.WriteClassName);
        // 读：允许按 @type 还原成原来的类
        // 这两行必须成对出现！只写不读的话，取出来的是 JSONObject，
        // 业务代码一强转就 ClassCastException（商品详情缓存踩过这个坑）。
        fastJsonSerializer.setJsonReaderFeatures(JSONReader.Feature.SupportAutoType);

        RedisCacheConfiguration config = RedisCacheConfiguration.defaultCacheConfig()
                // 默认 1 小时过期，防止脏数据永远留在缓存里
                .entryTtl(Duration.ofHours(1))
                // 不缓存 null：否则"查不到"这个结果也会被缓存，之后新增了数据还查不到
                .disableCachingNullValues()
                .serializeKeysWith(RedisSerializationContext.SerializationPair
                        .fromSerializer(new StringRedisSerializer()))
                .serializeValuesWith(RedisSerializationContext.SerializationPair
                        .fromSerializer(fastJsonSerializer));

        return RedisCacheManager.builder(connectionFactory)
                .cacheDefaults(config)
                .build();
    }
}
