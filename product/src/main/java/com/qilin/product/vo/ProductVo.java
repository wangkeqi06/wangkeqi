package com.qilin.product.vo;

import java.math.BigDecimal;

import lombok.Data;

import java.util.Date;
import java.util.List;

/**
 * 商品列表项
 */
@Data
public class ProductVo {

    private Long id;
    private Long categoryId;
    private Long brandId;
    private String brandName;
    private String name;
    private String subtitle;
    private String mainImg;
    private List<String> images;
    private BigDecimal price;
    private BigDecimal originalPrice;
    private Integer stock;
    private Integer sales;
    private Integer status;
    private Date createTime;

}
