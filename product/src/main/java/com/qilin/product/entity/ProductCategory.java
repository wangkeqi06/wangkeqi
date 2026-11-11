package com.qilin.product.entity;


import com.baomidou.mybatisplus.extension.activerecord.Model;
import lombok.Data;

import java.util.Date;

/**
 * 商品分类表实体类
 */
@SuppressWarnings("serial")
@Data
public class ProductCategory extends Model<ProductCategory> {

    private Long id;
    //父分类id,0表示一级分类
    private Long parentId;
    //分类名称
    private String name;
    //层级: 1一级 2二级
    private Integer level;
    //排序值,越小越靠前
    private Integer sort;
    //分类图标
    private String icon;
    //状态: 0禁用 1启用
    private Integer status;
    //创建时间
    private Date createTime;
    //更新时间
    private Date updateTime;

}
