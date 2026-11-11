package com.qilin.product.dto;

import lombok.Data;

/**
 * 商品分类新增/修改入参
 */
@Data
public class ProductCategoryDto {

    //修改时必传
    private Long id;
    //父分类id,0或不传表示一级分类
    private Long parentId;
    private String name;
    private Integer sort;
    private String icon;
    //状态: 0禁用 1启用,不传默认1
    private Integer status;

}
