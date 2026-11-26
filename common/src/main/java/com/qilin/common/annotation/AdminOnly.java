package com.qilin.common.annotation;

import com.qilin.common.constants.Constants.UserRoleEnum;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * 标记"只有管理员能调"的接口
 *
 * 用法：
 *
 *   {@code @AdminOnly}
 *   {@code @PostMapping("/save")}
 *   public JsonData save(...) { ... }
 *
 * 为什么用注解 + 拦截器，而不是在每个方法里写 if？
 * 因为写 if 迟早会漏。注解放在方法上，一眼就能看出这个接口的权限要求，
 * 拦截器统一处理，不会漏、也不会重复写。
 */
@Target({ElementType.METHOD, ElementType.TYPE})
@Retention(RetentionPolicy.RUNTIME)
public @interface AdminOnly {
    UserRoleEnum[] roles() default {UserRoleEnum.ADMIN};
}
