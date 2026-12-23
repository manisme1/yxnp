package com.yxnp.dto;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * 采购商发布采购需求请求。身份、审核状态和审核备注均由服务端控制。
 */
public class DemandCreateRequest {

    private Long categoryId;

    private String title;

    private String description;

    private BigDecimal quantity;

    private BigDecimal expectedPrice;

    private String deliveryAddress;

    private LocalDate deadline;

    public DemandCreateRequest() {
    }

    public DemandCreateRequest(Long categoryId, String title, String description,
                               BigDecimal quantity, BigDecimal expectedPrice,
                               String deliveryAddress, LocalDate deadline) {
        this.categoryId = categoryId;
        this.title = title;
        this.description = description;
        this.quantity = quantity;
        this.expectedPrice = expectedPrice;
        this.deliveryAddress = deliveryAddress;
        this.deadline = deadline;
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
}
