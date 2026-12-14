package com.qilin.user.controller;


import com.qilin.common.utils.JsonData;
import com.qilin.common.annotation.AdminOnly;
import com.qilin.common.exception.BizException;
import com.qilin.common.utils.LoginUserHolder;
import com.qilin.common.vo.LoginUser;
import com.qilin.user.config.MailProperties;
import com.qilin.user.dto.AdminStatusRequest;
import com.qilin.user.dto.AdminRoleRequest;
import com.qilin.user.dto.PointsChangeRequest;
import com.qilin.user.dto.BindEmailRequest;
import com.qilin.user.dto.EmailCodeRequest;
import com.qilin.user.dto.PasswordChangeRequest;
import com.qilin.user.dto.PasswordResetRequest;
import com.qilin.user.dto.ProfileUpdateRequest;
import com.qilin.user.dto.UserDto;
import com.qilin.user.service.UserService;
import com.qilin.user.service.ImageCaptchaService;
import com.qilin.user.service.PointsService;
import com.qilin.user.vo.UserVo;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.http.ResponseCookie;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.time.Duration;

import static com.qilin.common.constants.BizCodeEnum.ACCOUNT_UNREGISTER;

/**
 * 用户接口
 *
 * URL 里的 v1 是版本号的习惯写法：以后接口不兼容地改动时可以加 v2，
 * 老前端继续用 v1，不至于一升级全部瘫痪。
 */
@RestController
@RequestMapping("api/user/v1")
public class UserController {

    private final UserService userService;
    private final ImageCaptchaService imageCaptchaService;
    private final MailProperties mailProperties;
    private final PointsService pointsService;
    private final boolean secureCookie;
    private final String internalToken;

    public UserController(UserService userService,
                          ImageCaptchaService imageCaptchaService,
                          MailProperties mailProperties,
                          PointsService pointsService,
                          @Value("${qilin.cookie.secure:false}") boolean secureCookie,
                          @Value("${qilin.internal.token}") String internalToken) {
        this.userService = userService;
        this.imageCaptchaService = imageCaptchaService;
        this.mailProperties = mailProperties;
        this.pointsService = pointsService;
        this.secureCookie = secureCookie;
        this.internalToken = internalToken;
    }

    /**
     * 注册
     */
    @PostMapping("register")
    public JsonData register(@RequestBody UserDto userDto) {
        return userService.register(userDto);
    }

    /**
     * 登录
     *
     * 登录成功后返回 token，前端后面的每个请求都把它放进请求头 Authorization，
     * 由 LoginInterceptor 统一校验。
     */
    @PostMapping("login")
    public JsonData login(@RequestBody LoginUser loginUser, HttpServletResponse response) {
        JsonData result = userService.login(loginUser);
        if (result.getCode() == 200 && result.getData() instanceof String token) {
            writeAuthCookie(response, token);
        }
        return result;
    }

    /**
     * 当前登录用户的信息（需要登录）
     */
    @GetMapping("/info")
    public JsonData info() {
        UserVo info = userService.info();
        if (info != null) {
            return JsonData.ok(info);
        }
        return JsonData.error(ACCOUNT_UNREGISTER);
    }

    /**
     * 退出登录
     *
     * 把当前 token 加进黑名单：JWT 本身没法"撤销"，只能靠黑名单让它在过期前失效。
     * 需要登录（拦截器已经校验过 token），所以这里能安全地拿到 Authorization 头。
     */
    @PostMapping("logout")
    public JsonData logout(@RequestHeader(value = "Authorization", required = false) String token,
                           HttpServletResponse response) {
        clearAuthCookie(response);
        return userService.logout(token);
    }

    @PostMapping("/email-code")
    public JsonData emailCode(@RequestBody EmailCodeRequest request, HttpServletRequest servletRequest) {
        imageCaptchaService.verifyAndConsume(servletRequest, request.getCaptchaCode());
        return userService.requestEmailCode(request.getMail(), request.getScene());
    }

    @GetMapping("/captcha")
    public ResponseEntity<byte[]> captcha(HttpServletResponse response) {
        ImageCaptchaService.Challenge challenge = imageCaptchaService.generate(response);
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.IMAGE_PNG);
        headers.setCacheControl("no-store, no-cache, must-revalidate");
        if (mailProperties.isMock()) {
            headers.set("X-Captcha-Code", challenge.testCode());
        }
        return new ResponseEntity<>(challenge.image(), headers, org.springframework.http.HttpStatus.OK);
    }

    @PostMapping("/password/reset")
    public JsonData resetPassword(@RequestBody PasswordResetRequest request) {
        return userService.resetPassword(request);
    }

    @PostMapping("/password/change")
    public JsonData changePassword(@RequestBody PasswordChangeRequest request) {
        return userService.changePassword(request);
    }

    @PutMapping("/profile")
    public JsonData updateProfile(@RequestBody ProfileUpdateRequest request) {
        return userService.updateProfile(request);
    }

    @PostMapping("/avatar")
    public JsonData avatar(@RequestParam("file") MultipartFile file) {
        return userService.updateAvatar(file);
    }

    @PostMapping("/email/bind")
    public JsonData bindEmail(@RequestBody BindEmailRequest request) {
        return userService.bindEmail(request);
    }

    @AdminOnly
    @GetMapping("/admin/users")
    public JsonData adminUsers(@RequestParam(required = false) String keyword,
                               @RequestParam(required = false) Integer status) {
        return JsonData.ok(userService.adminUsers(keyword, status));
    }

    @AdminOnly
    @PutMapping("/admin/users/status")
    public JsonData updateUserStatus(@RequestBody AdminStatusRequest request) {
        return userService.updateUserStatus(request, LoginUserHolder.get().getId());
    }

    @AdminOnly
    @PutMapping("/admin/users/role")
    public JsonData updateUserRole(@RequestBody AdminRoleRequest request) {
        return userService.updateUserRole(request, LoginUserHolder.get().getId());
    }

    @GetMapping("/points")
    public JsonData points() {
        return JsonData.ok(pointsService.wallet(LoginUserHolder.get().getId()));
    }

    @PostMapping("/internal/points/change")
    public JsonData changePoints(@RequestHeader("X-Internal-Token") String token,
                                 @RequestBody PointsChangeRequest request) {
        if (token == null || internalToken == null || !token.equals(internalToken)) {
            throw new BizException(403, "禁止访问");
        }
        return JsonData.ok(pointsService.change(request));
    }

    private void writeAuthCookie(HttpServletResponse response, String token) {
        setAuthCookie(response, token, Duration.ofDays(7));
    }

    private void clearAuthCookie(HttpServletResponse response) {
        setAuthCookie(response, "", Duration.ZERO);
    }

    private void setAuthCookie(HttpServletResponse response, String token, Duration maxAge) {
        ResponseCookie cookie = ResponseCookie.from("qilin_token", token)
                .httpOnly(true)
                .secure(secureCookie)
                .sameSite("Lax")
                .path("/")
                .maxAge(maxAge)
                .build();
        response.addHeader(HttpHeaders.SET_COOKIE, cookie.toString());
    }

}
