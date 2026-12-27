package com.yxnp.dto;

import com.yxnp.entity.SysOperationLog;
import java.time.LocalDateTime;
import java.util.Objects;

/**
 * 管理员查看操作日志时使用的只读响应 DTO。
 * 仅包含日志展示字段，不包含任何请求头、查询参数或请求体内容。
 */
public class OperationLogResponse {

    private final Long id;

    private final Long userId;

    private final String username;

    private final Integer role;

    private final String roleName;

    private final String operationType;

    private final String description;

    private final String requestMethod;

    private final String requestPath;

    private final String ip;

    private final LocalDateTime createTime;

    public OperationLogResponse(Long id, Long userId, String username, Integer role,
                                String roleName, String operationType, String description,
                                String requestMethod, String requestPath, String ip,
                                LocalDateTime createTime) {
        this.id = id;
        this.userId = userId;
        this.username = username;
        this.role = role;
        this.roleName = roleName;
        this.operationType = operationType;
        this.description = description;
        this.requestMethod = requestMethod;
        this.requestPath = requestPath;
        this.ip = ip;
        this.createTime = createTime;
    }

    /**
     * 从日志实体构造页面展示 DTO。
     *
     * @param log 数据库查询得到的操作日志
     * @return 不含敏感请求数据的响应 DTO
     */
    public static OperationLogResponse from(SysOperationLog log) {
        Objects.requireNonNull(log, "log must not be null");
        return new OperationLogResponse(
                log.getId(),
                log.getUserId(),
                log.getUsername(),
                log.getRole(),
                roleName(log.getRole()),
                log.getOperationType(),
                log.getDescription(),
                log.getRequestMethod(),
                log.getRequestPath(),
                log.getIp(),
                log.getCreateTime());
    }

    private static String roleName(Integer role) {
        if (role == null) {
            return "匿名";
        }
        switch (role.intValue()) {
            case 1:
                return "农户";
            case 2:
                return "采购商";
            case 3:
                return "管理员";
            default:
                return "未知角色";
        }
    }

    public Long getId() {
        return id;
    }

    public Long getUserId() {
        return userId;
    }

    public String getUsername() {
        return username;
    }

    public Integer getRole() {
        return role;
    }

    public String getRoleName() {
        return roleName;
    }

    public String getOperationType() {
        return operationType;
    }

    public String getDescription() {
        return description;
    }

    public String getRequestMethod() {
        return requestMethod;
    }

    public String getRequestPath() {
        return requestPath;
    }

    public String getIp() {
        return ip;
    }

    public LocalDateTime getCreateTime() {
        return createTime;
    }
}
