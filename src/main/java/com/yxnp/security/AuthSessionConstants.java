package com.yxnp.security;

/**
 * 登录态有关的 Session 属性名和请求属性名。
 * Session 只保存服务端身份标识、CSRF Token 与短期找回密码验证码状态，
 * 不保存密码或完整用户实体。
 */
public final class AuthSessionConstants {

    public static final String AUTH_USER_ID = "AUTH_USER_ID";

    public static final String AUTH_CSRF_TOKEN = "AUTH_CSRF_TOKEN";

    public static final String AUTH_LOGIN_TIME = "AUTH_LOGIN_TIME";

    public static final String PASSWORD_RESET_TICKET = "PASSWORD_RESET_TICKET";

    public static final String LOGIN_USER_ATTRIBUTE = "LOGIN_USER";

    private AuthSessionConstants() {
    }
}
