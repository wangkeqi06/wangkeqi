package com.qilin.product.feign;

import com.qilin.common.utils.JsonData;
import com.qilin.product.config.InternalFeignConfig;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestParam;

@FeignClient(name = "order-service", configuration = InternalFeignConfig.class)
public interface OrderFeignService {

    @GetMapping("/api/order/v1/internal/review/eligibility")
    JsonData reviewEligibility(@RequestHeader("X-User-Id") Long userId,
                               @RequestParam String orderNo,
                               @RequestParam Long productId);
}
