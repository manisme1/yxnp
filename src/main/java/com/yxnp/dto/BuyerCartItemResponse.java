package com.yxnp.dto;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonProperty;
import java.math.BigDecimal;

/**
 * 当前登录采购商购物车中的一个商品。仅根据 supplyInfoId 重新查询商品信息。
 */
public class BuyerCartItemResponse {

    private final Long supplyId;

    private final String productName;

    private final String categoryName;

    private final BigDecimal price;

    private final String unit;

    private final String origin;

    private final String imageUrl;

    private final String farmerName;

    private final Integer quantity;

    private final BigDecimal subtotal;

    private final boolean available;

    private final String unavailableReason;

    @JsonCreator
    public BuyerCartItemResponse(
            @JsonProperty("supplyId") Long supplyId,
            @JsonProperty("productName") String productName,
            @JsonProperty("categoryName") String categoryName,
            @JsonProperty("price") BigDecimal price,
            @JsonProperty("unit") String unit,
            @JsonProperty("origin") String origin,
            @JsonProperty("imageUrl") String imageUrl,
            @JsonProperty("farmerName") String farmerName,
            @JsonProperty("quantity") Integer quantity,
            @JsonProperty("subtotal") BigDecimal subtotal,
            @JsonProperty("available") boolean available,
            @JsonProperty("unavailableReason") String unavailableReason) {
        this.supplyId = supplyId;
        this.productName = productName;
        this.categoryName = categoryName;
        this.price = price;
        this.unit = unit;
        this.origin = origin;
        this.imageUrl = imageUrl;
        this.farmerName = farmerName;
        this.quantity = quantity;
        this.subtotal = subtotal;
        this.available = available;
        this.unavailableReason = unavailableReason;
    }

    public Long getSupplyId() {
        return supplyId;
    }

    public String getProductName() {
        return productName;
    }

    public String getCategoryName() {
        return categoryName;
    }

    public BigDecimal getPrice() {
        return price;
    }

    public String getUnit() {
        return unit;
    }

    public String getOrigin() {
        return origin;
    }

    public String getImageUrl() {
        return imageUrl;
    }

    public String getFarmerName() {
        return farmerName;
    }

    public Integer getQuantity() {
        return quantity;
    }

    public BigDecimal getSubtotal() {
        return subtotal;
    }

    public boolean isAvailable() {
        return available;
    }

    public String getUnavailableReason() {
        return unavailableReason;
    }
}
