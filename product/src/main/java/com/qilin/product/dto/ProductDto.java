package com.qilin.product.dto;

import java.math.BigDecimal;

import lombok.Data;

import java.util.List;

/**
 * 商品新增/修改入参
 */
@Data
public class ProductDto {

    //修改时必传
    private Long id;
    private Long categoryId;
    private Long brandId;
    private String name;
    private String subtitle;
    private String mainImg;
    //轮播图
    private List<String> images;
    private String detail;
    private BigDecimal price;
    private BigDecimal originalPrice;
    //状态: 0下架 1上架,不传默认1
    private Integer status;
    //SKU列表,至少要有一个
    private List<ProductSkuDto> skus;

}
