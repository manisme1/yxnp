package com.yxnp.service;

import com.yxnp.dto.LoginRequest;
import com.yxnp.dto.RegisterRequest;
import com.yxnp.security.LoginUser;

/**
 * 登录认证与用户注册服务。
 * 认证与注册均不涉及 Session；注册只创建账户，不自动登录。
 */
public interface AuthService {

    /**
     * 校验登录请求并返回服务端可信的登录用户身份。
     *
     * @param loginRequest 登录请求
     * @return 不含密码的 LoginUser
     */
    LoginUser authenticate(LoginRequest loginRequest);

    /**
     * 校验注册请求、使用 BCrypt 编码密码并创建用户账户。
     * 只允许农户和采购商角色，创建成功后不建立登录 Session。
     *
     * @param registerRequest 注册请求
     * @return 不含密码的用户资料
     */
    LoginUser register(RegisterRequest registerRequest);
}
