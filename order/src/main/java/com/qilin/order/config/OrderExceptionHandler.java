package com.qilin.order.config;

import com.qilin.common.exception.BizException;
import com.qilin.common.utils.JsonData;
import lombok.extern.slf4j.Slf4j;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/**
 * 订单服务的全局异常处理
 *
 * 下单链路上有大量业务校验（地址不存在、库存不足、券不满足门槛…），
 * 统一在这里转成 {"code":xxx,"msg":"..."}，前端才能准确提示用户。
 */
@Slf4j
@RestControllerAdvice(basePackages = "com.qilin.order")
public class OrderExceptionHandler {

    @ExceptionHandler(BizException.class)
    public JsonData handleBizException(BizException e) {
        log.warn("订单业务异常: code={}, msg={}", e.getCode(), e.getMessage());
        return JsonData.error(e.getCode(), e.getMessage());
    }

    @ExceptionHandler(Exception.class)
    public JsonData handleException(Exception e) {
        Throwable current = e;
        for (int depth = 0; current != null && depth < 12; depth++) {
            if (current instanceof BizException bizException) {
                return handleBizException(bizException);
            }
            if (current.getCause() == current) {
                break;
            }
            current = current.getCause();
        }
        log.error("订单服务异常", e);
        return JsonData.error(500, "系统繁忙，请稍后再试");
    }
}
