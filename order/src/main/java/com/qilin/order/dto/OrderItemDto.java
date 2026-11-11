package com.qilin.order.dto;

import lombok.Data;

/**
 * 下单的商品项
 */
@Data
public class OrderItemDto {

    private Long productId;
    private Long skuId;
    private Integer num;

}
