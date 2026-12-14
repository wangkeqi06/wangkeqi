package com.qilin.common.config;

import com.alibaba.fastjson2.JSON;
import com.alibaba.fastjson2.JSONReader;
import com.alibaba.fastjson2.JSONWriter;
import org.springframework.data.redis.serializer.RedisSerializer;
import org.springframework.lang.Nullable;

import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;

/**
 * Fastjson2 实现的 Redis 序列化器
 */
public class FastJson2JsonRedisSerializer<T> implements RedisSerializer<T> {

    public static final Charset DEFAULT_CHARSET = StandardCharsets.UTF_8;

    private Class<T> clazz;
    private JSONReader.Feature[] readerFeatures;
    private JSONWriter.Feature[] writerFeatures;

    public FastJson2JsonRedisSerializer(Class<T> clazz) {
        super();
        this.clazz = clazz;
    }

    /**
     * 构造带类型信息的序列化器：写时带 @type，读时按 @type 还原。
     * 这两个 Feature 必须成对出现，否则取出来的是 JSONObject，一强转就 ClassCastException。
     * RedisTemplate 与 Spring Cache 两处配置共用，避免各写一遍再走偏。
     */
    public static <T> FastJson2JsonRedisSerializer<T> withTypeInfo(Class<T> clazz) {
        FastJson2JsonRedisSerializer<T> serializer = new FastJson2JsonRedisSerializer<>(clazz);
        serializer.setJsonWriterFeatures(JSONWriter.Feature.WriteClassName);
        serializer.setJsonReaderFeatures(JSONReader.Feature.SupportAutoType);
        return serializer;
    }

    @Override
    @Nullable
    public byte[] serialize(@Nullable T t) {
        if (t == null) {
            return new byte[0];
        }
        try {
            return JSON.toJSONBytes(t, writerFeatures);
        } catch (Exception ex) {
            throw new RuntimeException("Serialize error", ex);
        }
    }

    @Override
    @Nullable
    public T deserialize(@Nullable byte[] bytes) {
        if (bytes == null || bytes.length <= 0) {
            return null;
        }
        try {
            return JSON.parseObject(bytes, clazz, readerFeatures);
        } catch (Exception ex) {
            throw new RuntimeException("Deserialize error", ex);
        }
    }

    public void setClazz(Class<T> clazz) {
        this.clazz = clazz;
    }

    public void setJsonReaderFeatures(JSONReader.Feature... readerFeatures) {
        this.readerFeatures = readerFeatures;
    }

    public void setJsonWriterFeatures(JSONWriter.Feature... writerFeatures) {
        this.writerFeatures = writerFeatures;
    }
}
