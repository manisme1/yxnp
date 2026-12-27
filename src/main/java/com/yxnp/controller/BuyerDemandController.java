package com.yxnp.controller;

import com.yxnp.common.ApiResponse;
import com.yxnp.dto.DemandCreateRequest;
import com.yxnp.dto.DemandPageResponse;
import com.yxnp.dto.DemandResponse;
import com.yxnp.dto.DemandUpdateRequest;
import com.yxnp.dto.BusinessUnreadCountResponse;
import com.yxnp.log.OperationLog;
import com.yxnp.security.AuthSessionConstants;
import com.yxnp.security.LoginUser;
import com.yxnp.security.RequireRole;
import com.yxnp.service.PurchaseDemandService;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestAttribute;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 采购商采购需求管理接口，仅采购商 Role=2 可访问。
 */
@RestController
@RequestMapping("/api/buyer/demands")
@RequireRole(2)
public class BuyerDemandController {

    private final PurchaseDemandService purchaseDemandService;

    public BuyerDemandController(PurchaseDemandService purchaseDemandService) {
        this.purchaseDemandService = purchaseDemandService;
    }

    @PostMapping
    @OperationLog(operationType = "DEMAND_CREATE", description = "发布采购需求")
    public ResponseEntity<ApiResponse<DemandResponse>> createDemand(
            @RequestAttribute(AuthSessionConstants.LOGIN_USER_ATTRIBUTE) LoginUser loginUser,
            @RequestBody DemandCreateRequest request) {
        DemandResponse result = purchaseDemandService.createDemand(
                loginUser.getUserId(), request);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.ok("采购需求发布成功", result));
    }

    @GetMapping
    public ResponseEntity<ApiResponse<DemandPageResponse>> getMyDemands(
            @RequestAttribute(AuthSessionConstants.LOGIN_USER_ATTRIBUTE) LoginUser loginUser,
            @RequestParam(required = false) Integer auditStatus,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "10") int pageSize) {
        DemandPageResponse result = purchaseDemandService.getBuyerDemands(
                loginUser.getUserId(), auditStatus, page, pageSize);
        return ResponseEntity.ok(ApiResponse.ok("采购需求列表查询成功", result));
    }

    @GetMapping("/{demandId}")
    public ResponseEntity<ApiResponse<DemandResponse>> getDemandDetail(
            @RequestAttribute(AuthSessionConstants.LOGIN_USER_ATTRIBUTE) LoginUser loginUser,
            @PathVariable Long demandId) {
        DemandResponse result = purchaseDemandService.getBuyerDemandDetail(
                loginUser.getUserId(), demandId);
        return ResponseEntity.ok(ApiResponse.ok("采购需求详情查询成功", result));
    }

    @PutMapping("/{demandId}")
    @OperationLog(operationType = "DEMAND_UPDATE", description = "修改采购需求")
    public ResponseEntity<ApiResponse<DemandResponse>> updateDemand(
            @RequestAttribute(AuthSessionConstants.LOGIN_USER_ATTRIBUTE) LoginUser loginUser,
            @PathVariable Long demandId,
            @RequestBody DemandUpdateRequest request) {
        DemandResponse result = purchaseDemandService.updateDemand(
                loginUser.getUserId(), demandId, request);
        return ResponseEntity.ok(ApiResponse.ok("采购需求修改成功", result));
    }

    @DeleteMapping("/{demandId}")
    @OperationLog(operationType = "DEMAND_DELETE", description = "删除采购需求")
    public ResponseEntity<ApiResponse<Void>> deleteDemand(
            @RequestAttribute(AuthSessionConstants.LOGIN_USER_ATTRIBUTE) LoginUser loginUser,
            @PathVariable Long demandId) {
        purchaseDemandService.deleteDemand(loginUser.getUserId(), demandId);
        return ResponseEntity.ok(ApiResponse.<Void>ok("采购需求删除成功", null));
    }

    @GetMapping("/approved-unread-count")
    public ResponseEntity<ApiResponse<BusinessUnreadCountResponse>> getApprovedUnreadCount(
            @RequestAttribute(AuthSessionConstants.LOGIN_USER_ATTRIBUTE) LoginUser loginUser) {
        long count = purchaseDemandService.getBuyerApprovedUnreadCount(loginUser.getUserId());
        return ResponseEntity.ok(ApiResponse.ok("采购需求审核通过未读数量查询成功",
                new BusinessUnreadCountResponse(count)));
    }

    @PostMapping("/approved-read")
    public ResponseEntity<ApiResponse<Void>> markApprovedUnreadAsRead(
            @RequestAttribute(AuthSessionConstants.LOGIN_USER_ATTRIBUTE) LoginUser loginUser) {
        purchaseDemandService.markBuyerApprovedUnreadAsRead(loginUser.getUserId());
        return ResponseEntity.ok(ApiResponse.<Void>ok("采购需求审核通过提示已读", null));
    }
}
