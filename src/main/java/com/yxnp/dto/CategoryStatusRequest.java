package com.yxnp.dto;

/**
 * 管理员启用或停用分类的请求体，只允许提交目标状态。
 */
public class CategoryStatusRequest {

    private Integer status;

    public CategoryStatusRequest() {
    }

    public CategoryStatusRequest(Integer status) {
        this.status = status;
    }

    public Integer getStatus() {
        return status;
    }

    public void setStatus(Integer status) {
        this.status = status;
    }
}
