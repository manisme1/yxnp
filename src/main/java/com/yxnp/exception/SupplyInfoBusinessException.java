package com.yxnp.exception;

import org.springframework.http.HttpStatus;

/**
 * 供应信息管理业务异常，只携带对外安全的 HTTP 状态、错误码和提示信息。
 */
public class SupplyInfoBusinessException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    public static final String CODE_INVALID_REQUEST = "INVALID_REQUEST";

    public static final String CODE_UNAUTHENTICATED = "UNAUTHENTICATED";

    public static final String CODE_ACCOUNT_DISABLED = "ACCOUNT_DISABLED";

    public static final String CODE_FORBIDDEN_ROLE = "FORBIDDEN_ROLE";

    public static final String CODE_CATEGORY_NOT_AVAILABLE = "CATEGORY_NOT_AVAILABLE";

    public static final String CODE_SUPPLY_NOT_FOUND = "SUPPLY_NOT_FOUND";

    public static final String CODE_SUPPLY_ACCESS_DENIED = "SUPPLY_ACCESS_DENIED";

    public static final String CODE_SUPPLY_NOT_APPROVED = "SUPPLY_NOT_APPROVED";

    public static final String CODE_SUPPLY_ALREADY_AUDITED = "SUPPLY_ALREADY_AUDITED";

    public static final String CODE_SUPPLY_IN_USE = "SUPPLY_IN_USE";

    public static final String CODE_SUPPLY_ON_SHELF = "SUPPLY_ON_SHELF";

    public static final String CODE_CART_ITEM_NOT_FOUND = "CART_ITEM_NOT_FOUND";

    public static final String CODE_IMAGE_STORAGE_FAILED = "IMAGE_STORAGE_FAILED";

    private final HttpStatus status;

    private final String code;

    private SupplyInfoBusinessException(HttpStatus status, String code, String message) {
        super(message);
        this.status = status;
        this.code = code;
    }

    public static SupplyInfoBusinessException invalidRequest(String message) {
        return new SupplyInfoBusinessException(HttpStatus.BAD_REQUEST,
                CODE_INVALID_REQUEST, message);
    }

    public static SupplyInfoBusinessException categoryNotAvailable() {
        return new SupplyInfoBusinessException(HttpStatus.BAD_REQUEST,
                CODE_CATEGORY_NOT_AVAILABLE, "商品分类不存在或已停用");
    }

    public static SupplyInfoBusinessException unauthorized() {
        return new SupplyInfoBusinessException(HttpStatus.UNAUTHORIZED,
                CODE_UNAUTHENTICATED, "未登录或登录状态已失效，请重新登录");
    }

    public static SupplyInfoBusinessException accountDisabled() {
        return new SupplyInfoBusinessException(HttpStatus.FORBIDDEN,
                CODE_ACCOUNT_DISABLED, "账号已被禁用，无法继续访问");
    }

    public static SupplyInfoBusinessException forbiddenRole() {
        return new SupplyInfoBusinessException(HttpStatus.FORBIDDEN,
                CODE_FORBIDDEN_ROLE, "无权限访问该资源");
    }

    public static SupplyInfoBusinessException supplyNotFound() {
        return new SupplyInfoBusinessException(HttpStatus.NOT_FOUND,
                CODE_SUPPLY_NOT_FOUND, "供应信息不存在");
    }

    public static SupplyInfoBusinessException accessDenied() {
        return new SupplyInfoBusinessException(HttpStatus.FORBIDDEN,
                CODE_SUPPLY_ACCESS_DENIED, "无权访问该供应信息");
    }

    public static SupplyInfoBusinessException notApproved() {
        return new SupplyInfoBusinessException(HttpStatus.CONFLICT,
                CODE_SUPPLY_NOT_APPROVED, "仅审核通过的供应信息可以上架或下架");
    }

    public static SupplyInfoBusinessException alreadyAudited() {
        return new SupplyInfoBusinessException(HttpStatus.CONFLICT,
                CODE_SUPPLY_ALREADY_AUDITED, "该供应信息已审核，请勿重复审核");
    }

    public static SupplyInfoBusinessException supplyInUse() {
        return new SupplyInfoBusinessException(HttpStatus.CONFLICT,
                CODE_SUPPLY_IN_USE, "供应信息已被订单、虚拟订单明细或旧咨询记录引用，无法删除");
    }

    public static SupplyInfoBusinessException supplyOnShelf() {
        return new SupplyInfoBusinessException(HttpStatus.CONFLICT,
                CODE_SUPPLY_ON_SHELF, "已上架的供应信息不能删除，请先下架后再试");
    }

    public static SupplyInfoBusinessException cartItemNotFound() {
        return new SupplyInfoBusinessException(HttpStatus.NOT_FOUND,
                CODE_CART_ITEM_NOT_FOUND, "购物车中不存在该商品");
    }

    public static SupplyInfoBusinessException imageStorageFailed() {
        return new SupplyInfoBusinessException(HttpStatus.INTERNAL_SERVER_ERROR,
                CODE_IMAGE_STORAGE_FAILED, "图片保存失败，请稍后重试");
    }

    public HttpStatus getStatus() {
        return status;
    }

    public String getCode() {
        return code;
    }
}
