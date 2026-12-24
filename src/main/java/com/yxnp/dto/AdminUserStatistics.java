package com.yxnp.dto;

/**
 * 管理员业务统计中的用户聚合查询结果。
 */
public class AdminUserStatistics {

    private Long userTotal;

    private Long farmerTotal;

    private Long buyerTotal;

    public Long getUserTotal() {
        return userTotal;
    }

    public void setUserTotal(Long userTotal) {
        this.userTotal = userTotal;
    }

    public Long getFarmerTotal() {
        return farmerTotal;
    }

    public void setFarmerTotal(Long farmerTotal) {
        this.farmerTotal = farmerTotal;
    }

    public Long getBuyerTotal() {
        return buyerTotal;
    }

    public void setBuyerTotal(Long buyerTotal) {
        this.buyerTotal = buyerTotal;
    }
}
