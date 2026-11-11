package com.qilin.common.web;

import com.qilin.common.exception.BizException;
import com.qilin.common.utils.JsonData;
import lombok.extern.slf4j.Slf4j;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/**
 * Coupon, seckill and AI controllers use the same JSON envelope as the other
 * commerce services. Keep this advice scoped to those modules so their local
 * validation messages are not converted into Spring's default 500 body.
 */
@Slf4j
@RestControllerAdvice(basePackages = {"com.qilin.coupon", "com.qilin.seckill", "com.qilin.ai"})
public class ServiceExceptionAdvice {

    @ExceptionHandler(BizException.class)
    public JsonData handleBizException(BizException exception) {
        log.warn("业务异常 code={}, msg={}", exception.getCode(), exception.getMessage());
        return JsonData.error(exception.getCode(), exception.getMessage());
    }

    @ExceptionHandler(Exception.class)
    public JsonData handleUnexpectedException(Exception exception) {
        log.error("系统异常", exception);
        return JsonData.error(500, "系统繁忙，请稍后再试");
    }
}
