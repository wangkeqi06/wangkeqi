package com.qilin.order.vo;

import lombok.Data;

import java.math.BigDecimal;
import java.util.Date;
import java.util.List;

/**
 * 订单返回对象
 */
@Data
public class OrderVo {

    private Long id;
    private String orderNo;
    private BigDecimal totalAmount;
    private BigDecimal discountAmount;
    private BigDecimal payAmount;
    private Integer status;
    private Integer payType;
    private String payNo;
    private Date payTime;
    private Date expireTime;
    private Date createTime;

    private String receiverName;
    private String receiverPhone;
    private String receiverAddress;

    //列表接口不返回明细，详情接口返回
    private List<OrderItemVo> items;

}
