package com.qilin.common.utils;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Map;
import java.util.TreeMap;

/**
 * 支付签名工具（支付中心和订单服务共用）
 *
 * 为什么支付回调一定要验签？
 * 回调地址是公开的 URL，任何人拿到都能给你的服务器发请求。
 * 如果不验签，攻击者发一个"订单 XXX 支付成功"的假请求，你就把货发出去了。
 *
 * 做法：双方约定一个密钥（appSecret），按固定规则把参数拼起来算 HMAC-SHA256；
 * 对方收到后用自己的密钥再算一遍，对不上就是伪造的。
 */
public class PaySignUtil {

    /**
     * 生成签名
     *
     * 规则：参数按 key 升序排列，拼成 k1=v1&k2=v2（跳过空值和 sign 本身），
     * 用 HMAC-SHA256 算出十六进制字符串（小写）。
     *
     * @param params 业务参数
     * @param secret 商户密钥
     * @return 签名
     */
    public static String sign(Map<String, String> params, String secret) {
        // TreeMap 会自动按 key 排序，保证双方拼出来的串完全一致
        TreeMap<String, String> sorted = new TreeMap<>(params);
        StringBuilder sb = new StringBuilder();
        for (Map.Entry<String, String> entry : sorted.entrySet()) {
            String key = entry.getKey();
            String value = entry.getValue();
            if ("sign".equals(key) || value == null || value.isEmpty()) {
                continue;
            }
            if (sb.length() > 0) {
                sb.append('&');
            }
            sb.append(key).append('=').append(value);
        }
        return hmacSha256(sb.toString(), secret);
    }

    /**
     * 校验签名
     *
     * 用 MessageDigest.isEqual 而不是 String.equals：
     * equals 一旦发现第一个不同字符就返回，攻击者能通过响应时间猜出签名（时序攻击）。
     */
    public static boolean verify(Map<String, String> params, String secret, String sign) {
        if (sign == null || sign.isEmpty()) {
            return false;
        }
        String expected = sign(params, secret);
        return MessageDigest.isEqual(
                expected.getBytes(StandardCharsets.UTF_8), sign.getBytes(StandardCharsets.UTF_8));
    }

    private static String hmacSha256(String data, String secret) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            byte[] bytes = mac.doFinal(data.getBytes(StandardCharsets.UTF_8));
            StringBuilder sb = new StringBuilder(bytes.length * 2);
            for (byte b : bytes) {
                String hex = Integer.toHexString(b & 0xFF);
                if (hex.length() == 1) {
                    sb.append('0');
                }
                sb.append(hex);
            }
            return sb.toString();
        } catch (Exception e) {
            throw new IllegalStateException("签名计算失败", e);
        }
    }
}
