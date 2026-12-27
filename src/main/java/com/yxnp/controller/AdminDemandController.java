package com.yxnp.controller;

import com.yxnp.common.ApiResponse;
import com.yxnp.dto.DemandAuditRequest;
import com.yxnp.dto.DemandPageResponse;
import com.yxnp.dto.DemandResponse;
import com.yxnp.log.OperationLog;
import com.yxnp.security.RequireRole;
import com.yxnp.service.PurchaseDemandService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 管理员采购需求管理接口，仅管理员 Role=3 可访问。
 */
@RestController
@RequestMapping("/api/admin/demands")
@RequireRole(3)
public class AdminDemandController {

    private final PurchaseDemandService purchaseDemandService;

    public AdminDemandController(PurchaseDemandService purchaseDemandService) {
        this.purchaseDemandService = purchaseDemandService;
    }

    @GetMapping
    public ResponseEntity<ApiResponse<DemandPageResponse>> getDemands(
            @RequestParam(required = false) Integer auditStatus,
            @RequestParam(required = false) Long categoryId,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "10") int pageSize) {
        DemandPageResponse result = purchaseDemandService.getAdminDemands(
                auditStatus, categoryId, page, pageSize);
        return ResponseEntity.ok(ApiResponse.ok("管理员采购需求列表查询成功", result));
    }

    @GetMapping("/{demandId}")
    public ResponseEntity<ApiResponse<DemandResponse>> getDemandDetail(
            @PathVariable Long demandId) {
        DemandResponse result = purchaseDemandService.getAdminDemandDetail(demandId);
        return ResponseEntity.ok(ApiResponse.ok("管理员采购需求详情查询成功", result));
    }

    @PatchMapping("/{demandId}/audit")
    @OperationLog(operationType = "DEMAND_AUDIT", description = "审核采购需求")
    public ResponseEntity<ApiResponse<DemandResponse>> auditDemand(
            @PathVariable Long demandId,
            @RequestBody DemandAuditRequest request) {
        DemandResponse result = purchaseDemandService.auditDemand(demandId, request);
        return ResponseEntity.ok(ApiResponse.ok("采购需求审核完成", result));
    }
}
