package com.qilin.order.feign;

import com.qilin.common.utils.JsonData;
import com.qilin.order.config.InternalFeignConfig;
import com.qilin.order.dto.CouponOrderDto;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;

@FeignClient(name = "qilin-coupon", configuration = InternalFeignConfig.class)
public interface CouponFeignService {

    @PostMapping("/api/coupon/v1/internal/quote")
    JsonData quote(@RequestBody CouponOrderDto request);

    @PostMapping("/api/coupon/v1/internal/lock")
    JsonData lock(@RequestBody CouponOrderDto request);

    @PostMapping("/api/coupon/v1/internal/use/{orderNo}")
    JsonData use(@PathVariable String orderNo);

    @PostMapping("/api/coupon/v1/internal/release/{orderNo}")
    JsonData release(@PathVariable String orderNo);

    @PostMapping("/api/coupon/v1/internal/restore/{orderNo}")
    JsonData restore(@PathVariable String orderNo);
}
