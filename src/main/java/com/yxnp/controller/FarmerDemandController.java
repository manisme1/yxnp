package com.yxnp.controller;

import com.yxnp.common.ApiResponse;
import com.yxnp.dto.DemandPageResponse;
import com.yxnp.dto.FarmerDemandResponse;
import com.yxnp.security.RequireRole;
import com.yxnp.service.PurchaseDemandService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 农户查看已审核采购需求接口，仅农户 Role=1 可访问。
 */
@RestController
@RequestMapping("/api/farmer/demands")
@RequireRole(1)
public class FarmerDemandController {

    private final PurchaseDemandService purchaseDemandService;

    public FarmerDemandController(PurchaseDemandService purchaseDemandService) {
        this.purchaseDemandService = purchaseDemandService;
    }

    @GetMapping
    public ResponseEntity<ApiResponse<DemandPageResponse<FarmerDemandResponse>>> getDemands(
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) Long categoryId,
            @RequestParam(required = false) String region,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "10") int pageSize) {
        DemandPageResponse<FarmerDemandResponse> result =
                purchaseDemandService.getFarmerDemands(
                        keyword, categoryId, region, page, pageSize);
        return ResponseEntity.ok(ApiResponse.ok("农户采购需求列表查询成功", result));
    }

    @GetMapping("/{demandId}")
    public ResponseEntity<ApiResponse<FarmerDemandResponse>> getDemandDetail(
            @PathVariable Long demandId) {
        FarmerDemandResponse result =
                purchaseDemandService.getFarmerDemandDetail(demandId);
        return ResponseEntity.ok(ApiResponse.ok("农户采购需求详情查询成功", result));
    }
}
