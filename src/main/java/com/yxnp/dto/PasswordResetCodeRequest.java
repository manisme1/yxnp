package com.yxnp.dto;

/**
 * 获取找回密码演示验证码的请求 DTO。
 * 用户名和手机号必须同时匹配；验证码只保存在当前 HttpSession 中。
 */
public class PasswordResetCodeRequest {

    private String username;

    private String phone;

    public PasswordResetCodeRequest() {
    }

    public PasswordResetCodeRequest(String username, String phone) {
        this.username = username;
        this.phone = phone;
    }

    public String getUsername() {
        return username;
    }

    public void setUsername(String username) {
        this.username = username;
    }

    public String getPhone() {
        return phone;
    }

    public void setPhone(String phone) {
        this.phone = phone;
    }
}
