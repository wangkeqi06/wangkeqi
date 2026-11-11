package com.qilin;

import com.qilin.common.utils.CommonUtil;
import com.qilin.common.utils.JWTUtil;
import com.qilin.common.vo.LoginUser;
import io.jsonwebtoken.Claims;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * common 模块的单元测试（JUnit 5）
 *
 * 为什么要写测试？因为"能编译"不等于"逻辑对"。
 * 这里测的都是纯函数（不连数据库、不连 Redis），跑起来只要几毫秒：
 *   mvn -pl common test
 *
 * 注意：老版本这个文件是 Maven 脚手架生成的 JUnit 3 写法（extends TestCase），
 * 而项目只有 JUnit 5 的依赖，导致 mvn test/package 直接编译失败。已改成 JUnit 5。
 */
class AppTest {

    @BeforeEach
    void configureJwtForTests() {
        JWTUtil.configure(
                "test-only-jwt-secret-with-at-least-32-characters",
                60_000,
                "qilin"
        );
    }

    @Test
    @DisplayName("随机验证码：位数要对得上")
    void testRandomCodeLength() {
        assertEquals(6, CommonUtil.getRandomCode(6).length());
        assertEquals(4, CommonUtil.getRandomCode(4).length());
        // 必须全是数字
        assertTrue(CommonUtil.getRandomCode(8).matches("\\d{8}"));
    }

    @Test
    @DisplayName("JWT：签发之后能原样解析回来")
    void testJwtRoundTrip() {
        LoginUser user = new LoginUser();
        user.setId(1L);
        user.setName("张三");
        user.setMail("test@shop.com");

        String token = JWTUtil.geneJsonWebToken(user);
        assertNotNull(token);
        assertTrue(token.startsWith("qilin"));

        Claims claims = JWTUtil.checkJWT(token);
        assertNotNull(claims);
        // JSON 里的数字会被解析成 Integer，get(..., Long.class) 会自动转换
        assertEquals(1L, claims.get("id", Long.class));
        assertEquals("张三", claims.get("name", String.class));
    }

    @Test
    @DisplayName("JWT：乱写的 token 必须解析失败")
    void testJwtInvalid() {
        assertNull(JWTUtil.checkJWT("qilin这是一个假的token"));
        // 篡改 payload 后签名对不上，也必须失败
        assertNull(JWTUtil.checkJWT("qilineyJhbGciOiJIUzI1NiJ9.eyJpZCI6OTk5fQ.fake"));
    }

    @Test
    @DisplayName("MD5：固定输入必须是固定输出")
    void testMd5() {
        // 同一个字符串算两次结果必须一样，否则缓存 key 会飘
        assertEquals(CommonUtil.MD5("127.0.0.1Chrome"), CommonUtil.MD5("127.0.0.1Chrome"));
        assertEquals(32, CommonUtil.MD5("abc").length());
    }

    @Test
    @DisplayName("mail validation accepts common aliases and rejects malformed addresses")
    void testMailValidation() {
        assertTrue(CommonUtil.isValidMail("first.last+shop@example.com"));
        assertTrue(CommonUtil.isValidMail("smoke20261029152202@shop.com"));
        assertFalse(CommonUtil.isValidMail("not-an-email"));
        assertFalse(CommonUtil.isValidMail("user@localhost"));
    }

}
