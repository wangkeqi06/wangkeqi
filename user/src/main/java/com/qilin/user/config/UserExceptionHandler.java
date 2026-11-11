package com.qilin.user.config;

import com.qilin.common.exception.BizException;
import com.qilin.common.utils.JsonData;
import lombok.extern.slf4j.Slf4j;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/**
 * 用户服务的全局异常处理
 *
 * 没有这个类会发生什么？
 * Service 里 throw 出来的异常会一路抛到 Spring，Spring 返回它自己的错误结构：
 *   {"timestamp":"...","status":500,"error":"Internal Server Error","path":"..."}
 * 和我们的 {"code":...,"msg":...,"data":...} 完全不是一套，前端要写两套解析逻辑。
 *
 * 有了 @RestControllerAdvice，所有 Controller 抛出的异常都会先到这里，
 * 转成统一格式，顺便还能记日志。
 */
@Slf4j
@RestControllerAdvice(basePackages = "com.qilin.user")
public class UserExceptionHandler {

    /**
     * 业务异常：我们自己主动抛的（比如"验证码错误"），属于可预期的情况，打 warn 就够了
     */
    @ExceptionHandler(BizException.class)
    public JsonData handleBizException(BizException e) {
        log.warn("业务异常 code={}, msg={}", e.getCode(), e.getMessage());
        return JsonData.error(e.getCode(), e.getMessage());
    }

    /**
     * 兜底：任何没被上面接住的异常。一定要打 error 日志，
     * 否则线上出了 500 你连堆栈都看不到。
     */
    @ExceptionHandler(Exception.class)
    public JsonData handleException(Exception e) {
        log.error("系统异常", e);
        return JsonData.error(500, "系统繁忙，请稍后再试");
    }
}
