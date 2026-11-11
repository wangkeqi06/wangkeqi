package com.qilin.order.feign;

import com.qilin.common.utils.JsonData;
import com.qilin.order.config.InternalFeignConfig;
import com.qilin.order.dto.CreatePaymentDto;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;

import java.math.BigDecimal;

/**
 * 支付中心：创建支付单、关闭支付单
 *
 * name 与 payment 服务的 spring.application.name 一致（payment-service）。
 */
@FeignClient(name = "payment-service", configuration = InternalFeignConfig.class)
public interface PaymentFeignService {

    @PostMapping("/api/payment/v1/internal/create")
    JsonData create(@RequestBody CreatePaymentDto dto);

    @PostMapping("/api/payment/v1/internal/close/{payNo}")
    JsonData close(@PathVariable("payNo") String payNo);

    @PostMapping("/api/payment/v1/internal/query/{payNo}")
    JsonData query(@PathVariable("payNo") String payNo);

    @PostMapping("/api/payment/v1/internal/refund/{payNo}")
    JsonData refund(@PathVariable("payNo") String payNo,
                    @RequestParam BigDecimal amount,
                    @RequestParam(required = false) String refundNo);
}
