package com.qilin.product.entity;

import java.math.BigDecimal;

import lombok.Data;

import java.util.Date;

/**
 * 购物车条目
 *
 * 存在 Redis Hash 的 value 里：
 * key = cart_{userId}   hashKey = productId   hashValue = 这个对象
 */
@Data
public class CartItem {

    //商品id
    private Long productId;
    //具体规格id：同一个商品的不同规格必须分开存
    private Long skuId;
    //规格快照（JSON 字符串）
    private String specs;
    //Redis Hash 里的条目标识，前端修改/删除时使用
    private String itemKey;
    //商品名称
    private String name;
    //商品主图
    private String mainImg;
    //加入购物车时的价格
    private BigDecimal price;
    private BigDecimal snapshotPrice;
    private Boolean priceChanged;
    //加入时的库存,用于前端提示
    private Integer stock;
    private Boolean stockEnough;
    //购买数量
    private Integer num;
    //是否勾选
    private Boolean checked;
    //商品是否已下架/已删除
    private Boolean invalid;
    //加入时间
    private Date addTime;

}
