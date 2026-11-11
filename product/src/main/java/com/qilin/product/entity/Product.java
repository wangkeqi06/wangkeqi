package com.qilin.product.entity;

import java.math.BigDecimal;


import com.baomidou.mybatisplus.extension.activerecord.Model;
import lombok.Data;

import java.util.Date;

/**
 * 商品(SPU)表实体类
 */
@SuppressWarnings("serial")
@Data
public class Product extends Model<Product> {

    private Long id;
    //所属分类id
    private Long categoryId;
    private Long brandId;
    //商品名称
    private String name;
    //卖点/副标题
    private String subtitle;
    //主图
    private String mainImg;
    //轮播图,JSON数组字符串
    private String images;
    //商品详情(富文本)
    private String detail;
    //售价
    private BigDecimal price;
    //划线价(原价)
    private BigDecimal originalPrice;
    //总库存(各SKU库存之和)
    private Integer stock;
    //销量
    private Integer sales;
    //状态: 0下架 1上架
    private Integer status;
    //创建时间
    private Date createTime;
    //更新时间
    private Date updateTime;

}
