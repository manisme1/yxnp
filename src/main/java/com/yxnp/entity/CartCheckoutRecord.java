package com.yxnp.entity;

import java.time.LocalDateTime;

/**
 * 购物车整次结算幂等记录，对应 cart_checkout_record 表。
 */
public class CartCheckoutRecord {

    public static final int STATUS_PROCESSING = 0;

    public static final int STATUS_COMPLETED = 1;

    private Long id;

    private Long buyerId;

    private String idempotencyKey;

    private String requestFingerprint;

    private String requestJson;

    private String checkoutResult;

    private Integer status;

    private String processingToken;

    private LocalDateTime createdAt;

    private LocalDateTime updatedAt;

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

    public String getIdempotencyKey() {
        return idempotencyKey;
    }

    public void setIdempotencyKey(String idempotencyKey) {
        this.idempotencyKey = idempotencyKey;
    }

    public String getRequestFingerprint() {
        return requestFingerprint;
    }

    public void setRequestFingerprint(String requestFingerprint) {
        this.requestFingerprint = requestFingerprint;
    }

    public String getRequestJson() {
        return requestJson;
    }

    public void setRequestJson(String requestJson) {
        this.requestJson = requestJson;
    }

    public String getCheckoutResult() {
        return checkoutResult;
    }

    public void setCheckoutResult(String checkoutResult) {
        this.checkoutResult = checkoutResult;
    }

    public Integer getStatus() {
        return status;
    }

    public void setStatus(Integer status) {
        this.status = status;
    }

    public String getProcessingToken() {
        return processingToken;
    }

    public void setProcessingToken(String processingToken) {
        this.processingToken = processingToken;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(LocalDateTime createdAt) {
        this.createdAt = createdAt;
    }

    public LocalDateTime getUpdatedAt() {
        return updatedAt;
    }

    public void setUpdatedAt(LocalDateTime updatedAt) {
        this.updatedAt = updatedAt;
    }
}
