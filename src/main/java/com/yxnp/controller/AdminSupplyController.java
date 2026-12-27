package com.yxnp.controller;

import com.yxnp.common.ApiResponse;
import com.yxnp.dto.AuditSupplyRequest;
import com.yxnp.dto.SupplyInfoPageResponse;
import com.yxnp.dto.SupplyInfoResponse;
import com.yxnp.log.OperationLog;
import com.yxnp.security.AuthSessionConstants;
import com.yxnp.security.LoginUser;
import com.yxnp.security.RequireRole;
import com.yxnp.service.SupplyInfoService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestAttribute;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 管理员供应信息审核接口，仅管理员 Role=3 可访问。
 */
@RestController
@RequestMapping("/api/admin/supplies")
public class AdminSupplyController {

    private final SupplyInfoService supplyInfoService;

    public AdminSupplyController(SupplyInfoService supplyInfoService) {
        this.supplyInfoService = supplyInfoService;
    }

    @GetMapping("/pending")
    @RequireRole(3)
    public ResponseEntity<ApiResponse<SupplyInfoPageResponse>> getPendingSupplies(
            @RequestAttribute(AuthSessionConstants.LOGIN_USER_ATTRIBUTE) LoginUser loginUser,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "10") int pageSize) {
        SupplyInfoPageResponse result = supplyInfoService.getPendingSupplies(
                loginUser.getUserId(), page, pageSize);
        return ResponseEntity.ok(ApiResponse.ok("待审核供应信息列表查询成功", result));
    }

    /**
     * 管理员聊天中按供应 ID 定位所属农户前，读取商品与农户信息。
     */
    @GetMapping("/{supplyId}")
    @RequireRole(3)
    public ResponseEntity<ApiResponse<SupplyInfoResponse>> getSupplyDetail(
            @RequestAttribute(AuthSessionConstants.LOGIN_USER_ATTRIBUTE) LoginUser loginUser,
            @PathVariable Long supplyId) {
        SupplyInfoResponse result = supplyInfoService.getAdminSupplyDetail(
                loginUser.getUserId(), supplyId);
        return ResponseEntity.ok(ApiResponse.ok("供应信息查询成功", result));
    }

    @PatchMapping("/{supplyId}/audit")
    @OperationLog(operationType = "SUPPLY_AUDIT", description = "审核供应信息")
    @RequireRole(3)
    public ResponseEntity<ApiResponse<SupplyInfoResponse>> auditSupply(
            @RequestAttribute(AuthSessionConstants.LOGIN_USER_ATTRIBUTE) LoginUser loginUser,
            @PathVariable Long supplyId,
            @RequestBody AuditSupplyRequest request) {
        SupplyInfoResponse result = supplyInfoService.auditSupply(
                loginUser.getUserId(), supplyId, request);
        return ResponseEntity.ok(ApiResponse.ok("供应信息审核成功", result));
    }
}
