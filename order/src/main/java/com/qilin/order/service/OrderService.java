package com.qilin.order.service;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.service.IService;
import com.qilin.order.dto.OrderCreateDto;
import com.qilin.order.entity.Order;
import com.qilin.order.vo.OrderVo;

import java.util.Map;

/**
 * (Order)表服务接口
 */
public interface OrderService extends IService<Order> {

    /** 下单并扣减库存。 */
    OrderVo create(OrderCreateDto dto);

    /**
     * 订单详情（只能看自己的）
     */
    OrderVo detail(String orderNo);

    /**
     * 我的订单列表
     */
    IPage<OrderVo> pageList(Integer status, Integer pageNum, Integer pageSize);

    /** 用户取消待支付订单。 */
    boolean cancel(String orderNo);

    /**
     * 发起支付：去支付中心创建支付单，返回 payNo + 收银台地址
     */
    Map<String, Object> pay(String orderNo);

    /**
     * 使用指定支付渠道发起支付；channel 为空时使用服务端默认渠道。
     */
    Map<String, Object> pay(String orderNo, String channel);

    /**
     * 支付回调（由支付中心服务端调用，需要验签 + 核对金额 + 防重复回调）
     */
    boolean payNotify(Map<String, String> params);

    /**
     * 取消超时未支付的订单（数据库兜底扫描），定时任务调用
     */
    void cancelTimeoutOrders();

    /**
     * 取消指定的超时订单（延时队列到期时调用）
     */
    void cancelExpired(String orderNo);

}
