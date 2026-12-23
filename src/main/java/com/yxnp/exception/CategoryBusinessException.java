package com.yxnp.exception;

import org.springframework.http.HttpStatus;

/**
 * 分类管理业务异常，只携带对外安全的 HTTP 状态、错误码和提示信息。
 */
public class CategoryBusinessException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    public static final String CODE_INVALID_REQUEST = "INVALID_REQUEST";

    public static final String CODE_CATEGORY_NOT_FOUND = "CATEGORY_NOT_FOUND";

    public static final String CODE_CATEGORY_NAME_ALREADY_EXISTS =
            "CATEGORY_NAME_ALREADY_EXISTS";

    private final HttpStatus status;

    private final String code;

    private CategoryBusinessException(HttpStatus status, String code, String message) {
        super(message);
        this.status = status;
        this.code = code;
    }

    public static CategoryBusinessException invalidRequest(String message) {
        return new CategoryBusinessException(HttpStatus.BAD_REQUEST,
                CODE_INVALID_REQUEST, message);
    }

    public static CategoryBusinessException categoryNotFound() {
        return new CategoryBusinessException(HttpStatus.NOT_FOUND,
                CODE_CATEGORY_NOT_FOUND, "分类不存在");
    }

    public static CategoryBusinessException categoryNameAlreadyExists() {
        return new CategoryBusinessException(HttpStatus.CONFLICT,
                CODE_CATEGORY_NAME_ALREADY_EXISTS, "分类名称已存在");
    }

    public HttpStatus getStatus() {
        return status;
    }

    public String getCode() {
        return code;
    }
}
