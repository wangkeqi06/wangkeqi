package com.qilin.common.utils;


import java.io.PrintWriter;
import java.net.InetAddress;
import java.net.UnknownHostException;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.regex.Pattern;

import com.alibaba.fastjson2.JSON;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

/**
 * 通用工具类：取 IP、MD5、随机数、往 response 里写 JSON
 *
 * 全是 static 方法，不需要 new，也不需要注入，谁都能调。
 */
public class CommonUtil {

    private static final Pattern MAIL_PATTERN = Pattern.compile(
            "^[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}$");

    /**
     * 随机数生成器
     *
     * 用 SecureRandom 而不是 Random：java.util.Random 的种子可以预测，
     * 用它生成验证码等于把验证码告诉了别人。SecureRandom 是密码学安全的。
     */
    private static final SecureRandom RANDOM = new SecureRandom();

    /**
     * 获取真实客户端 IP
     *
     * 为什么要看这么多请求头？因为请求可能经过 Nginx/负载均衡/代理，
     * 此时 request.getRemoteAddr() 拿到的是代理的 IP，不是用户的 IP。
     * 代理会把真实 IP 放进 x-forwarded-for 之类的头里。
     *
     * @param request 请求
     * @return 客户端 IP，取不到时返回空串
     */
    public static String getIpAddr(HttpServletRequest request) {
        String ipAddress = null;
        try {
            ipAddress = request.getHeader("x-forwarded-for");
            if (ipAddress == null || ipAddress.length() == 0 || "unknown".equalsIgnoreCase(ipAddress)) {
                ipAddress = request.getHeader("Proxy-Client-IP");
            }
            if (ipAddress == null || ipAddress.length() == 0 || "unknown".equalsIgnoreCase(ipAddress)) {
                ipAddress = request.getHeader("WL-Proxy-Client-IP");
            }
            if (ipAddress == null || ipAddress.length() == 0 || "unknown".equalsIgnoreCase(ipAddress)) {
                ipAddress = request.getRemoteAddr();
                if ("127.0.0.1".equals(ipAddress) || "0:0:0:0:0:0:0:1".equals(ipAddress)) {
                    // 本机访问时取网卡地址，方便在本机调试时区分不同请求
                    try {
                        InetAddress inet = InetAddress.getLocalHost();
                        ipAddress = inet.getHostAddress();
                    } catch (UnknownHostException e) {
                        // 取不到就算了，保留 127.0.0.1
                    }
                }
            }
            // 经过多级代理时 x-forwarded-for 是 "客户端IP,代理1,代理2"，第一个才是真实 IP
            if (ipAddress != null && ipAddress.length() > 15 && ipAddress.indexOf(",") > 0) {
                ipAddress = ipAddress.substring(0, ipAddress.indexOf(","));
            }
        } catch (Exception e) {
            ipAddress = "";
        }
        return ipAddress;
    }


    /**
     * 计算字符串的 MD5（32 位十六进制，大写）
     *
     * 注意：MD5 已经不安全了（能被暴力破解），这里只用来给缓存 key 做"定长化"，
     * 不能用来存密码。密码使用 BCrypt（见 user 服务 PasswordHasher）。
     *
     * @param data 原文
     * @return 32 位大写十六进制，失败返回 null
     */
    public static String MD5(String data) {
        try {
            MessageDigest md = MessageDigest.getInstance("MD5");
            byte[] array = md.digest(data.getBytes("UTF-8"));
            StringBuilder sb = new StringBuilder();
            for (byte item : array) {
                // item & 0xFF 把 byte 转成 0~255 的无符号数，|0x100 再截取后两位，等价于补零
                sb.append(Integer.toHexString((item & 0xFF) | 0x100), 1, 3);
            }
            return sb.toString().toUpperCase();
        } catch (Exception exception) {
            return null;
        }
    }


    /**
     * 生成指定位数的纯数字验证码
     *
     * @param length 位数（比如 6）
     * @return 例如 "483920"
     */
    public static String getRandomCode(int length) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < length; i++) {
            // nextInt(10) 返回 0~9，正好是数字字符
            sb.append(RANDOM.nextInt(10));
        }
        return sb.toString();
    }

    /**
     * 校验常用邮箱地址格式。
     *
     * 本地部分允许点号和加号，因此 first.last+shop@example.com
     * 这类常见地址也能正常注册。
     */
    public static boolean isValidMail(String mail) {
        return mail != null && MAIL_PATTERN.matcher(mail).matches();
    }

    private static final String ALL_CHAR_NUM = "0123456789ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz";

    /**
     * 生成指定长度的随机字符串（数字+大小写字母），用来做密码盐
     *
     * @param length 长度
     * @return 随机串
     */
    public static String getStrNumRandom(int length) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < length; i++) {
            sb.append(ALL_CHAR_NUM.charAt(RANDOM.nextInt(ALL_CHAR_NUM.length())));
        }
        return sb.toString();
    }


    /**
     * 设备标识：IP + User-Agent 拼起来做 MD5
     *
     * 用来做图形验证码的 key：同一台设备（同 IP 同浏览器）共用一个 key，
     * 不会出现两个人同时注册、验证码互相覆盖的问题。
     *
     * @param request 请求
     * @return 32 位 MD5
     */
    public static String getDeviceInfo(HttpServletRequest request) {
        String ipAddr = getIpAddr(request);
        String ua = request.getHeader("User-Agent");
        return MD5(ipAddr + ua);
    }


    /**
     * 往响应里直接写 JSON 字符串
     *
     * 拦截器里拦截未登录请求时用：拦截器不是 Controller，不能直接 return 对象，
     * 只能自己往 HttpServletResponse 的输出流里写。
     *
     * @param response 响应
     * @param obj      要序列化的对象（一般是 JsonData）
     */
    public static void sendJsonMessage(HttpServletResponse response, Object obj) {
        response.setContentType("application/json; charset=utf-8");
        try (PrintWriter writer = response.getWriter()) {
            writer.print(JSON.toJSONString(obj));
            response.flushBuffer();
        } catch (Exception e) {
            e.printStackTrace();
        }
    }

}
