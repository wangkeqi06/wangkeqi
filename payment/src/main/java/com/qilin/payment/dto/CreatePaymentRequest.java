package com.qilin.payment.dto;

import lombok.Data;

import java.math.BigDecimal;

/**
 * 创建支付单的请求（由订单服务调用）
 */
@Data
public class CreatePaymentRequest {

    /** 业务订单号 */
    private String orderNo;
    /** 应付金额（以订单服务算出来的为准） */
    private BigDecimal amount;
    /** 收银台显示的商品标题 */
    private String subject;
    /** 付款人 */
    private Long userId;
    /** 支付成功后回调哪个地址 */
    private String notifyUrl;
    /** 基础版本固定为 MOCK */
    private String channel;
}
