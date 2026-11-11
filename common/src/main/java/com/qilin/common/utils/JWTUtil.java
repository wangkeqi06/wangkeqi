package com.qilin.common.utils;

import com.qilin.common.vo.LoginUser;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jws;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import jakarta.servlet.http.HttpServletRequest;
import lombok.extern.slf4j.Slf4j;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.util.Date;

/**
 * JWT 工具类
 *
 * JWT = 三段用点连接的字符串：header.payload.signature
 *   header    : 算法是什么（这里 HS256）
 *   payload   : 明文存放的业务数据（用户id、昵称…），不要放密码
 *   signature : 用密钥对前两段做的签名，防止别人改 payload
 *
 * 所以 JWT 是"签名的、可读的"，不是"加密的"：任何人拿到都能看到里面写了什么，
 * 只是改不了（改了签名就对不上）。这也是为什么不能把密码放进去。
 *
 * 服务端不需要存 session，验证时用同一个密钥重算签名即可 —— 这就是"无状态登录"。
 *
 * 密钥和有效期不再是写死的常量，而是由 {@link com.qilin.common.config.JwtConfig}
 * 在启动时从 application.yml 里读进来（见 configure 方法）。
 */
@Slf4j
public class JWTUtil {

    /**
     * token 过期时间，默认 7 天（可被配置覆盖）
     */
    private static volatile long expireMillis = 1000L * 60 * 60 * 24 * 7;

    /** 签名密钥，启动时由 JwtConfig 注入。 */
    private static volatile String secret;

    /**
     * 令牌前缀，方便肉眼识别这是本项目的 token
     */
    private static volatile String tokenPrefix = "qilin";

    /**
     * subject（主题），JWT 的标准字段之一
     */
    private static final String SUBJECT = "qilin";

    /**
     * 启动时由 JwtConfig 调用，把 yml 里的配置写进来
     *
     * @param jwtSecret    密钥
     * @param expireMs     有效期（毫秒）
     * @param prefix       token 前缀
     */
    public static void configure(String jwtSecret, long expireMs, String prefix) {
        if (jwtSecret == null || jwtSecret.length() < 32) {
            throw new IllegalStateException("JWT_SECRET must contain at least 32 characters");
        }
        secret = jwtSecret;
        if (expireMs > 0) {
            expireMillis = expireMs;
        }
        if (prefix != null && !prefix.isEmpty()) {
            tokenPrefix = prefix;
        }
    }

    public static long getExpireMillis() {
        return expireMillis;
    }

    /**
     * 去掉 token 前缀（给需要"原始 token"的地方用，比如登出时算黑名单 key）
     */
    public static String stripPrefix(String token) {
        if (token == null) {
            return null;
        }
        return token.startsWith(tokenPrefix) ? token.substring(tokenPrefix.length()) : token;
    }

    private static SecretKey key() {
        if (secret == null) {
            throw new IllegalStateException("JWT is not configured");
        }
        return Keys.hmacShaKeyFor(secret.getBytes(StandardCharsets.UTF_8));
    }

    /**
     * 根据用户信息生成令牌
     *
     * @param loginUser 登录用户
     * @return 带前缀的 token
     */
    public static String geneJsonWebToken(LoginUser loginUser) {
        if (loginUser == null) {
            throw new NullPointerException("loginUser对象为空");
        }

        String token = Jwts.builder()
                .setSubject(SUBJECT)
                // payload 里放的是"够用就好"的字段：后续接口从 token 里取 id 查库
                .claim("head_img", loginUser.getHeadImg())
                .claim("id", loginUser.getId())
                .claim("name", loginUser.getName())
                .claim("mail", loginUser.getMail())
                .claim("role", loginUser.getRole() == null ? 0 : loginUser.getRole())
                .setIssuedAt(new Date())                                   // 签发时间
                .setExpiration(new Date(System.currentTimeMillis() + expireMillis))  // 过期时间
                .signWith(key())                                           // 用密钥签名
                .compact();

        return tokenPrefix + token;
    }

    /**
     * 生成令牌（带设备信息）
     *
     * 把 IP+UA 也签进 token，解析时可以对比，用来发现"token 被别人拿到别的机器上用"。
     * 注意：设备信息会变（比如手机从 4G 切到 WiFi），严格要求一致会误伤，所以这里只记录不强制校验。
     *
     * @param loginUser 登录用户
     * @param request   当前请求
     * @return token
     */
    public static String geneJsonWebToken(LoginUser loginUser, HttpServletRequest request) {
        if (loginUser == null) {
            throw new NullPointerException("loginUser对象为空");
        }

        String token = Jwts.builder()
                .setSubject(SUBJECT)
                .claim("head_img", loginUser.getHeadImg())
                .claim("id", loginUser.getId())
                .claim("name", loginUser.getName())
                .claim("mail", loginUser.getMail())
                .claim("role", loginUser.getRole() == null ? 0 : loginUser.getRole())
                .claim("deviceInfo", CommonUtil.getDeviceInfo(request))
                .setIssuedAt(new Date())
                .setExpiration(new Date(System.currentTimeMillis() + expireMillis))
                .signWith(key())
                .compact();

        return tokenPrefix + token;
    }

    /**
     * 校验并解析 token
     *
     * @param token 前端传来的 token（可能带前缀）
     * @return 解析成功返回 payload，失败（过期/篡改/格式错）返回 null
     */
    public static Claims checkJWT(String token) {
        if (token == null || token.isEmpty()) {
            return null;
        }
        try {
            Jws<Claims> claimsJws = Jwts.parser()
                    .verifyWith(key())          // 用同一个密钥验签
                    .build()
                    .parseSignedClaims(stripPrefix(token));

            return claimsJws.getPayload();
        } catch (Exception e) {
            // token 过期、被改过、不是我们签发的，都会走到这里
            log.info("jwt token 解析失败: {}", e.getMessage());
            return null;
        }
    }

    /**
     * token 还剩多少秒过期（用来设置黑名单的过期时间）
     *
     * @return 剩余秒数；解析失败返回 0
     */
    public static long remainSeconds(String token) {
        Claims claims = checkJWT(token);
        if (claims == null || claims.getExpiration() == null) {
            return 0;
        }
        long remain = (claims.getExpiration().getTime() - System.currentTimeMillis()) / 1000;
        return Math.max(remain, 0);
    }

}
