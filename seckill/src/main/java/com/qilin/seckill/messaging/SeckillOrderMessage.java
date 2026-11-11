package com.qilin.seckill.messaging;

import lombok.Data;

import java.io.Serializable;
import java.math.BigDecimal;

@Data
public class SeckillOrderMessage implements Serializable {
    private String requestId;
    private String reservationToken;
    private Long activityId;
    private Long userId;
    private Long addressId;
    private Long productId;
    private Long skuId;
    private Integer num;
    private BigDecimal price;
}
