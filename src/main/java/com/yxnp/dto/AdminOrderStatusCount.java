package com.yxnp.dto;

/**
 * 按订单状态分组的数量查询结果。
 */
public class AdminOrderStatusCount {

    private Integer status;

    private Long orderCount;

    public Integer getStatus() {
        return status;
    }

    public void setStatus(Integer status) {
        this.status = status;
    }

    public Long getOrderCount() {
        return orderCount;
    }

    public void setOrderCount(Long orderCount) {
        this.orderCount = orderCount;
    }
}
