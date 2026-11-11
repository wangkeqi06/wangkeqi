package com.qilin.common.utils;

import com.qilin.common.vo.LoginUser;

/**
 * 当前登录用户的 ThreadLocal 容器
 *
 * 由 LoginInterceptor 在请求通过 token 校验后写入，请求结束时清理，
 * 后续的 Controller / Service 通过 LoginUserHolder.get() 拿到当前登录用户
 */
public class LoginUserHolder {

    private static final ThreadLocal<LoginUser> HOLDER = new ThreadLocal<>();

    public static void set(LoginUser loginUser) {
        HOLDER.set(loginUser);
    }

    public static LoginUser get() {
        return HOLDER.get();
    }

    public static void remove() {
        HOLDER.remove();
    }
}
