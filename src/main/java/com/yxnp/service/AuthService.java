package com.yxnp.service;

import com.yxnp.dto.LoginRequest;
import com.yxnp.security.LoginUser;

/**
 * 登录认证服务。
 * 本批仅提供按用户名查询、BCrypt 校验和账号状态检查，不涉及 Session。
 */
public interface AuthService {

    /**
     * 校验登录请求并返回服务端可信的登录用户身份。
     *
     * @param loginRequest 登录请求
     * @return 不含密码的 LoginUser
     */
    LoginUser authenticate(LoginRequest loginRequest);
}
