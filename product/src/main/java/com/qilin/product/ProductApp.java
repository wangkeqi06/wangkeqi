package com.qilin.product;

import com.qilin.common.config.CacheConfig;
import com.qilin.common.config.JwtConfig;
import com.qilin.common.config.JwtProperties;
import com.qilin.common.config.RedisConfig;
import com.qilin.common.interceptors.AdminInterceptorConfig;
import com.qilin.common.utils.TokenStore;
import org.mybatis.spring.annotation.MapperScan;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.cloud.openfeign.EnableFeignClients;
import org.springframework.context.annotation.Import;

/**
 * 商品服务启动类
 *
 * 为什么不用 @ComponentScan("com.qilin") 把 common 全扫进来？
 * 因为 common 里有 InterceptorConfig，它拦的是 /**，
 * 全扫进来的话"逛商品"也要先登录了，这显然不对。
 * 所以这里用 @Import 精确引入需要的几个配置类：
 *   RedisConfig        -> RedisTemplate（购物车）
 *   CacheConfig        -> @Cacheable（商品详情缓存）
 *   JwtProperties/JwtConfig -> 解析 token（后台接口要判管理员）
 *   AdminInterceptorConfig  -> @AdminOnly 注解的权限校验
 * 购物车需要登录，这个拦截只挂在 /api/product/v1/cart/** 上，见 CartInterceptorConfig。
 */
@SpringBootApplication
@EnableFeignClients
@MapperScan("com.qilin.product.dao")
@Import({CacheConfig.class, RedisConfig.class, JwtProperties.class, JwtConfig.class,
        AdminInterceptorConfig.class, TokenStore.class})
public class ProductApp {
    public static void main(String[] args) {
        SpringApplication.run(ProductApp.class, args);
    }
}
