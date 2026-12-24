package com.yxnp.dto;

import java.math.BigDecimal;

/**
 * 管理员业务统计中的订单聚合查询结果。
 */
public class AdminOrderStatistics {

    private Long orderTotal;

    private BigDecimal totalOrderAmount;

    public Long getOrderTotal() {
        return orderTotal;
    }

    public void setOrderTotal(Long orderTotal) {
        this.orderTotal = orderTotal;
    }

    public BigDecimal getTotalOrderAmount() {
        return totalOrderAmount;
    }

    public void setTotalOrderAmount(BigDecimal totalOrderAmount) {
        this.totalOrderAmount = totalOrderAmount;
    }
}
