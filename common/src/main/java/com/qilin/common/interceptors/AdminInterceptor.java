package com.qilin.common.interceptors;

import com.qilin.common.annotation.AdminOnly;
import com.qilin.common.constants.BizCodeEnum;
import com.qilin.common.constants.Constants.UserRoleEnum;
import com.qilin.common.exception.BizException;
import com.qilin.common.utils.JWTUtil;
import com.qilin.common.utils.TokenStore;
import io.jsonwebtoken.Claims;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpMethod;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.servlet.HandlerInterceptor;

/**
 * 管理员权限拦截器
 *
 * 它只做一件事：检查被 {@link AdminOnly} 标记的接口，当前用户是不是管理员。
 *
 * 为什么它自己解析 token，而不复用 LoginInterceptor？
 * 因为不同服务的拦截范围不一样：product 服务只有购物车挂了登录拦截，
 * 但"新增商品"这种后台接口也要鉴权。让它自给自足，就不用关心别的拦截器有没有先跑过。
 *
 * 说明：这里抛 BizException，由各服务自己的 @RestControllerAdvice 转成 JsonData。
 * 如果服务没配全局异常处理，Spring 会返回 500，所以四个服务都要有 *ExceptionHandler。
 */
public class AdminInterceptor implements HandlerInterceptor {

    private static final String TOKEN_HEADER = "Authorization";

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
        // 跨域预检直接放行
        if (HttpMethod.OPTIONS.name().equalsIgnoreCase(request.getMethod())) {
            return true;
        }
        if (!(handler instanceof HandlerMethod)) {
            return true;
        }
        HandlerMethod method = (HandlerMethod) handler;
        boolean needAdmin = method.hasMethodAnnotation(AdminOnly.class)
                || method.getBeanType().isAnnotationPresent(AdminOnly.class);
        if (!needAdmin) {
            return true;
        }

        String token = request.getHeader(TOKEN_HEADER);
        if (token == null || token.isEmpty()) {
            throw new BizException(BizCodeEnum.NOT_LOGIN);
        }
        if (TokenStore.isBlacklisted(token)) {
            throw new BizException(BizCodeEnum.TOKEN_INVALID);
        }
        Claims claims = JWTUtil.checkJWT(token);
        if (claims == null) {
            throw new BizException(BizCodeEnum.TOKEN_INVALID);
        }
        Integer role = claims.get("role", Integer.class);
        AdminOnly adminOnly = method.getMethodAnnotation(AdminOnly.class);
        if (adminOnly == null) {
            adminOnly = method.getBeanType().getAnnotation(AdminOnly.class);
        }
        UserRoleEnum[] allowed = adminOnly == null
                ? new UserRoleEnum[]{UserRoleEnum.ADMIN} : adminOnly.roles();
        boolean permitted = false;
        if (role != null) {
            for (UserRoleEnum allowedRole : allowed) {
                if (allowedRole.getIndex() == role) {
                    permitted = true;
                    break;
                }
            }
        }
        if (!permitted) {
            throw new BizException(BizCodeEnum.NO_PERMISSION);
        }
        return true;
    }
}
