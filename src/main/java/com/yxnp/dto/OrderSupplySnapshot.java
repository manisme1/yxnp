package com.yxnp.dto;

import java.math.BigDecimal;

/**
 * 创建订单时只读查询到的供应信息及供应农户状态。
 * farmerRole、farmerStatus 来自 sys_user，避免信任客户端提交的身份信息。
 */
public class OrderSupplySnapshot {

    private Long id;

    private Long farmerId;

    private String productName;

    private BigDecimal price;

    private BigDecimal stock;

    private String unit;

    private Integer auditStatus;

    private Integer shelfStatus;

    private Integer farmerRole;

    private Integer farmerStatus;

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public Long getFarmerId() {
        return farmerId;
    }

    public void setFarmerId(Long farmerId) {
        this.farmerId = farmerId;
    }

    public String getProductName() {
        return productName;
    }

    public void setProductName(String productName) {
        this.productName = productName;
    }

    public BigDecimal getPrice() {
        return price;
    }

    public void setPrice(BigDecimal price) {
        this.price = price;
    }

    public BigDecimal getStock() {
        return stock;
    }

    public void setStock(BigDecimal stock) {
        this.stock = stock;
    }

    public String getUnit() {
        return unit;
    }

    public void setUnit(String unit) {
        this.unit = unit;
    }

    public Integer getAuditStatus() {
        return auditStatus;
    }

    public void setAuditStatus(Integer auditStatus) {
        this.auditStatus = auditStatus;
    }

    public Integer getShelfStatus() {
        return shelfStatus;
    }

    public void setShelfStatus(Integer shelfStatus) {
        this.shelfStatus = shelfStatus;
    }

    public Integer getFarmerRole() {
        return farmerRole;
    }

    public void setFarmerRole(Integer farmerRole) {
        this.farmerRole = farmerRole;
    }

    public Integer getFarmerStatus() {
        return farmerStatus;
    }

    public void setFarmerStatus(Integer farmerStatus) {
        this.farmerStatus = farmerStatus;
    }
}
