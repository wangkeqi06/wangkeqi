package com.qilin.order.feign;

import com.qilin.common.utils.JsonData;
import com.qilin.order.config.InternalFeignConfig;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestParam;

/**
 * 商品服务：查商品详情、扣库存、回滚库存
 */
@FeignClient(name = "product-service", configuration = InternalFeignConfig.class)
public interface ProductFeignService {

    @GetMapping("/api/product/v1/detail/{id}")
    JsonData detail(@PathVariable("id") Long id);

    @PutMapping("/api/product/v1/internal/stock/reduce")
    JsonData reduceStock(@RequestParam("productId") Long productId,
                         @RequestParam("skuId") Long skuId,
                         @RequestParam("num") Integer num,
                         @RequestHeader("X-Operation-Key") String operationKey);

    @PutMapping("/api/product/v1/internal/stock/rollback")
    JsonData rollbackStock(@RequestParam("productId") Long productId,
                           @RequestParam("skuId") Long skuId,
                           @RequestParam("num") Integer num,
                           @RequestHeader("X-Operation-Key") String operationKey);

    @PostMapping("/api/product/v1/cart/internal/remove-purchased")
    JsonData removePurchasedCart(@RequestParam("userId") Long userId,
                                 @RequestParam("productId") Long productId,
                                 @RequestParam("skuId") Long skuId);

}
