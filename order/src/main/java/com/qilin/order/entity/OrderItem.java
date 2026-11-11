package com.qilin.order.entity;

import java.math.BigDecimal;

import com.baomidou.mybatisplus.annotation.TableName;
import com.baomidou.mybatisplus.extension.activerecord.Model;
import lombok.Data;

import java.util.Date;

/**
 * 订单明细表：下单时把商品信息快照下来，后面商品改价不影响历史订单
 */
@SuppressWarnings("serial")
@Data
@TableName("order_item")
public class OrderItem extends Model<OrderItem> {

    private Long id;
    private Long orderId;
    private String orderNo;
    private Long productId;
    private Long skuId;
    //商品名称、规格、图片快照
    private String productName;
    private String skuSpecs;
    private String productImg;
    //下单时的单价
    private BigDecimal price;
    private Integer num;
    //小计
    private BigDecimal totalPrice;
    private Date createTime;

}
