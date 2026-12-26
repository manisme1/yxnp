package com.yxnp.dto;

import com.yxnp.entity.PurchaseDemand;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * 农户查看已审核采购需求时使用的精简响应，不包含审核备注。
 */
public class FarmerDemandResponse {

    private final Long id;

    private final Long buyerId;

    private final Long categoryId;

    private final String title;

    private final String description;

    private final BigDecimal quantity;

    private final BigDecimal expectedPrice;

    private final String deliveryAddress;

    private final LocalDate deadline;

    private final LocalDateTime createTime;

    private final LocalDateTime updateTime;

    public FarmerDemandResponse(Long id, Long buyerId, Long categoryId, String title,
                                String description, BigDecimal quantity,
                                BigDecimal expectedPrice, String deliveryAddress,
                                LocalDate deadline, LocalDateTime createTime,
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
        this.createTime = createTime;
        this.updateTime = updateTime;
    }

    public static FarmerDemandResponse from(PurchaseDemand demand) {
        if (demand == null) {
            return null;
        }
        return new FarmerDemandResponse(demand.getId(), demand.getBuyerId(),
                demand.getCategoryId(), demand.getTitle(), demand.getDescription(),
                demand.getQuantity(), demand.getExpectedPrice(), demand.getDeliveryAddress(),
                demand.getDeadline(), demand.getCreateTime(), demand.getUpdateTime());
    }

    public Long getId() {
        return id;
    }

    public Long getBuyerId() {
        return buyerId;
    }

    public Long getCategoryId() {
        return categoryId;
    }

    public String getTitle() {
        return title;
    }

    public String getDescription() {
        return description;
    }

    public BigDecimal getQuantity() {
        return quantity;
    }

    public BigDecimal getExpectedPrice() {
        return expectedPrice;
    }

    public String getDeliveryAddress() {
        return deliveryAddress;
    }

    public LocalDate getDeadline() {
        return deadline;
    }

    public LocalDateTime getCreateTime() {
        return createTime;
    }

    public LocalDateTime getUpdateTime() {
        return updateTime;
    }
}
