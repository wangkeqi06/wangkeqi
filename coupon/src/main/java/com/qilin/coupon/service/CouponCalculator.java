package com.qilin.coupon.service;

import java.math.BigDecimal;
import java.math.RoundingMode;

public final class CouponCalculator {

    private CouponCalculator() {
    }

    public static BigDecimal discount(String type,
                                      BigDecimal threshold,
                                      BigDecimal discountAmount,
                                      BigDecimal discountRate,
                                      BigDecimal orderAmount) {
        BigDecimal amount = orderAmount == null ? BigDecimal.ZERO : orderAmount;
        BigDecimal minimum = threshold == null ? BigDecimal.ZERO : threshold;
        if (amount.compareTo(minimum) < 0) {
            throw new IllegalArgumentException("订单金额未达到优惠券使用门槛");
        }
        BigDecimal discount;
        if ("DISCOUNT".equalsIgnoreCase(type)) {
            BigDecimal rate = discountRate == null ? BigDecimal.ZERO : discountRate;
            if (rate.compareTo(BigDecimal.ZERO) <= 0 || rate.compareTo(BigDecimal.valueOf(100)) >= 0) {
                throw new IllegalArgumentException("折扣券配置不正确");
            }
            discount = amount.multiply(BigDecimal.valueOf(100).subtract(rate))
                    .divide(BigDecimal.valueOf(100), 2, RoundingMode.HALF_UP);
        } else {
            discount = discountAmount == null ? BigDecimal.ZERO : discountAmount;
        }
        if (discount.compareTo(BigDecimal.ZERO) < 0) {
            throw new IllegalArgumentException("优惠金额不能为负数");
        }
        return discount.min(amount).setScale(2, RoundingMode.HALF_UP);
    }
}
