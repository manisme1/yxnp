package com.yxnp.controller;

import com.yxnp.common.ApiResponse;
import com.yxnp.dto.OrderCreateRequest;
import com.yxnp.dto.OrderCreateResult;
import com.yxnp.dto.OrderDetailResponse;
import com.yxnp.security.AuthSessionConstants;
import com.yxnp.security.LoginUser;
import com.yxnp.security.RequireRole;
import com.yxnp.service.VirtualOrderService;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestAttribute;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 采购商创建单商品订单接口。
 * 当前只提供创建订单，后续状态流转接口不在本阶段实现范围。
 */
@RestController
@RequestMapping("/api/orders")
public class VirtualOrderController {

    public static final String IDEMPOTENCY_KEY_HEADER = "Idempotency-Key";

    private final VirtualOrderService virtualOrderService;

    public VirtualOrderController(VirtualOrderService virtualOrderService) {
        this.virtualOrderService = virtualOrderService;
    }

    @PostMapping
    @RequireRole(2)
    public ResponseEntity<ApiResponse<OrderDetailResponse>> createOrder(
            @RequestAttribute(AuthSessionConstants.LOGIN_USER_ATTRIBUTE) LoginUser loginUser,
            @RequestHeader(value = IDEMPOTENCY_KEY_HEADER, required = false) String idempotencyKey,
            @RequestBody OrderCreateRequest request) {
        OrderCreateResult result = virtualOrderService.createOrder(
                loginUser.getUserId(), idempotencyKey, request);
        HttpStatus status = result.isReplayed() ? HttpStatus.OK : HttpStatus.CREATED;
        String message = result.isReplayed() ? "订单已创建，返回原订单" : "订单创建成功";
        return ResponseEntity.status(status).body(ApiResponse.ok(message, result.getOrder()));
    }
}
