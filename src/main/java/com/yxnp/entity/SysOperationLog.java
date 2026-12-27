package com.yxnp.entity;

import java.time.LocalDateTime;

/**
 * 独立用户操作日志实体，对应 yxnp.sys_operation_log 表。
 */
public class SysOperationLog {

    /** 操作日志 ID，主键。 */
    private Long id;

    /** 操作时的用户 ID 快照；匿名操作为空。 */
    private Long userId;

    /** 操作时的用户名快照；匿名操作为空。 */
    private String username;

    /** 操作时的角色快照；匿名操作为空。 */
    private Integer role;

    /** 稳定的操作类型编码。 */
    private String operationType;

    /** 服务端生成的中文操作说明。 */
    private String description;

    /** HTTP 请求方法。 */
    private String requestMethod;

    /** HTTP 请求路径，不包含查询字符串。 */
    private String requestPath;

    /** 客户端 IP 地址。 */
    private String ip;

    /** 日志创建时间。 */
    private LocalDateTime createTime;

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public Long getUserId() {
        return userId;
    }

    public void setUserId(Long userId) {
        this.userId = userId;
    }

    public String getUsername() {
        return username;
    }

    public void setUsername(String username) {
        this.username = username;
    }

    public Integer getRole() {
        return role;
    }

    public void setRole(Integer role) {
        this.role = role;
    }

    public String getOperationType() {
        return operationType;
    }

    public void setOperationType(String operationType) {
        this.operationType = operationType;
    }

    public String getDescription() {
        return description;
    }

    public void setDescription(String description) {
        this.description = description;
    }

    public String getRequestMethod() {
        return requestMethod;
    }

    public void setRequestMethod(String requestMethod) {
        this.requestMethod = requestMethod;
    }

    public String getRequestPath() {
        return requestPath;
    }

    public void setRequestPath(String requestPath) {
        this.requestPath = requestPath;
    }

    public String getIp() {
        return ip;
    }

    public void setIp(String ip) {
        this.ip = ip;
    }

    public LocalDateTime getCreateTime() {
        return createTime;
    }

    public void setCreateTime(LocalDateTime createTime) {
        this.createTime = createTime;
    }
}
