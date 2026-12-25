package com.yxnp.exception;

import org.springframework.http.HttpStatus;

/**
 * 聊天基础能力业务异常。统一携带 HTTP 状态、可公开错误码和用户可读提示。
 */
public class ChatBusinessException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    public static final String CODE_INVALID_REQUEST = "INVALID_REQUEST";

    public static final String CODE_USER_NOT_AVAILABLE = "CHAT_USER_NOT_AVAILABLE";

    public static final String CODE_CONVERSATION_NOT_FOUND = "CHAT_CONVERSATION_NOT_FOUND";

    public static final String CODE_CONVERSATION_FORBIDDEN = "CHAT_CONVERSATION_FORBIDDEN";

    public static final String CODE_ROLE_NOT_ALLOWED = "CHAT_ROLE_NOT_ALLOWED";

    public static final String CODE_SUPPLY_NOT_AVAILABLE = "CHAT_SUPPLY_NOT_AVAILABLE";

    private final HttpStatus status;

    private final String code;

    private ChatBusinessException(HttpStatus status, String code, String message) {
        super(message);
        this.status = status;
        this.code = code;
    }

    public static ChatBusinessException invalidRequest(String message) {
        return new ChatBusinessException(HttpStatus.BAD_REQUEST, CODE_INVALID_REQUEST, message);
    }

    public static ChatBusinessException userNotAvailable() {
        return new ChatBusinessException(
                HttpStatus.NOT_FOUND, CODE_USER_NOT_AVAILABLE, "会话用户不存在或不可用");
    }

    public static ChatBusinessException conversationNotFound() {
        return new ChatBusinessException(
                HttpStatus.NOT_FOUND, CODE_CONVERSATION_NOT_FOUND, "聊天会话不存在");
    }

    public static ChatBusinessException conversationForbidden() {
        return new ChatBusinessException(
                HttpStatus.FORBIDDEN, CODE_CONVERSATION_FORBIDDEN, "无权访问该聊天会话");
    }

    public static ChatBusinessException roleNotAllowed(String message) {
        return new ChatBusinessException(HttpStatus.FORBIDDEN, CODE_ROLE_NOT_ALLOWED, message);
    }

    public static ChatBusinessException supplyNotAvailable() {
        return new ChatBusinessException(
                HttpStatus.NOT_FOUND, CODE_SUPPLY_NOT_AVAILABLE, "商品不存在或暂不可发送");
    }

    public HttpStatus getStatus() {
        return status;
    }

    public String getCode() {
        return code;
    }
}
