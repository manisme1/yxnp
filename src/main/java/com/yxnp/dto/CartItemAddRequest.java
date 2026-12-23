package com.yxnp.dto;

/**
 * 加入购物车请求。
 */
public class CartItemAddRequest {

    private Long supplyInfoId;

    private Integer quantity;

    public Long getSupplyInfoId() {
        return supplyInfoId;
    }

    public void setSupplyInfoId(Long supplyInfoId) {
        this.supplyInfoId = supplyInfoId;
    }

    public Integer getQuantity() {
        return quantity;
    }

    public void setQuantity(Integer quantity) {
        this.quantity = quantity;
    }
}
