package com.yxnp.controller;

import com.yxnp.common.ApiResponse;
import com.yxnp.dto.OperationLogPageResponse;
import com.yxnp.security.RequireRole;
import com.yxnp.service.OperationLogService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 管理员操作日志查询接口，仅管理员 Role=3 可访问。
 */
@RestController
@RequestMapping("/api/admin/operation-logs")
@RequireRole(3)
public class AdminOperationLogController {

    private final OperationLogService operationLogService;

    public AdminOperationLogController(OperationLogService operationLogService) {
        this.operationLogService = operationLogService;
    }

    @GetMapping
    public ResponseEntity<ApiResponse<OperationLogPageResponse>> getOperationLogs(
            @RequestParam(required = false) String username,
            @RequestParam(required = false) String operationType,
            @RequestParam(required = false) String startTime,
            @RequestParam(required = false) String endTime,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "10") int pageSize) {
        OperationLogPageResponse result = operationLogService.getOperationLogs(
                username, operationType, startTime, endTime, page, pageSize);
        return ResponseEntity.ok(ApiResponse.ok("管理员操作日志查询成功", result));
    }
}
