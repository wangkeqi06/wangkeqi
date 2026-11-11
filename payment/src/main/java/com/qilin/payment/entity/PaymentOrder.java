package com.qilin.payment.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import com.baomidou.mybatisplus.extension.activerecord.Model;
import lombok.Data;

import java.math.BigDecimal;
import java.util.Date;

/**
 * 支付单
 *
 * 一个订单可能对应多个支付单吗？理论上可以（比如换支付方式重新发起），
 * 所以这里是"订单号 + 支付单号"一对多，用 order_no 关联而不是把支付信息塞进订单表。
 */
@SuppressWarnings("serial")
@Data
@TableName("payment_order")
public class PaymentOrder extends Model<PaymentOrder> {

    private Long id;
    /** 支付单号（对外的唯一标识，也是支付宝的 out_trade_no） */
    private String payNo;
    /** 业务订单号 */
    private String orderNo;
    /** 谁付的钱 */
    private Long userId;
    /** 金额 */
    private BigDecimal amount;
    /** 商品标题（收银台展示） */
    private String subject;
    /** 支付方式：MOCK 模拟支付 */
    private String channel;
    /** 0 待支付 1 已支付 2 已关闭 */
    private Integer status;
    private Integer refundStatus;
    private String refundNo;
    private BigDecimal refundAmount;
    private Date refundTime;
    private String refundError;
    private Integer reconcileCount;
    private Date lastReconcileTime;
    private String thirdTradeNo;
    /** 订单服务的回调地址 */
    private String notifyUrl;
    /** 回调状态：0 未通知 1 已通知成功 */
    private Integer notifyStatus;
    /** 已重试次数 */
    private Integer notifyCount;
    private Date payTime;
    private Date createTime;
    private Date updateTime;
}
