package com.qilin.order.dto;

import java.math.BigDecimal;

import lombok.Data;

import java.util.List;

/**
 * 商品服务返回的商品信息（只取下单要用到的字段）
 */
@Data
public class ProductInfoDto {

    private Long id;
    private Long categoryId;
    private String name;
    private String mainImg;
    private BigDecimal price;
    private Integer stock;
    private Integer status;
    private List<ProductSkuInfoDto> skus;

}
