package com.qilin.product.vo;

import java.math.BigDecimal;

import lombok.Data;

import java.util.Map;

/**
 * 商品详情里的SKU
 */
@Data
public class ProductSkuVo {

    private Long id;
    private String skuCode;
    private Map<String, String> specs;
    private BigDecimal price;
    private Integer stock;
    private Integer sales;
    private String img;

}
