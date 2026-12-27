package com.yxnp.controller;

import com.yxnp.common.ApiResponse;
import com.yxnp.dto.SupplyInfoCreateRequest;
import com.yxnp.dto.SupplyInfoPageResponse;
import com.yxnp.dto.SupplyInfoResponse;
import com.yxnp.dto.SupplyInfoUpdateRequest;
import com.yxnp.dto.UpdateShelfStatusRequest;
import com.yxnp.dto.UpdateStockRequest;
import com.yxnp.log.OperationLog;
import com.yxnp.security.AuthSessionConstants;
import com.yxnp.security.LoginUser;
import com.yxnp.security.RequireRole;
import com.yxnp.service.SupplyInfoService;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestAttribute;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 农户供应信息管理接口，仅农户 Role=1 可访问。
 */
@RestController
@RequestMapping("/api/farmer/supplies")
public class SupplyInfoController {

    private final SupplyInfoService supplyInfoService;

    public SupplyInfoController(SupplyInfoService supplyInfoService) {
        this.supplyInfoService = supplyInfoService;
    }

    @PostMapping
    @OperationLog(operationType = "SUPPLY_CREATE", description = "发布供应信息")
    @RequireRole(1)
    public ResponseEntity<ApiResponse<SupplyInfoResponse>> createSupply(
            @RequestAttribute(AuthSessionConstants.LOGIN_USER_ATTRIBUTE) LoginUser loginUser,
            @RequestBody SupplyInfoCreateRequest request) {
        SupplyInfoResponse result = supplyInfoService.createSupply(loginUser.getUserId(), request);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.ok("供应信息发布成功", result));
    }

    @GetMapping
    @RequireRole(1)
    public ResponseEntity<ApiResponse<SupplyInfoPageResponse>> getFarmerSupplies(
            @RequestAttribute(AuthSessionConstants.LOGIN_USER_ATTRIBUTE) LoginUser loginUser,
            @RequestParam(required = false) Integer auditStatus,
            @RequestParam(required = false) Integer shelfStatus,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "10") int pageSize) {
        SupplyInfoPageResponse result = supplyInfoService.getFarmerSupplies(
                loginUser.getUserId(), auditStatus, shelfStatus, page, pageSize);
        return ResponseEntity.ok(ApiResponse.ok("供应信息列表查询成功", result));
    }

    @GetMapping("/{supplyId}")
    @RequireRole(1)
    public ResponseEntity<ApiResponse<SupplyInfoResponse>> getFarmerSupplyDetail(
            @RequestAttribute(AuthSessionConstants.LOGIN_USER_ATTRIBUTE) LoginUser loginUser,
            @PathVariable Long supplyId) {
        SupplyInfoResponse result = supplyInfoService.getFarmerSupplyDetail(
                loginUser.getUserId(), supplyId);
        return ResponseEntity.ok(ApiResponse.ok("供应信息详情查询成功", result));
    }

    @PutMapping("/{supplyId}")
    @OperationLog(operationType = "SUPPLY_UPDATE", description = "修改供应信息")
    @RequireRole(1)
    public ResponseEntity<ApiResponse<SupplyInfoResponse>> updateSupply(
            @RequestAttribute(AuthSessionConstants.LOGIN_USER_ATTRIBUTE) LoginUser loginUser,
            @PathVariable Long supplyId,
            @RequestBody SupplyInfoUpdateRequest request) {
        SupplyInfoResponse result = supplyInfoService.updateSupply(
                loginUser.getUserId(), supplyId, request);
        return ResponseEntity.ok(ApiResponse.ok("供应信息修改成功", result));
    }

    @DeleteMapping("/{supplyId}")
    @OperationLog(operationType = "SUPPLY_DELETE", description = "删除供应信息")
    @RequireRole(1)
    public ResponseEntity<ApiResponse<Void>> deleteSupply(
            @RequestAttribute(AuthSessionConstants.LOGIN_USER_ATTRIBUTE) LoginUser loginUser,
            @PathVariable Long supplyId) {
        supplyInfoService.deleteSupply(loginUser.getUserId(), supplyId);
        return ResponseEntity.ok(ApiResponse.ok("供应信息删除成功", null));
    }

    @PatchMapping("/{supplyId}/shelf-status")
    @OperationLog(operationType = "SUPPLY_SHELF_CHANGE", description = "修改供应上下架状态")
    @RequireRole(1)
    public ResponseEntity<ApiResponse<SupplyInfoResponse>> updateShelfStatus(
            @RequestAttribute(AuthSessionConstants.LOGIN_USER_ATTRIBUTE) LoginUser loginUser,
            @PathVariable Long supplyId,
            @RequestBody UpdateShelfStatusRequest request) {
        SupplyInfoResponse result = supplyInfoService.updateShelfStatus(
                loginUser.getUserId(), supplyId, request);
        return ResponseEntity.ok(ApiResponse.ok("供应信息上下架状态更新成功", result));
    }

    @PatchMapping("/{supplyId}/stock")
    @OperationLog(operationType = "SUPPLY_STOCK_CHANGE", description = "修改供应库存")
    @RequireRole(1)
    public ResponseEntity<ApiResponse<SupplyInfoResponse>> updateStock(
            @RequestAttribute(AuthSessionConstants.LOGIN_USER_ATTRIBUTE) LoginUser loginUser,
            @PathVariable Long supplyId,
            @RequestBody UpdateStockRequest request) {
        SupplyInfoResponse result = supplyInfoService.updateStock(
                loginUser.getUserId(), supplyId, request);
        return ResponseEntity.ok(ApiResponse.ok("供应库存修改成功", result));
    }
}
