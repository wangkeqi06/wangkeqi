package com.qilin.product.vo;

import lombok.Data;
import lombok.EqualsAndHashCode;

import java.util.List;

/**
 * 商品详情
 */
@Data
@EqualsAndHashCode(callSuper = true)
public class ProductDetailVo extends ProductVo {

    //分类名称
    private String categoryName;
    //详情富文本
    private String detail;
    //SKU列表
    private List<ProductSkuVo> skus;

}
