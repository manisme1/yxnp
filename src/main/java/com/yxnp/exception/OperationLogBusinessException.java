package com.yxnp.exception;

import org.springframework.http.HttpStatus;

/**
 * 操作日志查询业务异常，只携带对外安全的 HTTP 状态、错误码和提示信息。
 */
public class OperationLogBusinessException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    public static final String CODE_INVALID_REQUEST = "INVALID_REQUEST";

    private final HttpStatus status;

    private final String code;

    private OperationLogBusinessException(HttpStatus status, String code, String message) {
        super(message);
        this.status = status;
        this.code = code;
    }

    public static OperationLogBusinessException invalidRequest(String message) {
        return new OperationLogBusinessException(HttpStatus.BAD_REQUEST,
                CODE_INVALID_REQUEST, message);
    }

    public HttpStatus getStatus() {
        return status;
    }

    public String getCode() {
        return code;
    }
}
