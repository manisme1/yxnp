package com.yxnp.service;

import com.yxnp.dto.LoginRequest;
import com.yxnp.dto.RegisterRequest;
import com.yxnp.dto.ChangePasswordRequest;
import com.yxnp.dto.UpdateProfileRequest;
import com.yxnp.security.LoginUser;

/**
 * 登录认证、用户注册与个人资料更新服务。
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

    /**
     * 按当前登录用户 ID 更新允许修改的基本资料，并返回数据库中的最新资料。
     *
     * @param currentUserId 当前登录用户 ID
     * @param updateProfileRequest 个人资料修改请求
     * @return 更新后的用户身份
     */
    LoginUser updateProfile(Long currentUserId, UpdateProfileRequest updateProfileRequest);

    /**
     * 校验旧密码后将当前登录用户的新密码以 BCrypt 哈希保存。
     *
     * @param currentUserId 当前登录用户 ID
     * @param changePasswordRequest 修改密码请求
     */
    void changePassword(Long currentUserId, ChangePasswordRequest changePasswordRequest);
}
