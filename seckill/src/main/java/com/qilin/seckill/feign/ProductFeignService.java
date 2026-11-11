package com.qilin.seckill.feign;

import com.qilin.common.utils.JsonData;
import com.qilin.seckill.config.InternalFeignConfig;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;

@FeignClient(name = "product-service", configuration = InternalFeignConfig.class)
public interface ProductFeignService {

    @GetMapping("/api/product/v1/detail/{id}")
    JsonData detail(@PathVariable("id") Long id);
}
