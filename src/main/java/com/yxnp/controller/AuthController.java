package com.yxnp.controller;

import com.yxnp.common.ApiResponse;
import com.yxnp.dto.CsrfTokenResponse;
import com.yxnp.dto.ChangePasswordRequest;
import com.yxnp.dto.LoginRequest;
import com.yxnp.dto.PasswordResetCodeRequest;
import com.yxnp.dto.PasswordResetCodeResponse;
import com.yxnp.dto.PasswordResetRequest;
import com.yxnp.dto.RegisterRequest;
import com.yxnp.dto.UpdateProfileRequest;
import com.yxnp.dto.UserProfileResponse;
import com.yxnp.exception.AuthException;
import com.yxnp.log.OperationLog;
import com.yxnp.security.AuthSessionConstants;
import com.yxnp.security.CsrfTokenManager;
import com.yxnp.security.LoginUser;
import com.yxnp.service.AuthService;
import com.yxnp.service.PasswordResetService;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import javax.servlet.http.HttpSession;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseCookie;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestAttribute;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 登录鉴权接口控制器。
 */
@RestController
@RequestMapping("/api/auth")
public class AuthController {

    private final AuthService authService;

    private final PasswordResetService passwordResetService;

    private final CsrfTokenManager csrfTokenManager;

    private final String cookieName;

    private final String cookiePath;

    private final boolean cookieHttpOnly;

    private final boolean cookieSecure;

    private final String cookieSameSite;

    public AuthController(AuthService authService,
                          PasswordResetService passwordResetService,
                          CsrfTokenManager csrfTokenManager,
                          @Value("${server.servlet.session.cookie.name:JSESSIONID}") String cookieName,
                          @Value("${server.servlet.session.cookie.path:/}") String cookiePath,
                          @Value("${server.servlet.session.cookie.http-only:true}") boolean cookieHttpOnly,
                          @Value("${server.servlet.session.cookie.secure:false}") boolean cookieSecure,
                          @Value("${server.servlet.session.cookie.same-site:Lax}") String cookieSameSite) {
        this.authService = authService;
        this.passwordResetService = passwordResetService;
        this.csrfTokenManager = csrfTokenManager;
        this.cookieName = cookieName == null || cookieName.trim().isEmpty() ? "JSESSIONID" : cookieName;
        this.cookiePath = cookiePath == null || cookiePath.trim().isEmpty() ? "/" : cookiePath;
        this.cookieHttpOnly = cookieHttpOnly;
        this.cookieSecure = cookieSecure;
        this.cookieSameSite = cookieSameSite;
    }

    /**
     * 匿名获取 CSRF Token；首次调用时允许创建匿名 Session。
     *
     * @param session 当前 Session
     * @return 仅含 Token 的响应
     */
    @GetMapping("/csrf")
    public ApiResponse<CsrfTokenResponse> csrf(HttpSession session) {
        return ApiResponse.ok(new CsrfTokenResponse(csrfTokenManager.getOrCreateToken(session)));
    }

    /**
     * 登录并建立认证 Session。
     * 登录成功后轮换 Session ID 与 CSRF Token，并只保存用户 ID 和登录时间。
     *
     * @param loginRequest 登录请求
     * @param request 当前请求
     * @return 不含密码的用户资料
     */
    @PostMapping("/login")
    @OperationLog(operationType = "AUTH_LOGIN", description = "用户登录")
    public ApiResponse<UserProfileResponse> login(@RequestBody LoginRequest loginRequest,
                                                  HttpServletRequest request) {
        LoginUser loginUser = authService.authenticate(loginRequest);
        HttpSession session = request.getSession(false);
        if (session == null) {
            throw AuthException.invalidRequest("登录会话已失效，请重新获取 CSRF Token");
        }
        request.changeSessionId();
        csrfTokenManager.rotateToken(session);
        session.setAttribute(AuthSessionConstants.AUTH_USER_ID, loginUser.getUserId());
        session.setAttribute(AuthSessionConstants.AUTH_LOGIN_TIME,
                Long.valueOf(System.currentTimeMillis()));
        return ApiResponse.ok(UserProfileResponse.from(loginUser));
    }

