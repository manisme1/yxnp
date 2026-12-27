package com.yxnp.controller;

import com.yxnp.common.ApiResponse;
import com.yxnp.dto.AdminOrderPageResponse;
import com.yxnp.dto.AdminOrderResponse;
import com.yxnp.dto.OrderCreateRequest;
import com.yxnp.dto.OrderCreateResult;
import com.yxnp.dto.OrderDetailResponse;
import com.yxnp.dto.OrderPageResponse;
import com.yxnp.dto.BusinessUnreadCountResponse;
import com.yxnp.log.OperationLog;
import com.yxnp.security.AuthSessionConstants;
import com.yxnp.security.LoginUser;
import com.yxnp.security.RequireRole;
import com.yxnp.service.VirtualOrderService;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestAttribute;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 单商品订单的创建、查询、确认、发货和收货接口。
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
    @OperationLog(operationType = "ORDER_CREATE", description = "创建订单")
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

    @GetMapping("/my")
    @RequireRole(2)
    public ResponseEntity<ApiResponse<OrderPageResponse>> getMyOrders(
            @RequestAttribute(AuthSessionConstants.LOGIN_USER_ATTRIBUTE) LoginUser loginUser,
            @RequestParam(required = false) Integer status,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "10") int pageSize,
            @RequestParam(required = false) String sort) {
        OrderPageResponse result = virtualOrderService.getMyOrders(
                loginUser.getUserId(), status, page, pageSize, sort);
        return ResponseEntity.ok(ApiResponse.ok("订单列表查询成功", result));
    }

    @GetMapping("/my/shipped")
    @RequireRole(2)
    public ResponseEntity<ApiResponse<OrderPageResponse>> getMyShippedOrders(
            @RequestAttribute(AuthSessionConstants.LOGIN_USER_ATTRIBUTE) LoginUser loginUser,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "10") int pageSize,
            @RequestParam(required = false) String sort) {
        OrderPageResponse result = virtualOrderService.getBuyerShippedOrders(
                loginUser.getUserId(), page, pageSize, sort);
        return ResponseEntity.ok(ApiResponse.ok("采购商已发货订单查询成功", result));
    }

    @GetMapping("/farmer")
    @RequireRole(1)
    public ResponseEntity<ApiResponse<OrderPageResponse>> getFarmerOrders(
            @RequestAttribute(AuthSessionConstants.LOGIN_USER_ATTRIBUTE) LoginUser loginUser,
            @RequestParam(required = false) Integer status,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "10") int pageSize,
            @RequestParam(required = false) String sort) {
        OrderPageResponse result = virtualOrderService.getFarmerOrders(
                loginUser.getUserId(), status, page, pageSize, sort);
        return ResponseEntity.ok(ApiResponse.ok("农户订单列表查询成功", result));
    }

    @GetMapping("/farmer/shipping")
    @RequireRole(1)
    public ResponseEntity<ApiResponse<OrderPageResponse>> getFarmerShippingOrders(
            @RequestAttribute(AuthSessionConstants.LOGIN_USER_ATTRIBUTE) LoginUser loginUser,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "10") int pageSize,
            @RequestParam(required = false) String sort) {
        OrderPageResponse result = virtualOrderService.getFarmerShippingOrders(
                loginUser.getUserId(), page, pageSize, sort);
        return ResponseEntity.ok(ApiResponse.ok("农户待发货订单查询成功", result));
    }

    @GetMapping("/farmer/completed-unread-count")
    @RequireRole(1)
    public ResponseEntity<ApiResponse<BusinessUnreadCountResponse>> getFarmerCompletedUnreadCount(
            @RequestAttribute(AuthSessionConstants.LOGIN_USER_ATTRIBUTE) LoginUser loginUser) {
        long count = virtualOrderService.getFarmerCompletedUnreadCount(loginUser.getUserId());
        return ResponseEntity.ok(ApiResponse.ok("农户已完成订单未读数量查询成功",
                new BusinessUnreadCountResponse(count)));
    }

    @PostMapping("/farmer/completed-read")
    @RequireRole(1)
    public ResponseEntity<ApiResponse<Void>> markFarmerCompletedUnreadAsRead(
            @RequestAttribute(AuthSessionConstants.LOGIN_USER_ATTRIBUTE) LoginUser loginUser) {
        virtualOrderService.markFarmerCompletedUnreadAsRead(loginUser.getUserId());
        return ResponseEntity.ok(ApiResponse.<Void>ok("农户已完成订单提示已读", null));
    }

    @GetMapping("/admin")
    @RequireRole(3)
    public ResponseEntity<ApiResponse<AdminOrderPageResponse>> getAdminOrders(
            @RequestAttribute(AuthSessionConstants.LOGIN_USER_ATTRIBUTE) LoginUser loginUser,
            @RequestParam(required = false) Integer status,
            @RequestParam(required = false) String orderNo,
            @RequestParam(required = false) Long buyerId,
            @RequestParam(required = false) Long farmerId,
            @RequestParam(required = false) Integer payStatus,
            @RequestParam(required = false) String startTime,
            @RequestParam(required = false) String endTime,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "10") int pageSize,
            @RequestParam(required = false) String sort) {
        AdminOrderPageResponse result = virtualOrderService.getAdminOrders(
                loginUser.getUserId(), status, orderNo, buyerId, farmerId, payStatus,
                startTime, endTime, page, pageSize, sort);
        return ResponseEntity.ok(ApiResponse.ok("管理员订单列表查询成功", result));
    }

    @GetMapping("/admin/{orderId}")
    @RequireRole(3)
    public ResponseEntity<ApiResponse<AdminOrderResponse>> getAdminOrderDetail(
            @RequestAttribute(AuthSessionConstants.LOGIN_USER_ATTRIBUTE) LoginUser loginUser,
            @PathVariable Long orderId) {
        AdminOrderResponse result = virtualOrderService.getAdminOrderDetail(
                loginUser.getUserId(), orderId);
        return ResponseEntity.ok(ApiResponse.ok("管理员订单详情查询成功", result));
    }

    @GetMapping("/{orderId}")
    @RequireRole({1, 2, 3})
    public ResponseEntity<ApiResponse<OrderDetailResponse>> getOrderDetail(
            @RequestAttribute(AuthSessionConstants.LOGIN_USER_ATTRIBUTE) LoginUser loginUser,
            @PathVariable Long orderId) {
        OrderDetailResponse result = virtualOrderService.getOrderDetail(
                loginUser.getUserId(), orderId);
        return ResponseEntity.ok(ApiResponse.ok("订单详情查询成功", result));
    }

    @PostMapping("/{orderId}/confirm")
    @OperationLog(operationType = "ORDER_CONFIRM", description = "确认订单")
    @RequireRole(1)
    public ResponseEntity<ApiResponse<OrderDetailResponse>> confirmOrder(
            @RequestAttribute(AuthSessionConstants.LOGIN_USER_ATTRIBUTE) LoginUser loginUser,
            @PathVariable Long orderId) {
        OrderDetailResponse result = virtualOrderService.confirmOrder(
                loginUser.getUserId(), orderId);
        return ResponseEntity.ok(ApiResponse.ok("订单确认成功", result));
    }

    @PostMapping("/{orderId}/pay")
    @OperationLog(operationType = "ORDER_PAY", description = "支付订单")
    @RequireRole(2)
    public ResponseEntity<ApiResponse<OrderDetailResponse>> payOrder(
            @RequestAttribute(AuthSessionConstants.LOGIN_USER_ATTRIBUTE) LoginUser loginUser,
            @PathVariable Long orderId) {
        OrderDetailResponse result = virtualOrderService.payOrder(loginUser.getUserId(), orderId);
        return ResponseEntity.ok(ApiResponse.ok("订单支付成功", result));
    }

    @PostMapping("/{orderId}/ship")
    @OperationLog(operationType = "ORDER_SHIP", description = "订单发货")
    @RequireRole(1)
    public ResponseEntity<ApiResponse<OrderDetailResponse>> shipOrder(
            @RequestAttribute(AuthSessionConstants.LOGIN_USER_ATTRIBUTE) LoginUser loginUser,
            @PathVariable Long orderId) {
        OrderDetailResponse result = virtualOrderService.shipOrder(
                loginUser.getUserId(), orderId);
        return ResponseEntity.ok(ApiResponse.ok("订单发货成功", result));
    }

    @PostMapping("/{orderId}/receive")
    @OperationLog(operationType = "ORDER_RECEIVE", description = "确认收货")
    @RequireRole(2)
    public ResponseEntity<ApiResponse<OrderDetailResponse>> receiveOrder(
            @RequestAttribute(AuthSessionConstants.LOGIN_USER_ATTRIBUTE) LoginUser loginUser,
            @PathVariable Long orderId) {
        OrderDetailResponse result = virtualOrderService.receiveOrder(
                loginUser.getUserId(), orderId);
        return ResponseEntity.ok(ApiResponse.ok("订单收货成功", result));
    }
}
