package com.qilin.product.es;

import lombok.Data;

import java.util.List;

/**
 * 商品在 ES 中的文档结构。字段名与索引 mapping 保持一致（camelCase）。
 * 分类名、品牌名冗余进文档，避免搜索结果再回表查询。
 */
@Data
public class ProductEsDocument {

    private Long id;

    private String name;

    private String subtitle;

    private Long categoryId;

    private String categoryName;

    private Long brandId;

    private String brandName;

    private String mainImg;

    private List<String> images;

    private Double price;

    private Double originalPrice;

    private Integer stock;

    private Integer sales;

    /** 0 下架，1 上架。 */
    private Integer status;

    /** epoch 毫秒，mapping 为 date。 */
    private Long createTime;

    private Long updateTime;
}
