package com.qilin.payment.config;

import com.qilin.common.exception.BizException;
import com.qilin.common.utils.JsonData;
import lombok.extern.slf4j.Slf4j;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/**
 * 支付中心的全局异常处理
 */
@Slf4j
@RestControllerAdvice(basePackages = "com.qilin.payment")
public class PaymentExceptionHandler {

    @ExceptionHandler(BizException.class)
    public JsonData handleBizException(BizException e) {
        log.warn("支付业务异常 code={}, msg={}", e.getCode(), e.getMessage());
        return JsonData.error(e.getCode(), e.getMessage());
    }

    @ExceptionHandler(Exception.class)
    public JsonData handleException(Exception e) {
        log.error("支付服务异常", e);
        return JsonData.error(500, "系统繁忙，请稍后再试");
    }
}
