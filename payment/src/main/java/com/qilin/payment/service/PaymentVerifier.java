package com.qilin.payment.service;

import java.math.BigDecimal;
import java.math.RoundingMode;

public final class PaymentVerifier {

    private PaymentVerifier() {
    }

    public static boolean amountMatches(BigDecimal expected, String actual) {
        if (expected == null || actual == null) {
            return false;
        }
        try {
            return expected.setScale(2, RoundingMode.HALF_UP)
                    .compareTo(new BigDecimal(actual).setScale(2, RoundingMode.HALF_UP)) == 0;
        } catch (NumberFormatException e) {
            return false;
        }
    }

    public static boolean refundAllowed(BigDecimal paid, BigDecimal refund) {
        if (paid == null || refund == null
                || paid.compareTo(BigDecimal.ZERO) <= 0
                || refund.compareTo(BigDecimal.ZERO) <= 0) {
            return false;
        }
        return refund.setScale(2, RoundingMode.HALF_UP)
                .compareTo(paid.setScale(2, RoundingMode.HALF_UP)) <= 0;
    }

    public static boolean cumulativeRefundAllowed(BigDecimal paid, BigDecimal alreadyRefunded,
                                                   BigDecimal refund) {
        if (paid == null || alreadyRefunded == null || refund == null
                || paid.compareTo(BigDecimal.ZERO) <= 0
                || alreadyRefunded.compareTo(BigDecimal.ZERO) < 0
                || refund.compareTo(BigDecimal.ZERO) <= 0) {
            return false;
        }
        return alreadyRefunded.setScale(2, RoundingMode.HALF_UP)
                .add(refund.setScale(2, RoundingMode.HALF_UP))
                .compareTo(paid.setScale(2, RoundingMode.HALF_UP)) <= 0;
    }
}
