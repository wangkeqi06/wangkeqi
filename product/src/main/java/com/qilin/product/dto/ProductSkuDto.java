package com.qilin.product.dto;

import java.math.BigDecimal;

import lombok.Data;

import java.util.Map;

/**
 * 商品SKU入参
 */
@Data
public class ProductSkuDto {

    private Long id;
    private String skuCode;
    //规格,例如 {"颜色":"曜石黑","内存":"12G"}
    private Map<String, String> specs;
    private BigDecimal price;
    private Integer stock;
    private Integer sales;
    private String img;

}
