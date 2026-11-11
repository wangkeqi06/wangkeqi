package com.qilin.order.dto;

import java.math.BigDecimal;

import lombok.Data;

import java.util.Map;

/**
 * 商品服务的SKU信息
 */
@Data
public class ProductSkuInfoDto {

    private Long id;
    private String skuCode;
    private Map<String, String> specs;
    private BigDecimal price;
    private Integer stock;
    private String img;

}
