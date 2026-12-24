package com.yxnp.controller;

import com.yxnp.common.ApiResponse;
import com.yxnp.dto.AdminStatisticsOverviewResponse;
import com.yxnp.security.RequireRole;
import com.yxnp.service.AdminStatisticsService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 管理员业务统计接口，仅管理员 Role=3 可访问。
 */
@RestController
@RequestMapping("/api/admin/statistics")
public class AdminStatisticsController {

    private final AdminStatisticsService adminStatisticsService;

    public AdminStatisticsController(AdminStatisticsService adminStatisticsService) {
        this.adminStatisticsService = adminStatisticsService;
    }

    @GetMapping("/overview")
    @RequireRole(3)
    public ResponseEntity<ApiResponse<AdminStatisticsOverviewResponse>> getOverview() {
        AdminStatisticsOverviewResponse result = adminStatisticsService.getOverview();
        return ResponseEntity.ok(ApiResponse.ok("管理员业务统计查询成功", result));
    }
}
