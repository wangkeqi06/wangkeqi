package com.qilin.common.utils;

import io.jsonwebtoken.Claims;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

import java.util.Date;
import java.util.concurrent.TimeUnit;

/**
 * 令牌存储（用来实现"登出"）
 *
 * 为什么需要它？
 * JWT 是"无状态"的：服务端不存 session，只要签名对、没过期，token 就一直有效。
 * 这带来一个副作用——**用户点"退出登录"后，那个 token 在过期前依然能用**。
 *
 * 解决办法：维护一份"黑名单"。用户登出时把这个 token 记进 Redis，
 * 拦截器每次校验 token 时先查黑名单，命中就当作未登录。
 * 黑名单的过期时间 = token 的剩余有效期（token 自然过期后，黑名单就没必要留着了）。
 *
 * 这里用 static 方法是为了让 LoginInterceptor（不是 Spring Bean，是 new 出来的）
 * 也能直接调用；真正的 StringRedisTemplate 由 Spring 构造本类时塞进静态字段。
 */
@Slf4j
@Component
public class TokenStore {

    /** 黑名单 key 前缀 */
    private static final String BLACKLIST_PREFIX = "auth:blacklist:";
    /** 用户级撤销时间点：早于该时间签发的 token 一律失效 */
    private static final String USER_VALID_AFTER_PREFIX = "auth:user-valid-after:";

    /** Spring 容器启动时会调用构造器，把模板保存到静态字段 */
    private static StringRedisTemplate redis;

    public TokenStore(StringRedisTemplate stringRedisTemplate) {
        TokenStore.redis = stringRedisTemplate;
    }

    /**
     * 把 token 拉黑
     *
     * @param token       原始 token（带不带前缀都行，内部会归一化）
     * @param remainSecs  还要拉黑多少秒（一般传 token 的剩余有效期）
     */
    public static void blacklist(String token, long remainSecs) {
        if (redis == null || token == null || token.isEmpty()) {
            return;
        }
        if (remainSecs <= 0) {
            // token 本来就过期了，不用记
            return;
        }
        String key = BLACKLIST_PREFIX + CommonUtil.MD5(JWTUtil.stripPrefix(token));
        redis.opsForValue().set(key, "1", remainSecs, TimeUnit.SECONDS);
        log.info("token 已加入黑名单，剩余 {} 秒", remainSecs);
    }

    /**
     * 撤销用户当前及此前签发的全部 token。
     *
     * 不直接把用户 ID 永久拉黑，而是记录“此时间之前签发的 token 失效”。
     * 因此管理员停用用户、重置密码或注销账号后，旧会话立即失效；重新启用后
     * 用户重新登录得到的新 token 又不会被误伤。
     */
    public static void revokeUserTokens(Long userId) {
        if (redis == null || userId == null) {
            return;
        }
        long ttlSeconds = Math.max(1, JWTUtil.getExpireMillis() / 1000 + 60);
        long validAfter = System.currentTimeMillis() / 1000;
        redis.opsForValue().set(
                USER_VALID_AFTER_PREFIX + userId,
                String.valueOf(validAfter),
                ttlSeconds,
                TimeUnit.SECONDS);
        log.info("用户 {} 的历史 token 已撤销，validAfter={}", userId, validAfter);
    }

    /**
     * 这个 token 是否已经被登出
     */
    public static boolean isBlacklisted(String token) {
        if (redis == null || token == null || token.isEmpty()) {
            return false;
        }
        String key = BLACKLIST_PREFIX + CommonUtil.MD5(JWTUtil.stripPrefix(token));
        if (Boolean.TRUE.equals(redis.hasKey(key))) {
            return true;
        }

        Claims claims = JWTUtil.checkJWT(token);
        if (claims == null || claims.get("id") == null) {
            return false;
        }
        Long userId;
        try {
            userId = claims.get("id", Long.class);
        } catch (Exception e) {
            return false;
        }
        String validAfter = redis.opsForValue().get(USER_VALID_AFTER_PREFIX + userId);
        if (validAfter == null) {
            return false;
        }
        Date issuedAt = claims.getIssuedAt();
        try {
            return isIssuedBefore(issuedAt, validAfter);
        } catch (NumberFormatException e) {
            log.warn("用户 {} 的 token 撤销时间格式错误", userId);
            return false;
        }
    }

    static boolean isIssuedBefore(Date issuedAt, String validAfterSeconds) {
        return issuedAt != null
                && issuedAt.getTime() / 1000 < Long.parseLong(validAfterSeconds);
    }
}
