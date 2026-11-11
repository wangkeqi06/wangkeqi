package com.qilin.product.config;

import com.qilin.common.exception.BizException;
import com.qilin.common.utils.JsonData;
import lombok.extern.slf4j.Slf4j;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/**
 * 商品服务的全局异常处理
 *
 * 只拦 com.qilin.product 下的 Controller（basePackages 限定），
 * 把 BizException（库存不足、分类还有子分类…）转成统一的 JsonData，
 * 避免前端只看到一个 500 页面。
 */
@Slf4j
@RestControllerAdvice(basePackages = "com.qilin.product")
public class ProductExceptionHandler {

    @ExceptionHandler(BizException.class)
    public JsonData handleBizException(BizException e) {
        log.warn("商品业务异常 code={}, msg={}", e.getCode(), e.getMessage());
        return JsonData.error(e.getCode(), e.getMessage());
    }

    @ExceptionHandler(Exception.class)
    public JsonData handleException(Exception e) {
        log.error("商品服务异常", e);
        return JsonData.error(500, "系统繁忙，请稍后再试");
    }
}
