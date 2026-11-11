package com.qilin.common.interceptors;

import com.qilin.common.constants.BizCodeEnum;
import com.qilin.common.utils.CommonUtil;
import com.qilin.common.utils.JWTUtil;
import com.qilin.common.utils.JsonData;
import com.qilin.common.utils.LoginUserHolder;
import com.qilin.common.utils.TokenStore;
import com.qilin.common.vo.LoginUser;
import io.jsonwebtoken.Claims;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpMethod;
import org.springframework.web.servlet.HandlerInterceptor;

/**
 * 登录拦截器
 *
 * 执行顺序：Spring MVC 在进入 Controller 之前调用 preHandle，
 * 返回 true 才继续走 Controller，返回 false 就直接结束请求。
 *
 * 四件事：
 *   1. 从请求头 Authorization 里取 token
 *   2. 查黑名单（用户点过"退出登录"的 token 要立刻失效）
 *   3. 校验 token，通过就把用户信息放进 ThreadLocal
 *   4. 不通过就写一个 JSON 回去，并且 return false
 */
public class LoginInterceptor implements HandlerInterceptor {

    /** 前端放 token 的请求头名字 */
    private static final String TOKEN_HEADER = "Authorization";

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler)
            throws Exception {

        // 浏览器的跨域预检请求（OPTIONS）不带 token，必须直接放行，否则跨域请求全挂
        if (HttpMethod.OPTIONS.name().equalsIgnoreCase(request.getMethod())) {
            return true;
        }

        String token = request.getHeader(TOKEN_HEADER);

        if (token != null && !token.isEmpty()) {
            // 先查黑名单：登出过的 token 即使签名正确也不认
            if (TokenStore.isBlacklisted(token)) {
                CommonUtil.sendJsonMessage(response, JsonData.error(BizCodeEnum.TOKEN_INVALID));
                return false;
            }

            Claims claims = JWTUtil.checkJWT(token);
            if (claims != null) {
                // token 有效：把 payload 里的字段还原成 LoginUser
                LoginUser loginUser = new LoginUser();
                loginUser.setId(claims.get("id", Long.class));
                loginUser.setName(claims.get("name", String.class));
                // JWTUtil 里写入的 key 是 head_img，这里要和写入端保持一致
                loginUser.setHeadImg(claims.get("head_img", String.class));
                loginUser.setMail(claims.get("mail", String.class));
                Integer role = claims.get("role", Integer.class);
                loginUser.setRole(role == null ? 0 : role);

                // 放进 ThreadLocal：Controller/Service 里用 LoginUserHolder.get() 就能拿到，
                // 不用每个方法都传一个 userId 参数
                LoginUserHolder.set(loginUser);
                return true;
            }
        }

        // 没带 token / token 无效 / 已过期，统一返回"未登录"
        CommonUtil.sendJsonMessage(response, JsonData.error(BizCodeEnum.NOT_LOGIN));
        return false;
    }

    @Override
    public void afterCompletion(HttpServletRequest request, HttpServletResponse response,
                                Object handler, Exception ex) {
        // 请求结束必须清理！Tomcat 的线程是复用的，
        // 不清理的话下一个请求可能读到上一个用户的信息（串号）。
        LoginUserHolder.remove();
    }
}
