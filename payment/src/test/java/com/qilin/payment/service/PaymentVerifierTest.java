package com.qilin.payment.service;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PaymentVerifierTest {

    @Test
    void validatesCallbackAmountAndRefundBoundaries() {
        assertTrue(PaymentVerifier.amountMatches(new BigDecimal("99.90"), "99.900"));
        assertFalse(PaymentVerifier.amountMatches(new BigDecimal("99.90"), "0.01"));
        assertFalse(PaymentVerifier.amountMatches(new BigDecimal("99.90"), "not-a-number"));
        assertTrue(PaymentVerifier.refundAllowed(new BigDecimal("100.00"), new BigDecimal("100")));
        assertFalse(PaymentVerifier.refundAllowed(new BigDecimal("100.00"), new BigDecimal("100.01")));
        assertTrue(PaymentVerifier.cumulativeRefundAllowed(
                new BigDecimal("100.00"), new BigDecimal("70.00"), new BigDecimal("30.00")));
        assertFalse(PaymentVerifier.cumulativeRefundAllowed(
                new BigDecimal("100.00"), new BigDecimal("70.00"), new BigDecimal("30.01")));
    }
}
