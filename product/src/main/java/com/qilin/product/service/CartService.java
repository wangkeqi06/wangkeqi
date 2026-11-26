package com.qilin.product.service;

import com.qilin.product.vo.CartVo;

/**
 * 购物车服务(数据存在 Redis Hash 里)
 */
public interface CartService {

    /**
     * 加入购物车,已存在则累加数量
     */
    void add(Long productId, Long skuId, Integer num);

    /**
     * 购物车列表 + 合计
     */
    CartVo list();

    /**
     * 修改数量
     */
    void updateNum(String itemKey, Integer num);

    /**
     * 勾选/取消勾选
     */
    void updateChecked(String itemKey, Boolean checked);

    void updateCheckedAll(Boolean checked);

    /**
     * 删除一件商品
     */
    void remove(String itemKey);

    void removePurchased(Long userId, Long productId, Long skuId);

    /**
     * 清空购物车
     */
    void clear();

    /**
     * 购物车里的商品种数
     */
    Integer count();

}