    /**
     * 匿名注册农户或采购商账号；不建立登录 Session。
     * 该 POST 必须经过 CSRF 校验，并在 AuthInterceptor 中按精确路径放行。
     *
     * @param registerRequest 注册请求
     * @return 201 与不含密码的用户资料
     */
    @PostMapping("/register")
    @OperationLog(operationType = "AUTH_REGISTER", description = "用户注册")
    public ResponseEntity<ApiResponse<UserProfileResponse>> register(
            @RequestBody RegisterRequest registerRequest) {
        LoginUser loginUser = authService.register(registerRequest);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.ok("注册成功", UserProfileResponse.from(loginUser)));
    }

    /**
     * 返回当前登录用户资料。
     *
     * @param loginUser 认证拦截器放入 request attribute 的当前用户
     * @return 当前用户资料
     */
    @GetMapping("/me")
    public ApiResponse<UserProfileResponse> me(
            @RequestAttribute(AuthSessionConstants.LOGIN_USER_ATTRIBUTE) LoginUser loginUser) {
        return ApiResponse.ok(UserProfileResponse.from(loginUser));
    }

    /**
     * 修改当前登录用户自己的基本资料。
     * 严格 PUT：realName 必填，phone/email 未传表示清空；目标用户只取登录身份。
     *
     * @param loginUser 认证拦截器放入 request attribute 的当前用户
     * @param request 个人资料修改请求
     * @return 更新后的用户资料
     */
    @PutMapping("/profile")
    @OperationLog(operationType = "PROFILE_UPDATE", description = "修改个人资料")
    public ApiResponse<UserProfileResponse> updateProfile(
            @RequestAttribute(AuthSessionConstants.LOGIN_USER_ATTRIBUTE) LoginUser loginUser,
            @RequestBody UpdateProfileRequest request) {
        LoginUser updated = authService.updateProfile(loginUser.getUserId(), request);
        return ApiResponse.ok("个人资料修改成功", UserProfileResponse.from(updated));
    }

    /**
     * 修改当前登录用户自己的密码。
     * 数据库事务提交后再使当前 Session 失效并清除 Cookie，强制用户重新登录。
     *
     * @param loginUser 认证拦截器放入 request attribute 的当前用户
     * @param request 修改密码请求
     * @param httpRequest 当前请求
     * @param response 当前响应
     * @return 统一成功响应
     */
    @PutMapping("/password")
    @OperationLog(operationType = "AUTH_PASSWORD_CHANGE", description = "修改登录密码")
    public ApiResponse<Void> changePassword(
            @RequestAttribute(AuthSessionConstants.LOGIN_USER_ATTRIBUTE) LoginUser loginUser,
            @RequestBody ChangePasswordRequest request,
            HttpServletRequest httpRequest,
            HttpServletResponse response) {
        authService.changePassword(loginUser.getUserId(), request);
        invalidateSessionAndClearCookie(httpRequest, response);
        return ApiResponse.ok("密码修改成功，请重新登录", null);
    }

    /**
     * 校验用户名和手机号，在当前匿名 Session 中生成演示验证码。
     * 演示验证码直接返回给页面展示，不代表真实短信发送。
     *
     * @param request 用户名和手机号
     * @param session 当前 HttpSession
     * @param response 当前响应
     * @return 演示验证码信息
     */
    @PostMapping("/password-reset/code")
    public ApiResponse<PasswordResetCodeResponse> requestPasswordResetCode(
            @RequestBody PasswordResetCodeRequest request,
            HttpSession session,
            HttpServletResponse response) {
        preventCaching(response);
        PasswordResetCodeResponse code = passwordResetService.issueCode(request, session);
        return ApiResponse.ok("演示验证码已生成，非真实短信", code);
    }

    /**
     * 使用当前 Session 中的验证码重置密码。
     * 数据库更新成功后才使当前 Session 失效并清除 Cookie，要求用户重新登录。
     *
     * @param resetRequest 找回密码请求
     * @param session 当前 HttpSession
     * @param httpRequest 当前请求
     * @param response 当前响应
     * @return 统一成功响应
     */
    @PostMapping("/password-reset")
    public ApiResponse<Void> resetPassword(
            @RequestBody PasswordResetRequest resetRequest,
            HttpSession session,
            HttpServletRequest httpRequest,
            HttpServletResponse response) {
        preventCaching(response);
        passwordResetService.resetPassword(resetRequest, session);
        invalidateSessionAndClearCookie(httpRequest, response);
        return ApiResponse.ok("密码重置成功，请重新登录", null);
    }

    /**
     * 退出登录：使当前 Session 失效，并按 Session Cookie 的实际配置清除 Cookie。
     *
     * @param request 当前请求
     * @param response 当前响应
     * @return 统一成功响应
     */
    @PostMapping("/logout")
    @OperationLog(operationType = "AUTH_LOGOUT", description = "退出登录")
    public ApiResponse<Void> logout(HttpServletRequest request, HttpServletResponse response) {
        invalidateSessionAndClearCookie(request, response);
        return ApiResponse.ok(null);
    }

    /**
     * 使当前 Session 失效，并按 Session Cookie 的实际配置清除 Cookie。
     *
     * @param request 当前请求
     * @param response 当前响应
     */
    private void invalidateSessionAndClearCookie(HttpServletRequest request,
                                                 HttpServletResponse response) {
        HttpSession session = request.getSession(false);
        if (session != null) {
            try {
                session.invalidate();
            } catch (IllegalStateException ignored) {
                // Session 已失效时继续清除 Cookie。
            }
        }
        ResponseCookie.ResponseCookieBuilder cookieBuilder =
                ResponseCookie.from(cookieName, "")
                        .path(cookiePath)
                        .httpOnly(cookieHttpOnly)
                        .secure(cookieSecure)
                        .maxAge(0);
        if (cookieSameSite != null && !cookieSameSite.trim().isEmpty()) {
            cookieBuilder.sameSite(cookieSameSite.trim());
        }
        response.addHeader(HttpHeaders.SET_COOKIE, cookieBuilder.build().toString());
    }

    /**
     * 演示验证码接口的响应不进入浏览器缓存。
     *
     * @param response 当前响应
     */
    private void preventCaching(HttpServletResponse response) {
        response.setHeader(HttpHeaders.CACHE_CONTROL, "no-store");
    }
}
