package com.yxnp.dto;

/**
 * 登录请求 DTO。
 * 只承载用户输入的用户名和密码，密码字段不得写入日志或响应。
 */
public class LoginRequest {

    /** 登录账号。 */
    private String username;

    /** 明文登录密码，仅用于本次 BCrypt 校验。 */
    private String password;

    public LoginRequest() {
    }

    public LoginRequest(String username, String password) {
        this.username = username;
        this.password = password;
    }

    public String getUsername() {
        return username;
    }

    public void setUsername(String username) {
        this.username = username;
    }

    public String getPassword() {
        return password;
    }

    public void setPassword(String password) {
        this.password = password;
    }
}
