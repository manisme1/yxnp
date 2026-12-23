package com.yxnp.dto;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonProperty;
import java.math.BigDecimal;

/**
 * 购物车结算中单个商品的明确成功/失败结果。
 */
public class CartCheckoutItemResult {

    private final Long supplyId;

    private final String productName;

    private final Integer quantity;

    private final boolean success;

    private final boolean replayed;

    private final Long orderId;

    private final String orderNo;

    private final BigDecimal orderAmount;

    private final String errorCode;

    private final String errorMessage;

    @JsonCreator
    private CartCheckoutItemResult(
            @JsonProperty("supplyId") Long supplyId,
            @JsonProperty("productName") String productName,
            @JsonProperty("quantity") Integer quantity,
            @JsonProperty("success") boolean success,
            @JsonProperty("replayed") boolean replayed,
            @JsonProperty("orderId") Long orderId,
            @JsonProperty("orderNo") String orderNo,
            @JsonProperty("orderAmount") BigDecimal orderAmount,
            @JsonProperty("errorCode") String errorCode,
            @JsonProperty("errorMessage") String errorMessage) {
        this.supplyId = supplyId;
        this.productName = productName;
        this.quantity = quantity;
        this.success = success;
        this.replayed = replayed;
        this.orderId = orderId;
        this.orderNo = orderNo;
        this.orderAmount = orderAmount;
        this.errorCode = errorCode;
        this.errorMessage = errorMessage;
    }

    public static CartCheckoutItemResult success(Long supplyId, String productName,
                                                  Integer quantity, boolean replayed,
                                                  OrderDetailResponse order) {
        return new CartCheckoutItemResult(supplyId, productName, quantity, true, replayed,
                order.getOrderId(), order.getOrderNo(), order.getOrderAmount(), null, null);
    }

    public static CartCheckoutItemResult failure(Long supplyId, String productName,
                                                  Integer quantity, String errorCode,
                                                  String errorMessage) {
        return new CartCheckoutItemResult(supplyId, productName, quantity, false, false,
                null, null, null, errorCode, errorMessage);
    }

    public Long getSupplyId() {
        return supplyId;
    }

    public String getProductName() {
        return productName;
    }

    public Integer getQuantity() {
        return quantity;
    }

    public boolean isSuccess() {
        return success;
    }

    public boolean isReplayed() {
        return replayed;
    }

    public Long getOrderId() {
        return orderId;
    }

    public String getOrderNo() {
        return orderNo;
    }

    public BigDecimal getOrderAmount() {
        return orderAmount;
    }

    public String getErrorCode() {
        return errorCode;
    }

    public String getErrorMessage() {
        return errorMessage;
    }
}
