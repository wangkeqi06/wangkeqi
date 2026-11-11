package com.qilin.seckill.service;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.connection.RedisPassword;
import org.springframework.data.redis.connection.RedisStandaloneConfiguration;
import org.springframework.data.redis.connection.lettuce.LettuceConnectionFactory;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.data.redis.RedisConnectionFailureException;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Properties;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import static org.junit.jupiter.api.Assertions.assertEquals;

class SeckillRedisConcurrencyTest {

    private static LettuceConnectionFactory factory;
    private static StringRedisTemplate redis;
    private static String namespace;

    @BeforeAll
    static void connectRedis() throws IOException {
        Path env = Files.exists(Path.of("..", "config", ".env"))
                ? Path.of("..", "config", ".env") : Path.of("config", ".env");
        Assumptions.assumeTrue(Files.exists(env), "config/.env not available");
        Properties properties = new Properties();
        try (var reader = Files.newBufferedReader(env)) {
            properties.load(reader);
        }
        String password = properties.getProperty("REDIS_PASSWORD", "");
        String username = properties.getProperty("REDIS_USERNAME", "");
        RedisStandaloneConfiguration config = new RedisStandaloneConfiguration(
                properties.getProperty("REDIS_HOST", "192.168.160.128"),
                Integer.parseInt(properties.getProperty("REDIS_PORT", "6379")));
        if (!username.isBlank()) {
            config.setUsername(username);
        }
        if (!password.isBlank()) {
            config.setPassword(RedisPassword.of(password));
        }
        factory = new LettuceConnectionFactory(config);
        factory.afterPropertiesSet();
        redis = new StringRedisTemplate(factory);
        redis.afterPropertiesSet();
        try {
            Assumptions.assumeTrue("PONG".equalsIgnoreCase(
                    factory.getConnection().ping()), "Redis is unavailable");
        } catch (RedisConnectionFailureException e) {
            Assumptions.assumeTrue(false, "Redis authentication or connectivity unavailable");
        }
        namespace = "qilinmall:test:seckill:" + UUID.randomUUID();
    }

    @AfterAll
    static void cleanUp() {
        try {
            if (redis != null && namespace != null) {
                var keys = redis.keys(namespace + "*");
                if (keys != null && !keys.isEmpty()) {
                    redis.delete(keys);
                }
            }
        } catch (Exception ignored) {
            // An unavailable external Redis must not mask the test result.
        }
        if (factory != null) {
            factory.destroy();
        }
    }

    @Test
    void luaNeverOversellsOrAllowsDuplicateUserPurchase() throws Exception {
        String stockKey = namespace + ":stock";
        String usersKey = namespace + ":users";
        redis.opsForValue().set(stockKey, "10");
        ExecutorService pool = Executors.newFixedThreadPool(20);
        List<Callable<Long>> calls = new ArrayList<>();
        for (int i = 0; i < 40; i++) {
            int user = i;
            calls.add(() -> redis.execute(new DefaultRedisScript<>(SeckillService.RESERVE_LUA, Long.class),
                    List.of(stockKey, usersKey + ":" + user), "300", "1"));
        }
        List<Future<Long>> results = pool.invokeAll(calls);
        pool.shutdown();
        long success = results.stream().filter(future -> {
            try {
                Long value = future.get();
                return value != null && value >= 0;
            } catch (Exception e) {
                return false;
            }
        }).count();
        assertEquals(10, success);
        assertEquals("0", redis.opsForValue().get(stockKey));

        redis.opsForValue().set(stockKey, "10");
        redis.delete(usersKey + ":same");
        ExecutorService limitPool = Executors.newFixedThreadPool(5);
        List<Callable<Long>> limitCalls = new ArrayList<>();
        for (int i = 0; i < 5; i++) {
            limitCalls.add(() -> redis.execute(new DefaultRedisScript<>(SeckillService.RESERVE_LUA, Long.class),
                    List.of(stockKey, usersKey + ":same"), "300", "1"));
        }
        long allowed = limitPool.invokeAll(limitCalls).stream().filter(future -> {
            try {
                Long value = future.get();
                return value != null && value >= 0;
            } catch (Exception e) {
                return false;
            }
        }).count();
        limitPool.shutdown();
        assertEquals(1, allowed);
    }
}
