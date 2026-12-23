package com.yxnp.dto;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonProperty;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * 当前登录采购商的购物车。totalAmount 只累计当前仍可购买商品的小计。
 */
public class BuyerCartResponse {

    private final List<BuyerCartItemResponse> items;

    private final BigDecimal totalAmount;

    @JsonCreator
    public BuyerCartResponse(
            @JsonProperty("items") List<BuyerCartItemResponse> items,
            @JsonProperty("totalAmount") BigDecimal totalAmount) {
        List<BuyerCartItemResponse> safeItems = items == null
                ? Collections.<BuyerCartItemResponse>emptyList() : items;
        this.items = Collections.unmodifiableList(
                new ArrayList<BuyerCartItemResponse>(safeItems));
        this.totalAmount = totalAmount;
    }

    public List<BuyerCartItemResponse> getItems() {
        return items;
    }

    public BigDecimal getTotalAmount() {
        return totalAmount;
    }
}
