package com.yxnp.dto;

/**
 * 找回密码演示验证码响应。仅用于本项目演示页面，不代表真实短信发送。
 */
public class PasswordResetCodeResponse {

    private final String code;

    private final int expiresInSeconds;

    private final int resendAfterSeconds;

    public PasswordResetCodeResponse(String code, int expiresInSeconds, int resendAfterSeconds) {
        this.code = code;
        this.expiresInSeconds = expiresInSeconds;
        this.resendAfterSeconds = resendAfterSeconds;
    }

    public String getCode() {
        return code;
    }

    public int getExpiresInSeconds() {
        return expiresInSeconds;
    }

    public int getResendAfterSeconds() {
        return resendAfterSeconds;
    }
}
