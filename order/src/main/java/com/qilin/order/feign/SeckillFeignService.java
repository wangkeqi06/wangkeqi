package com.qilin.order.feign;

import com.qilin.common.utils.JsonData;
import com.qilin.order.config.InternalFeignConfig;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;

@FeignClient(name = "qilin-seckill", configuration = InternalFeignConfig.class)
public interface SeckillFeignService {

    @PostMapping("/api/seckill/v1/internal/orders/{orderNo}/release")
    JsonData releaseOrder(@PathVariable String orderNo);
}
