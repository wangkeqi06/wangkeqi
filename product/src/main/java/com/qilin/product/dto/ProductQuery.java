package com.qilin.product.dto;

import java.math.BigDecimal;

import lombok.Data;

/**
 * 商品列表查询条件
 */
@Data
public class ProductQuery {

    //页码,从1开始
    private Integer pageNum = 1;
    //每页条数
    private Integer pageSize = 10;
    //分类id
    private Long categoryId;
    private Long brandId;
    private Boolean inStock;
    //关键字,匹配商品名称
    private String keyword;
    //价格区间
    private BigDecimal minPrice;
    private BigDecimal maxPrice;
    //排序: price_asc / price_desc / sales_desc / newest，不传按创建时间倒序
    private String sort;
    //状态,只有后台列表用
    private Integer status;

}
