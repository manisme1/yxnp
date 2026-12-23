package com.yxnp.exception;

import org.springframework.http.HttpStatus;

/**
 * 订单业务异常，只携带对外安全的 HTTP 状态、错误码和提示信息。
 */
public class OrderBusinessException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    public static final String CODE_INVALID_REQUEST = "INVALID_REQUEST";

    public static final String CODE_IDEMPOTENCY_KEY_REQUIRED = "IDEMPOTENCY_KEY_REQUIRED";

    public static final String CODE_UNAUTHENTICATED = "UNAUTHENTICATED";

    public static final String CODE_ACCOUNT_DISABLED = "ACCOUNT_DISABLED";

    public static final String CODE_FORBIDDEN_ROLE = "FORBIDDEN_ROLE";

    public static final String CODE_SUPPLY_NOT_FOUND = "SUPPLY_NOT_FOUND";

    public static final String CODE_SUPPLY_NOT_AVAILABLE = "SUPPLY_NOT_AVAILABLE";

    public static final String CODE_SUPPLY_STOCK_INSUFFICIENT = "SUPPLY_STOCK_INSUFFICIENT";

    public static final String CODE_SELF_PURCHASE_NOT_ALLOWED = "SELF_PURCHASE_NOT_ALLOWED";

    public static final String CODE_IDEMPOTENCY_CONFLICT = "IDEMPOTENCY_CONFLICT";

    public static final String CODE_CHECKOUT_IN_PROGRESS = "CHECKOUT_IN_PROGRESS";

    public static final String CODE_ORDER_NUMBER_CONFLICT = "ORDER_NUMBER_CONFLICT";

    public static final String CODE_AMOUNT_OUT_OF_RANGE = "AMOUNT_OUT_OF_RANGE";

    public static final String CODE_ORDER_NOT_FOUND = "ORDER_NOT_FOUND";

    public static final String CODE_ORDER_ACCESS_DENIED = "ORDER_ACCESS_DENIED";

    public static final String CODE_ORDER_ALREADY_CONFIRMED = "ORDER_ALREADY_CONFIRMED";

    public static final String CODE_ORDER_ALREADY_SHIPPED = "ORDER_ALREADY_SHIPPED";

    public static final String CODE_ORDER_ALREADY_RECEIVED = "ORDER_ALREADY_RECEIVED";

    public static final String CODE_ORDER_NOT_PAID = "ORDER_NOT_PAID";

    public static final String CODE_ORDER_ALREADY_PAID = "ORDER_ALREADY_PAID";

    public static final String CODE_ORDER_STATUS_CONFLICT = "ORDER_STATUS_CONFLICT";

    private final HttpStatus status;

    private final String code;

    private OrderBusinessException(HttpStatus status, String code, String message) {
        super(message);
        this.status = status;
        this.code = code;
    }

    public static OrderBusinessException badRequest(String code, String message) {
        return new OrderBusinessException(HttpStatus.BAD_REQUEST, code, message);
    }

    public static OrderBusinessException unauthorized() {
        return new OrderBusinessException(HttpStatus.UNAUTHORIZED, CODE_UNAUTHENTICATED,
                "未登录或登录状态已失效，请重新登录");
    }

    public static OrderBusinessException accountDisabled() {
        return new OrderBusinessException(HttpStatus.FORBIDDEN, CODE_ACCOUNT_DISABLED,
                "账号已被禁用，无法继续访问");
    }

    public static OrderBusinessException forbiddenRole() {
        return new OrderBusinessException(HttpStatus.FORBIDDEN, CODE_FORBIDDEN_ROLE,
                "无权限访问该资源");
    }

    public static OrderBusinessException forbiddenOrder() {
        return new OrderBusinessException(HttpStatus.FORBIDDEN, CODE_ORDER_ACCESS_DENIED,
                "无权访问该订单");
    }

    public static OrderBusinessException orderNotPaid() {
        return new OrderBusinessException(HttpStatus.CONFLICT, CODE_ORDER_NOT_PAID,
                "订单尚未支付，不能发货");
    }

    public static OrderBusinessException orderAlreadyPaid() {
        return new OrderBusinessException(HttpStatus.CONFLICT, CODE_ORDER_ALREADY_PAID,
                "订单已支付，请勿重复支付");
    }

    public static OrderBusinessException notFound(String code, String message) {
        return new OrderBusinessException(HttpStatus.NOT_FOUND, code, message);
    }

    public static OrderBusinessException conflict(String code, String message) {
        return new OrderBusinessException(HttpStatus.CONFLICT, code, message);
    }

    public static OrderBusinessException supplyStockInsufficient() {
        return new OrderBusinessException(HttpStatus.CONFLICT, CODE_SUPPLY_STOCK_INSUFFICIENT,
                "商品库存不足，请减少购买数量后重试");
    }

    public HttpStatus getStatus() {
        return status;
    }

    public String getCode() {
        return code;
    }
}
