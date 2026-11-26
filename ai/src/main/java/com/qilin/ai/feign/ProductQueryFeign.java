package com.qilin.ai.feign;

import com.qilin.common.utils.JsonData;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;

@FeignClient(name = "product-service")
public interface ProductQueryFeign {

    @GetMapping("/api/product/v1/list")
    JsonData list(@RequestParam(required = false) String keyword,
                  @RequestParam(required = false) Long brandId,
                  @RequestParam(required = false) Double minPrice,
                  @RequestParam(required = false) Double maxPrice,
                  @RequestParam(defaultValue = "1") Integer pageNum,
                  @RequestParam(defaultValue = "6") Integer pageSize,
                  @RequestParam(defaultValue = "sales_desc") String sort,
                  @RequestParam(required = false) Long categoryId);

    @GetMapping("/api/product/v1/detail/{id}")
    JsonData detail(@PathVariable Long id);

    @GetMapping("/api/product/v1/category/tree")
    JsonData categories();
}
