package com.qilin.ai.feign;

import com.qilin.common.utils.JsonData;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;

@FeignClient(name = "order-service", configuration = InternalFeignConfig.class)
public interface OrderQueryFeign {

    @GetMapping("/api/order/v1/internal/ai/orders")
    JsonData orders(@RequestParam Long userId,
                    @RequestParam(required = false) Integer status,
                    @RequestParam(defaultValue = "10") Integer limit);

    @GetMapping("/api/order/v1/internal/ai/order")
    JsonData order(@RequestParam Long userId, @RequestParam String orderNo);

    @GetMapping("/api/order/v1/internal/ai/logistics")
    JsonData logistics(@RequestParam Long userId, @RequestParam String orderNo);

    @GetMapping("/api/order/v1/internal/ai/notifications")
    JsonData notifications(@RequestParam Long userId);
}
