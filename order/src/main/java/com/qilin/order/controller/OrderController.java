package com.qilin.order.controller;

import com.qilin.common.utils.JsonData;
import com.qilin.order.dto.OrderCreateDto;
import com.qilin.order.service.OrderService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

/**
 * 订单接口
 */
@RestController
@RequestMapping("api/order/v1")
public class OrderController {

    private final OrderService orderService;

    public OrderController(OrderService orderService) {
        this.orderService = orderService;
    }

    /**
     * 下单
     */
    @PostMapping("/create")
    public JsonData create(@RequestBody OrderCreateDto dto) {
        return JsonData.ok(orderService.create(dto));
    }

    /**
     * 订单详情
     */
    @GetMapping("/detail/{orderNo}")
    public JsonData detail(@PathVariable String orderNo) {
        return JsonData.ok(orderService.detail(orderNo));
    }

    /**
     * 我的订单列表
     */
    @GetMapping("/list")
    public JsonData list(@RequestParam(required = false) Integer status,
                         @RequestParam(defaultValue = "1") Integer pageNum,
                         @RequestParam(defaultValue = "10") Integer pageSize) {
        return JsonData.ok(orderService.pageList(status, pageNum, pageSize));
    }

    /**
     * 取消订单
     */
    @PutMapping("/cancel/{orderNo}")
    public JsonData cancel(@PathVariable String orderNo) {
        orderService.cancel(orderNo);
        return JsonData.ok();
    }

    /**
     * 发起支付
     *
     * 返回 payNo 和收银台地址（payUrl），前端跳过去付款即可。
     * 注意：这不是"支付成功"，只是拿到一张待支付的账单。
     */
    @PostMapping("/pay/{orderNo}")
    public JsonData pay(@PathVariable String orderNo,
                        @RequestParam(required = false) String channel) {
        return JsonData.ok(orderService.pay(orderNo, channel));
    }

    /**
     * 支付回调（支付中心的服务端调用，不需要用户登录）
     *
     * 参数：payNo / orderNo / amount / status / timestamp / sign
     * 必须验签 + 核对金额 + 防重复回调，三者缺一不可。
     */
    @PostMapping("/pay/notify")
    public JsonData payNotify(@RequestBody Map<String, String> params) {
        orderService.payNotify(params);
        return JsonData.ok();
    }

}
