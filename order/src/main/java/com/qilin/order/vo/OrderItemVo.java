package com.qilin.order.vo;

import java.math.BigDecimal;

import lombok.Data;

/**
 * 订单明细返回对象
 */
@Data
public class OrderItemVo {

    private Long id;
    private Long productId;
    private Long skuId;
    private String productName;
    private String skuSpecs;
    private String productImg;
    private BigDecimal price;
    private Integer num;
    private BigDecimal totalPrice;

}
