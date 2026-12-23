package com.yxnp.dto;

/**
 * 修改购物车商品数量请求。
 */
public class CartItemUpdateRequest {

    private Integer quantity;

    public Integer getQuantity() {
        return quantity;
    }

    public void setQuantity(Integer quantity) {
        this.quantity = quantity;
    }
}
