package com.yxnp.dto;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonProperty;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * 购物车结算结果：逐商品结果以及结算后剩余购物车。
 */
public class CartCheckoutResponse {

    private final List<CartCheckoutItemResult> results;

    private final int successCount;

    private final int failureCount;

    private final BuyerCartResponse cart;

    @JsonCreator
    public CartCheckoutResponse(
            @JsonProperty("results") List<CartCheckoutItemResult> results,
            @JsonProperty("successCount") int successCount,
            @JsonProperty("failureCount") int failureCount,
            @JsonProperty("cart") BuyerCartResponse cart) {
        List<CartCheckoutItemResult> safeResults = results == null
                ? Collections.<CartCheckoutItemResult>emptyList() : results;
        this.results = Collections.unmodifiableList(
                new ArrayList<CartCheckoutItemResult>(safeResults));
        this.successCount = successCount;
        this.failureCount = failureCount;
        this.cart = cart;
    }

    public List<CartCheckoutItemResult> getResults() {
        return results;
    }

    public int getSuccessCount() {
        return successCount;
    }

    public int getFailureCount() {
        return failureCount;
    }

    public BuyerCartResponse getCart() {
        return cart;
    }
}
