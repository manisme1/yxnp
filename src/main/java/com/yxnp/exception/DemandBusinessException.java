package com.yxnp.exception;

import org.springframework.http.HttpStatus;

/**
 * 采购需求业务异常，只携带对外安全的 HTTP 状态、错误码和提示信息。
 */
public class DemandBusinessException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    public static final String CODE_INVALID_REQUEST = "INVALID_REQUEST";

    public static final String CODE_DEMAND_NOT_FOUND = "DEMAND_NOT_FOUND";

    public static final String CODE_INVALID_DEMAND_TITLE = "INVALID_DEMAND_TITLE";

    public static final String CODE_INVALID_DEMAND_QUANTITY = "INVALID_DEMAND_QUANTITY";

    public static final String CODE_INVALID_DEMAND_PRICE = "INVALID_DEMAND_PRICE";

    public static final String CODE_INVALID_DEMAND_CATEGORY = "INVALID_DEMAND_CATEGORY";

    public static final String CODE_DEMAND_NOT_EDITABLE = "DEMAND_NOT_EDITABLE";

    public static final String CODE_DEMAND_ALREADY_AUDITED = "DEMAND_ALREADY_AUDITED";

    public static final String CODE_DEMAND_AUDIT_REMARK_REQUIRED =
            "DEMAND_AUDIT_REMARK_REQUIRED";

    public static final String CODE_DEMAND_WITHDRAW_NOT_ALLOWED =
            "DEMAND_WITHDRAW_NOT_ALLOWED";

    private final HttpStatus status;

    private final String code;

    private DemandBusinessException(HttpStatus status, String code, String message) {
        super(message);
        this.status = status;
        this.code = code;
    }

    public static DemandBusinessException invalidRequest(String message) {
        return new DemandBusinessException(HttpStatus.BAD_REQUEST, CODE_INVALID_REQUEST,
                message);
    }

    public static DemandBusinessException demandNotFound() {
        return new DemandBusinessException(HttpStatus.NOT_FOUND, CODE_DEMAND_NOT_FOUND,
                "采购需求不存在");
    }

    public static DemandBusinessException invalidTitle(String message) {
        return new DemandBusinessException(HttpStatus.BAD_REQUEST, CODE_INVALID_DEMAND_TITLE,
                message);
    }

    public static DemandBusinessException invalidQuantity(String message) {
        return new DemandBusinessException(HttpStatus.BAD_REQUEST,
                CODE_INVALID_DEMAND_QUANTITY, message);
    }

    public static DemandBusinessException invalidPrice(String message) {
        return new DemandBusinessException(HttpStatus.BAD_REQUEST, CODE_INVALID_DEMAND_PRICE,
                message);
    }

    public static DemandBusinessException invalidCategory(String message) {
        return new DemandBusinessException(HttpStatus.BAD_REQUEST,
                CODE_INVALID_DEMAND_CATEGORY, message);
    }

    public static DemandBusinessException demandNotEditable() {
        return new DemandBusinessException(HttpStatus.CONFLICT, CODE_DEMAND_NOT_EDITABLE,
                "仅待审核采购需求可修改");
    }

    public static DemandBusinessException demandAlreadyAudited() {
        return new DemandBusinessException(HttpStatus.CONFLICT,
                CODE_DEMAND_ALREADY_AUDITED, "采购需求已经审核");
    }

    public static DemandBusinessException auditRemarkRequired() {
        return new DemandBusinessException(HttpStatus.BAD_REQUEST,
                CODE_DEMAND_AUDIT_REMARK_REQUIRED, "审核驳回时必须填写审核备注");
    }

    public static DemandBusinessException withdrawNotAllowed() {
        return new DemandBusinessException(HttpStatus.CONFLICT,
                CODE_DEMAND_WITHDRAW_NOT_ALLOWED, "仅待审核采购需求可撤回");
    }

    public HttpStatus getStatus() {
        return status;
    }

    public String getCode() {
        return code;
    }
}
