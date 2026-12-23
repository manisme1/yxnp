package com.yxnp.dto;

/**
 * 管理员启用或禁用普通用户的请求体，仅允许提交目标状态。
 */
public class UpdateUserStatusRequest {

    private Integer status;

    public UpdateUserStatusRequest() {
    }

    public UpdateUserStatusRequest(Integer status) {
        this.status = status;
    }

    public Integer getStatus() {
        return status;
    }

    public void setStatus(Integer status) {
        this.status = status;
    }
}
