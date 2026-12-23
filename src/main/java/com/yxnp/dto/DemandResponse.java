package com.yxnp.dto;

import com.yxnp.entity.PurchaseDemand;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * 采购需求响应。只包含采购需求数据，不包含用户密码或其他敏感信息。
 */
public class DemandResponse {

    private Long id;

    private Long buyerId;

    private Long categoryId;

    private String title;

    private String description;

    private BigDecimal quantity;

    private BigDecimal expectedPrice;

    private String deliveryAddress;

    private LocalDate deadline;

    private Integer auditStatus;

    private String auditRemark;

    private LocalDateTime createTime;

    private LocalDateTime updateTime;

    public DemandResponse() {
    }

    public DemandResponse(Long id, Long buyerId, Long categoryId, String title,
                          String description, BigDecimal quantity, BigDecimal expectedPrice,
                          String deliveryAddress, LocalDate deadline, Integer auditStatus,
                          String auditRemark, LocalDateTime createTime,
                          LocalDateTime updateTime) {
        this.id = id;
        this.buyerId = buyerId;
        this.categoryId = categoryId;
        this.title = title;
        this.description = description;
        this.quantity = quantity;
        this.expectedPrice = expectedPrice;
        this.deliveryAddress = deliveryAddress;
        this.deadline = deadline;
        this.auditStatus = auditStatus;
        this.auditRemark = auditRemark;
        this.createTime = createTime;
        this.updateTime = updateTime;
    }

    public static DemandResponse from(PurchaseDemand demand) {
        if (demand == null) {
            return null;
        }
        return new DemandResponse(demand.getId(), demand.getBuyerId(), demand.getCategoryId(),
                demand.getTitle(), demand.getDescription(), demand.getQuantity(),
                demand.getExpectedPrice(), demand.getDeliveryAddress(), demand.getDeadline(),
                demand.getAuditStatus(), demand.getAuditRemark(), demand.getCreateTime(),
                demand.getUpdateTime());
    }

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public Long getBuyerId() {
        return buyerId;
    }

    public void setBuyerId(Long buyerId) {
        this.buyerId = buyerId;
    }

    public Long getCategoryId() {
        return categoryId;
    }

    public void setCategoryId(Long categoryId) {
        this.categoryId = categoryId;
    }

    public String getTitle() {
        return title;
    }

    public void setTitle(String title) {
        this.title = title;
    }

    public String getDescription() {
        return description;
    }

    public void setDescription(String description) {
        this.description = description;
    }

    public BigDecimal getQuantity() {
        return quantity;
    }

    public void setQuantity(BigDecimal quantity) {
        this.quantity = quantity;
    }

    public BigDecimal getExpectedPrice() {
        return expectedPrice;
    }

    public void setExpectedPrice(BigDecimal expectedPrice) {
        this.expectedPrice = expectedPrice;
    }

    public String getDeliveryAddress() {
        return deliveryAddress;
    }

    public void setDeliveryAddress(String deliveryAddress) {
        this.deliveryAddress = deliveryAddress;
    }

    public LocalDate getDeadline() {
        return deadline;
    }

    public void setDeadline(LocalDate deadline) {
        this.deadline = deadline;
    }

    public Integer getAuditStatus() {
        return auditStatus;
    }

    public void setAuditStatus(Integer auditStatus) {
        this.auditStatus = auditStatus;
    }

    public String getAuditRemark() {
        return auditRemark;
    }

    public void setAuditRemark(String auditRemark) {
        this.auditRemark = auditRemark;
    }

    public LocalDateTime getCreateTime() {
        return createTime;
    }

    public void setCreateTime(LocalDateTime createTime) {
        this.createTime = createTime;
    }

    public LocalDateTime getUpdateTime() {
        return updateTime;
    }

    public void setUpdateTime(LocalDateTime updateTime) {
        this.updateTime = updateTime;
    }
}
