package com.qilin.product.entity;

import java.math.BigDecimal;


import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.extension.activerecord.Model;
import lombok.Data;

import java.util.Date;

/**
 * 商品SKU表实体类
 */
@SuppressWarnings("serial")
@Data
public class ProductSku extends Model<ProductSku> {

    private Long id;
    //所属商品id
    private Long productId;
    //SKU编码
    private String skuCode;
    //规格,JSON对象字符串,例如 {"颜色":"曜石黑","内存":"12G"}
    private String specs;
    //售价
    private BigDecimal price;
    //库存
    private Integer stock;
    //销量
    private Integer sales;
    //SKU图片
    private String img;
    //创建时间
    private Date createTime;
    //更新时间
    private Date updateTime;
    @TableLogic(value = "0", delval = "1")
    private Integer deleted;

}
