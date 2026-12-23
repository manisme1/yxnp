package com.yxnp.exception;

/**
 * 登录认证业务异常。
 * 异常只包含业务错误码和提示信息，不包含密码、哈希或数据库异常细节。
 */
public class AuthException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    public static final String CODE_INVALID_REQUEST = "INVALID_REQUEST";

    public static final String CODE_INVALID_CREDENTIALS = "INVALID_CREDENTIALS";

    public static final String CODE_ACCOUNT_DISABLED = "ACCOUNT_DISABLED";

    public static final String CODE_USERNAME_ALREADY_EXISTS = "USERNAME_ALREADY_EXISTS";

    public static final String CODE_INVALID_OLD_PASSWORD = "INVALID_OLD_PASSWORD";

    private final String code;

    public AuthException(String code, String message) {
        super(message);
        this.code = code;
    }

    public String getCode() {
        return code;
    }

    /**
     * 构造登录参数非法异常。
     *
     * @param message 不包含敏感数据的提示
     * @return 登录参数非法异常
     */
    public static AuthException invalidRequest(String message) {
        return new AuthException(CODE_INVALID_REQUEST, message);
    }

    /**
     * 构造统一认证失败异常，不区分用户不存在和密码错误。
     *
     * @return 认证失败异常
     */
    public static AuthException invalidCredentials() {
        return new AuthException(CODE_INVALID_CREDENTIALS, "用户名或密码错误");
    }

    /**
     * 构造账号禁用异常。
     *
     * @return 账号禁用异常
     */
    public static AuthException accountDisabled() {
        return new AuthException(CODE_ACCOUNT_DISABLED, "账号已被禁用，无法登录");
    }

    /**
     * 构造注册用户名已存在异常。
     *
     * @return 用户名已存在异常
     */
    public static AuthException usernameAlreadyExists() {
        return new AuthException(CODE_USERNAME_ALREADY_EXISTS, "用户名已存在");
    }

    /**
     * 构造旧密码错误异常，不包含密码、哈希或数据库异常细节。
     *
     * @return 旧密码错误异常
     */
    public static AuthException invalidOldPassword() {
        return new AuthException(CODE_INVALID_OLD_PASSWORD, "旧密码错误");
    }
}
