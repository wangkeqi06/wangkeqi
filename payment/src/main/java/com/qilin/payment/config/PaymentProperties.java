package com.qilin.payment.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.context.annotation.Configuration;

/**
 * 支付中心配置
 *
 * 真实项目里 appId / secret 是支付平台分配给你的商户号与密钥，
 * 必须放配置/密钥管理里，绝不能写死在代码或提交到仓库。
 */
@Data
@Configuration
@ConfigurationProperties(prefix = "qilin.payment")
public class PaymentProperties {

    /** 商户号 */
    private String appId = "qilin-shop";

    /** 商户密钥（用于订单服务之间的回调签名） */
    private String secret;

    /** 默认支付渠道：MOCK（模拟）或 ALIPAY（支付宝） */
    private String channel = "MOCK";
    private boolean mockEnabled = true;

    /** 收银台前缀地址（前端 SPA，由网关托管；实际链接是 {cashierUrl}/payment/{orderNo}） */
    private String cashierUrl = "http://192.168.160.128:8080";

    /** 回调失败后最多重试几次 */
    private int notifyMaxRetry = 5;

    private String alipayAppId;
    private String alipayGateway = "https://openapi-sandbox.dl.alipaydev.com/gateway.do";
    private String alipayPrivateKey;
    private String alipayPublicKey;
    private String alipayNotifyUrl;
    private String alipayReturnUrl;
    private String alipaySellerId;
}
