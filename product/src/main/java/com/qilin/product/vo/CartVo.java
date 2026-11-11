package com.qilin.product.vo;

import java.math.BigDecimal;

import com.qilin.product.entity.CartItem;
import lombok.Data;

import java.util.List;

/**
 * 购物车列表返回结果
 */
@Data
public class CartVo {

    //购物车条目
    private List<CartItem> items;
    //购物车商品总件数
    private Integer totalNum;
    //已勾选的件数
    private Integer checkedNum;
    //已勾选商品的总价
    private BigDecimal totalPrice;

}
