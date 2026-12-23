package com.yxnp.exception;

import org.springframework.http.HttpStatus;

/**
 * 管理员用户管理业务异常，只携带对外安全的 HTTP 状态、错误码和提示信息。
 */
public class AdminUserBusinessException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    public static final String CODE_INVALID_REQUEST = "INVALID_REQUEST";

    public static final String CODE_UNAUTHENTICATED = "UNAUTHENTICATED";

    public static final String CODE_ACCOUNT_DISABLED = "ACCOUNT_DISABLED";

    public static final String CODE_FORBIDDEN_ROLE = "FORBIDDEN_ROLE";

    public static final String CODE_USER_NOT_FOUND = "USER_NOT_FOUND";

    public static final String CODE_CANNOT_DISABLE_SELF = "CANNOT_DISABLE_SELF";

    public static final String CODE_CANNOT_MANAGE_ADMIN = "CANNOT_MANAGE_ADMIN";

    private final HttpStatus status;

    private final String code;

    private AdminUserBusinessException(HttpStatus status, String code, String message) {
        super(message);
        this.status = status;
        this.code = code;
    }

    public static AdminUserBusinessException invalidRequest(String message) {
        return new AdminUserBusinessException(HttpStatus.BAD_REQUEST, CODE_INVALID_REQUEST, message);
    }

    public static AdminUserBusinessException unauthorized() {
        return new AdminUserBusinessException(HttpStatus.UNAUTHORIZED, CODE_UNAUTHENTICATED,
                "未登录或登录状态已失效，请重新登录");
    }

    public static AdminUserBusinessException accountDisabled() {
        return new AdminUserBusinessException(HttpStatus.FORBIDDEN, CODE_ACCOUNT_DISABLED,
                "账号已被禁用，无法继续访问");
    }

    public static AdminUserBusinessException forbiddenRole() {
        return new AdminUserBusinessException(HttpStatus.FORBIDDEN, CODE_FORBIDDEN_ROLE,
                "无权限访问该资源");
    }

    public static AdminUserBusinessException userNotFound() {
        return new AdminUserBusinessException(HttpStatus.NOT_FOUND, CODE_USER_NOT_FOUND,
                "用户不存在");
    }

    public static AdminUserBusinessException cannotDisableSelf() {
        return new AdminUserBusinessException(HttpStatus.CONFLICT, CODE_CANNOT_DISABLE_SELF,
                "管理员不能修改自己的账户状态");
    }

    public static AdminUserBusinessException cannotManageAdmin() {
        return new AdminUserBusinessException(HttpStatus.CONFLICT, CODE_CANNOT_MANAGE_ADMIN,
                "不能通过该功能管理管理员账户");
    }

    public HttpStatus getStatus() {
        return status;
    }

    public String getCode() {
        return code;
    }
}
