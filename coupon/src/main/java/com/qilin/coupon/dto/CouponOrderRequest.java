package com.qilin.coupon.dto;

import lombok.Data;

import java.math.BigDecimal;
import java.util.List;

@Data
public class CouponOrderRequest {
    private Long userId;
    private Long couponRecordId;
    private String orderNo;
    private BigDecimal orderAmount;
    private List<Long> productIds;
    private List<Long> categoryIds;
}
