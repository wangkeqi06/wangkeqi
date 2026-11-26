package com.qilin.order.dto;

import lombok.Data;

import java.util.List;

/**
 * 下单入参
 */
@Data
public class OrderCreateDto {

    //交易码：前端每次下单生成一个唯一值，用来防重复提交
    private String tradeNo;
    private Long couponRecordId;
    private Integer pointsUsed;
    private String remark;
    //收货地址id
    private Long addressId;
    //购买的商品
    private List<OrderItemDto> items;

}
