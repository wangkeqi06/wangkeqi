package com.qilin.payment.task;

import com.qilin.payment.service.PaymentService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.util.List;

@Slf4j
@Component
public class PaymentReconcileTask {

    private final JdbcTemplate jdbc;
    private final PaymentService paymentService;

    public PaymentReconcileTask(JdbcTemplate jdbc, PaymentService paymentService) {
        this.jdbc = jdbc;
        this.paymentService = paymentService;
    }

    @Scheduled(fixedDelay = 120_000)
    public void reconcileAlipayPayments() {
        List<String> payNos = jdbc.queryForList("""
                SELECT pay_no FROM payment_order
                WHERE channel='ALIPAY' AND status=0 AND create_time<DATE_SUB(NOW(), INTERVAL 1 MINUTE)
                ORDER BY id LIMIT 20
                """, String.class);
        for (String payNo : payNos) {
            try {
                paymentService.queryRemote(payNo);
            } catch (Exception e) {
                log.warn("支付宝主动对账失败 payNo={}", payNo);
            }
        }
    }
}
