package com.qilin.seckill.dto;

import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
public class ActivityCreateRequest {
    private String title;
    private Long productId;
    private Long skuId;
    private BigDecimal seckillPrice;
    private Integer totalStock;
    private Integer perUserLimit;
    private LocalDateTime startTime;
    private LocalDateTime endTime;
}
