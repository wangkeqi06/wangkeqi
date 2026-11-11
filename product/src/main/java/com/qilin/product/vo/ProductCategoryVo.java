package com.qilin.product.vo;

import lombok.Data;

import java.util.ArrayList;
import java.util.List;

/**
 * 商品分类树节点
 */
@Data
public class ProductCategoryVo {

    private Long id;
    private Long parentId;
    private String name;
    private Integer level;
    private Integer sort;
    private String icon;
    private Integer status;
    //子分类
    private List<ProductCategoryVo> children = new ArrayList<>();

}
