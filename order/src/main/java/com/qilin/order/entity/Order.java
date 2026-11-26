package com.qilin.order.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import com.baomidou.mybatisplus.extension.activerecord.Model;
import lombok.Data;

import java.math.BigDecimal;
import java.util.Date;

/**
 * 订单主表
 *
 * 表名用 orders：order 是 MySQL 关键字，直接当表名要到处加反引号
 */
@SuppressWarnings("serial")
@Data
@TableName("orders")
public class Order extends Model<Order> {

    private Long id;
    //订单号
    private String orderNo;
    //下单用户
    private Long userId;
    private String userName;
    private String tradeNo;
    //收货地址id + 下单时的地址快照
    private Long addressId;
    private String receiverName;
    private String receiverPhone;
    private String receiverAddress;
    //商品总额
    private BigDecimal totalAmount;
    //优惠金额
    private BigDecimal discountAmount;
    //实付金额
    private BigDecimal payAmount;
    private BigDecimal refundedAmount;
    private Long couponRecordId;
    private Integer pointsUsed;
    private BigDecimal pointsDiscountAmount;
    private Long activityId;
    //状态: 0待支付 1已支付 2已取消 3已完成
    private Integer status;
    //支付方式
    private Integer payType;
    //支付单号
    private String payNo;
    private Date payTime;
    private String shippingCompany;
    private String trackingNo;
    private Date shippedTime;
    private Date completedTime;
    private Date refundedTime;
    private String remark;
    //支付截止时间,过了这个时间自动取消
    private Date expireTime;
    private Date createTime;
    private Date updateTime;

}
