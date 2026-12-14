package com.qilin.common.utils;

import io.jsonwebtoken.Claims;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

import java.util.Date;
import java.util.List;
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
        // token 本来就过期了（remainSecs<=0）也不用记
        if (redis == null || token == null || token.isEmpty() || remainSecs <= 0) {
            return;
        }
        redis.opsForValue().set(blacklistKey(token), "1", remainSecs, TimeUnit.SECONDS);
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
     * 这个 token 是否已经被登出（没有已解析的 claims 时，本方法内部会解析一次）。
     */
    public static boolean isBlacklisted(String token) {
        return isBlacklisted(token, null);
    }

    /**
     * 这个 token 是否已经被登出，复用调用方**已经解析过**的 claims。
     *
     * <p>为什么加这个重载：拦截器为了拿 userId / role 本来就要验签解析一次，
     * 这里再解析一次等于每个请求多做一次 HMAC-SHA 验签。把 claims 传进来即可省掉。
     *
     * <p>同时把「黑名单 key」和「用户级撤销时间」合并成一次 {@code MGET}：
     * 原来是 {@code hasKey} + {@code get} 两次往返，现在一次。
     */
    public static boolean isBlacklisted(String token, Claims parsedClaims) {
        if (redis == null || token == null || token.isEmpty()) {
            return false;
        }
        Claims claims = parsedClaims != null ? parsedClaims : JWTUtil.checkJWT(token);
        Long userId = claimsId(claims);
        String blacklistKey = blacklistKey(token);
        if (userId == null) {
            // token 本身解析不出来（过期/被改）：只需要判黑名单，不需要查用户级撤销
            return Boolean.TRUE.equals(redis.hasKey(blacklistKey));
        }
        List<String> values = redis.opsForValue()
                .multiGet(List.of(blacklistKey, USER_VALID_AFTER_PREFIX + userId));
        if (values == null || values.isEmpty()) {
            return false;
        }
        if ("1".equals(values.get(0))) {
            return true;
        }
        String validAfter = values.size() > 1 ? values.get(1) : null;
        if (validAfter == null) {
            return false;
        }
        try {
            return isIssuedBefore(claims == null ? null : claims.getIssuedAt(), validAfter);
        } catch (NumberFormatException e) {
            log.warn("用户 {} 的 token 撤销时间格式错误", userId);
            return false;
        }
    }

    private static Long claimsId(Claims claims) {
        if (claims == null || claims.get("id") == null) {
            return null;
        }
        try {
            return claims.get("id", Long.class);
        } catch (Exception e) {
            return null;
        }
    }

    static boolean isIssuedBefore(Date issuedAt, String validAfterSeconds) {
        return issuedAt != null
                && issuedAt.getTime() / 1000 < Long.parseLong(validAfterSeconds);
    }

    /** 黑名单 key：同一 token 带不带前缀都落到同一个 key 上 */
    private static String blacklistKey(String token) {
        return BLACKLIST_PREFIX + CommonUtil.MD5(JWTUtil.stripPrefix(token));
    }
}
