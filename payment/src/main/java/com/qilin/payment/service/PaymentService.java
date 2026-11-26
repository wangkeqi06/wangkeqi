package com.qilin.payment.service;

import com.qilin.payment.dto.CreatePaymentRequest;
import com.qilin.payment.entity.PaymentOrder;

import java.math.BigDecimal;
import java.util.Map;

public interface PaymentService {

    PaymentOrder create(CreatePaymentRequest request);

    String buildPayUrl(PaymentOrder order);

    PaymentOrder getByPayNo(String payNo);

    PaymentOrder getByOrderNo(String orderNo);

    PaymentOrder pay(String payNo);

    boolean close(String payNo);

    boolean notifyOrder(PaymentOrder order);

    Map<String, String> buildNotifyParams(PaymentOrder order);

    String checkoutHtml(PaymentOrder order);

    PaymentOrder confirmAlipay(String payNo, String thirdTradeNo, BigDecimal paidAmount);

    Map<String, Object> queryRemote(String payNo);

    Map<String, Object> refund(String payNo, BigDecimal amount, String refundNo);
}
