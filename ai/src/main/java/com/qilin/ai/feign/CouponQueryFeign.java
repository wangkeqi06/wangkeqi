package com.qilin.ai.feign;

import com.qilin.common.utils.JsonData;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;

@FeignClient(name = "qilin-coupon", configuration = InternalFeignConfig.class)
public interface CouponQueryFeign {

    @GetMapping("/api/coupon/v1/internal/ai/center")
    JsonData center();

    @GetMapping("/api/coupon/v1/internal/ai/mine")
    JsonData mine(@RequestParam Long userId);
}
