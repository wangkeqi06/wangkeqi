package com.qilin.order.feign;

import com.qilin.common.utils.JsonData;
import com.qilin.order.config.InternalFeignConfig;
import com.qilin.order.dto.PointsChangeDto;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;

/**
 * 用户服务：查收货地址
 *
 * @FeignClient 就是"声明式 HTTP 调用"：写一个接口 + 注解，
 * Spring 帮你生成实现类，调方法就等于发 HTTP 请求，不用自己写 HttpClient。
 *
 * name 必须和用户服务 yml 里的 spring.application.name 一致（service-user）。
 * configuration 指定这个客户端专属的拦截器（内部令牌）。
 */
@FeignClient(name = "service-user", configuration = InternalFeignConfig.class)
public interface UserFeignService {

    /**
     * 查地址详情。{id} 是路径参数，@PathVariable 把它填进 URL
     */
    @GetMapping("/api/user/v1/address/internal/detail/{id}")
    JsonData addressDetail(@RequestHeader("X-User-Id") Long userId,
                           @PathVariable("id") Long id);

    @PostMapping("/api/user/v1/internal/points/change")
    JsonData changePoints(@RequestBody PointsChangeDto request);

}
