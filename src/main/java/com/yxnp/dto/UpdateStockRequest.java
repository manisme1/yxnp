package com.yxnp.dto;

import java.math.BigDecimal;

/**
 * 农户修改本人供应库存请求。库存必须是大于等于0的数值，最多保留两位小数。
 */
public class UpdateStockRequest {

    private BigDecimal stock;

    public BigDecimal getStock() {
        return stock;
    }

    public void setStock(BigDecimal stock) {
        this.stock = stock;
    }
}
