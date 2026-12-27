package com.yxnp.controller;

import com.yxnp.common.ApiResponse;
import com.yxnp.dto.BuyerCartResponse;
import com.yxnp.dto.CartCheckoutRequest;
import com.yxnp.dto.CartCheckoutResponse;
import com.yxnp.dto.CartItemAddRequest;
import com.yxnp.dto.CartItemUpdateRequest;
import com.yxnp.log.OperationLog;
import com.yxnp.security.AuthSessionConstants;
import com.yxnp.security.LoginUser;
import com.yxnp.security.RequireRole;
import com.yxnp.service.BuyerCartService;
import javax.servlet.http.HttpSession;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestAttribute;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 采购商 Session 购物车及多商品结算接口，仅 Role=2 可访问。
 */
@RestController
@RequestMapping("/api/buyer/cart")
public class BuyerCartController {

    public static final String IDEMPOTENCY_KEY_HEADER = "Idempotency-Key";

    private final BuyerCartService buyerCartService;

    public BuyerCartController(BuyerCartService buyerCartService) {
        this.buyerCartService = buyerCartService;
    }

    @GetMapping
    @RequireRole(2)
    public ResponseEntity<ApiResponse<BuyerCartResponse>> getCart(
            @RequestAttribute(AuthSessionConstants.LOGIN_USER_ATTRIBUTE) LoginUser loginUser,
            HttpSession session) {
        return ResponseEntity.ok(ApiResponse.ok("购物车查询成功",
                buyerCartService.getCart(loginUser.getUserId(), session)));
    }

    @PostMapping("/items")
    @RequireRole(2)
    public ResponseEntity<ApiResponse<BuyerCartResponse>> addItem(
            @RequestAttribute(AuthSessionConstants.LOGIN_USER_ATTRIBUTE) LoginUser loginUser,
            HttpSession session, @RequestBody CartItemAddRequest request) {
        return ResponseEntity.ok(ApiResponse.ok("加入购物车成功",
                buyerCartService.addItem(loginUser.getUserId(), session, request)));
    }

    @PutMapping("/items/{supplyId}")
    @RequireRole(2)
    public ResponseEntity<ApiResponse<BuyerCartResponse>> updateItemQuantity(
            @RequestAttribute(AuthSessionConstants.LOGIN_USER_ATTRIBUTE) LoginUser loginUser,
            HttpSession session, @PathVariable Long supplyId,
            @RequestBody CartItemUpdateRequest request) {
        return ResponseEntity.ok(ApiResponse.ok("购物车商品数量修改成功",
                buyerCartService.updateItemQuantity(loginUser.getUserId(), session,
                        supplyId, request)));
    }

    @DeleteMapping("/items/{supplyId}")
    @RequireRole(2)
    public ResponseEntity<ApiResponse<BuyerCartResponse>> removeItem(
            @RequestAttribute(AuthSessionConstants.LOGIN_USER_ATTRIBUTE) LoginUser loginUser,
            HttpSession session, @PathVariable Long supplyId) {
        return ResponseEntity.ok(ApiResponse.ok("购物车商品删除成功",
                buyerCartService.removeItem(loginUser.getUserId(), session, supplyId)));
    }

    @DeleteMapping
    @RequireRole(2)
    public ResponseEntity<ApiResponse<BuyerCartResponse>> clearCart(
            @RequestAttribute(AuthSessionConstants.LOGIN_USER_ATTRIBUTE) LoginUser loginUser,
            HttpSession session) {
        return ResponseEntity.ok(ApiResponse.ok("购物车已清空",
                buyerCartService.clearCart(loginUser.getUserId(), session)));
    }

    @PostMapping("/checkout")
    @OperationLog(operationType = "ORDER_CHECKOUT", description = "购物车结算")
    @RequireRole(2)
    public ResponseEntity<ApiResponse<CartCheckoutResponse>> checkout(
            @RequestAttribute(AuthSessionConstants.LOGIN_USER_ATTRIBUTE) LoginUser loginUser,
            HttpSession session,
            @RequestHeader(value = IDEMPOTENCY_KEY_HEADER, required = false) String idempotencyKey,
            @RequestBody CartCheckoutRequest request) {
        CartCheckoutResponse result = buyerCartService.checkout(
                loginUser.getUserId(), session, idempotencyKey, request);
        return ResponseEntity.ok(ApiResponse.ok("购物车结算处理完成", result));
    }
}
