package com.qilin.order.dto;

import lombok.Data;

import java.math.BigDecimal;

@Data
public class SeckillOrderDto {
    private Long userId;
    private String requestId;
    private Long activityId;
    private Long addressId;
    private Long productId;
    private Long skuId;
    private Integer num;
    private BigDecimal seckillPrice;
}
