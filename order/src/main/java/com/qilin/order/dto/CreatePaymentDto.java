package com.qilin.order.dto;

import lombok.Data;

import java.math.BigDecimal;

/**
 * 调用支付中心"创建支付单"的入参
 *
 * 为什么 order 不直接复用 payment 模块的 DTO？
 * 因为微服务之间只共享"接口契约"，不共享代码。如果 order 依赖 payment 的 jar，
 * 就变成了编译期强耦合——payment 改个字段，order 必须重新编译。
 * 所以调用方自己定义一份 DTO，靠 JSON 字段名对齐。
 */
@Data
public class CreatePaymentDto {

    /** 业务订单号 */
    private String orderNo;
    /** 应付金额 */
    private BigDecimal amount;
    /** 收银台标题 */
    private String subject;
    /** 付款人 */
    private Long userId;
    /** 支付成功后回调的地址 */
    private String notifyUrl;
    /** 支付渠道：MOCK（模拟）/ ALIPAY（支付宝），不传用支付中心的默认值 */
    private String channel;
}
