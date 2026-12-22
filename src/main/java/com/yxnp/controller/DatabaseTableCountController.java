package com.yxnp.controller;

import com.yxnp.common.DatabaseTableCountResult;
import com.yxnp.service.DatabaseHealthService;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 七张业务表实时记录数统计接口。
 * 仅执行只读 COUNT 查询，不提供任何数据修改入口。
 */
@RestController
@RequestMapping("/api/db")
public class DatabaseTableCountController {

    private final DatabaseHealthService databaseHealthService;

    /**
     * 注入数据库只读服务。
     *
     * @param databaseHealthService 数据库只读服务
     */
    public DatabaseTableCountController(DatabaseHealthService databaseHealthService) {
        this.databaseHealthService = databaseHealthService;
    }

    /**
     * 返回七张业务表的实时记录数及合计。
     * 查询失败时返回 HTTP 503 与 DOWN 状态。
     *
     * @return 业务表记录数统计 JSON
     */
    @GetMapping("/counts")
    public ResponseEntity<DatabaseTableCountResult> tableCounts() {
        DatabaseTableCountResult result = databaseHealthService.countBusinessTables();
        HttpStatus httpStatus = "UP".equals(result.getStatus()) ? HttpStatus.OK : HttpStatus.SERVICE_UNAVAILABLE;
        return ResponseEntity.status(httpStatus).body(result);
    }
}
