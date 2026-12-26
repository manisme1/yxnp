package com.yxnp.service;

import com.yxnp.dto.PasswordResetCodeRequest;
import com.yxnp.dto.PasswordResetCodeResponse;
import com.yxnp.dto.PasswordResetRequest;
import javax.servlet.http.HttpSession;

/**
 * 通过当前 HttpSession 管理演示验证码并重置密码。
 */
public interface PasswordResetService {

    /**
     * 校验用户名和手机号，并在当前 Session 中生成六位演示验证码。
     *
     * @param request 用户名和手机号
     * @param session 当前 HttpSession
     * @return 演示验证码及有效、重发时间
     */
    PasswordResetCodeResponse issueCode(PasswordResetCodeRequest request, HttpSession session);

    /**
     * 校验当前 Session 中的验证码、有效期和尝试次数，成功后更新密码哈希。
     * 调用方在数据库更新成功后负责使 Session 失效并清除 Cookie。
     *
     * @param request 用户名、手机号、验证码及新密码
     * @param session 当前 HttpSession
     */
    void resetPassword(PasswordResetRequest request, HttpSession session);
}
