package com.qilin.coupon.service;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class CouponCalculatorTest {

    @Test
    void calculatesFullReductionAndDiscountWithoutExceedingOrderAmount() {
        assertEquals(new BigDecimal("50.00"), CouponCalculator.discount(
                "FULL_REDUCTION", new BigDecimal("300"), new BigDecimal("50"), null,
                new BigDecimal("320.00")));
        assertEquals(new BigDecimal("72.00"), CouponCalculator.discount(
                "DISCOUNT", new BigDecimal("100"), null, new BigDecimal("80"),
                new BigDecimal("360.00")));
        assertEquals(new BigDecimal("20.00"), CouponCalculator.discount(
                "FULL_REDUCTION", BigDecimal.ZERO, new BigDecimal("50"), null,
                new BigDecimal("20.00")));
        assertThrows(IllegalArgumentException.class, () -> CouponCalculator.discount(
                "FULL_REDUCTION", new BigDecimal("300"), new BigDecimal("50"), null,
                new BigDecimal("299.99")));
    }
}
