package com.yxnp.controller;

import com.yxnp.common.DatabaseHealthResult;
import com.yxnp.service.DatabaseHealthService;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 数据库连接验证接口。
 * 本接口仅用于第三阶段基础环境验证，不是业务接口。
 */
@RestController
@RequestMapping("/health")
public class DatabaseHealthController {

    private final DatabaseHealthService databaseHealthService;

    /**
     * 注入数据库健康检查服务。
     *
     * @param databaseHealthService 数据库健康检查服务
     */
    public DatabaseHealthController(DatabaseHealthService databaseHealthService) {
        this.databaseHealthService = databaseHealthService;
    }

    /**
     * 返回数据库连接、版本及业务表数量。
     * 连接失败时返回 HTTP 503 与 DOWN 状态。
     *
     * @return 数据库健康检查 JSON
     */
    @GetMapping("/db")
    public ResponseEntity<DatabaseHealthResult> databaseHealth() {
        DatabaseHealthResult result = databaseHealthService.check();
        HttpStatus httpStatus = "UP".equals(result.getStatus()) ? HttpStatus.OK : HttpStatus.SERVICE_UNAVAILABLE;
        return ResponseEntity.status(httpStatus).body(result);
    }
}
