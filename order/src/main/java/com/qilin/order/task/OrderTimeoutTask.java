package com.qilin.order.task;

import com.qilin.order.service.OrderService;
import com.qilin.order.service.OrderLifecycleService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;


/**
 * 订单超时取消
 *
 * 每分钟扫描一次超时未支付订单，保持实现简单。
 */
@Slf4j
@Component
public class OrderTimeoutTask {

    @Autowired
    private OrderService orderService;

    @Autowired
    private OrderLifecycleService lifecycleService;

    @Scheduled(fixedDelay = 60_000)
    public void scanTimeoutOrders() {
        try {
            orderService.cancelTimeoutOrders();
            lifecycleService.retryCompensations();
        } catch (Exception e) {
            log.error("扫描超时订单失败", e);
        }
    }
}
