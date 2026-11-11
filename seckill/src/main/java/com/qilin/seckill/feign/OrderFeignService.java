package com.qilin.seckill.feign;

import com.qilin.common.utils.JsonData;
import com.qilin.seckill.config.InternalFeignConfig;
import com.qilin.seckill.messaging.SeckillOrderMessage;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;

import java.util.Map;

@FeignClient(name = "order-service", configuration = InternalFeignConfig.class)
public interface OrderFeignService {

    @PostMapping("/api/order/v1/internal/seckill/create")
    JsonData create(@RequestBody Map<String, Object> request);
}
