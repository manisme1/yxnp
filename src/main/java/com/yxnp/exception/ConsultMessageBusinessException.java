package com.yxnp.exception;

import org.springframework.http.HttpStatus;

/**
 * 咨询消息业务异常，只携带对外安全的 HTTP 状态、错误码和提示信息。
 */
public class ConsultMessageBusinessException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    public static final String CODE_INVALID_REQUEST = "INVALID_REQUEST";

    public static final String CODE_MESSAGE_NOT_FOUND = "CONSULT_MESSAGE_NOT_FOUND";

    public static final String CODE_SUPPLY_NOT_AVAILABLE = "CONSULT_SUPPLY_NOT_AVAILABLE";

    public static final String CODE_INVALID_CONTENT = "INVALID_CONSULT_CONTENT";

    public static final String CODE_ALREADY_REPLIED = "CONSULT_MESSAGE_ALREADY_REPLIED";

    private final HttpStatus status;

    private final String code;

    private ConsultMessageBusinessException(HttpStatus status, String code, String message) {
        super(message);
        this.status = status;
        this.code = code;
    }

    public static ConsultMessageBusinessException invalidRequest(String message) {
        return new ConsultMessageBusinessException(HttpStatus.BAD_REQUEST,
                CODE_INVALID_REQUEST, message);
    }

    public static ConsultMessageBusinessException messageNotFound() {
        return new ConsultMessageBusinessException(HttpStatus.NOT_FOUND,
                CODE_MESSAGE_NOT_FOUND, "咨询消息不存在");
    }

    public static ConsultMessageBusinessException supplyNotAvailable() {
        return new ConsultMessageBusinessException(HttpStatus.NOT_FOUND,
                CODE_SUPPLY_NOT_AVAILABLE, "供应信息不存在或不可咨询");
    }

    public static ConsultMessageBusinessException invalidContent(String message) {
        return new ConsultMessageBusinessException(HttpStatus.BAD_REQUEST,
                CODE_INVALID_CONTENT, message);
    }

    public static ConsultMessageBusinessException alreadyReplied() {
        return new ConsultMessageBusinessException(HttpStatus.CONFLICT,
                CODE_ALREADY_REPLIED, "咨询消息已经回复");
    }

    public HttpStatus getStatus() {
        return status;
    }

    public String getCode() {
        return code;
    }
}
