package com.yxnp.dto;

import com.fasterxml.jackson.annotation.JsonFormat;
import com.yxnp.entity.VirtualOrderItem;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Objects;

/**
 * 订单唯一明细的对外响应，包含下单时的商品名称、单价、单位和数量快照。
 */
public class OrderItemResponse {

    private final Long id;

    private final Long orderId;

    private final Long supplyInfoId;

    private final String productName;

    private final BigDecimal productPrice;

    private final BigDecimal quantity;

    private final String unit;

    private final BigDecimal subtotal;

    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private final LocalDateTime createTime;

    public OrderItemResponse(Long id, Long orderId, Long supplyInfoId, String productName,
                             BigDecimal productPrice, BigDecimal quantity, String unit,
                             BigDecimal subtotal, LocalDateTime createTime) {
        this.id = id;
        this.orderId = orderId;
        this.supplyInfoId = supplyInfoId;
        this.productName = productName;
        this.productPrice = productPrice;
        this.quantity = quantity;
        this.unit = unit;
        this.subtotal = subtotal;
        this.createTime = createTime;
    }

    public static OrderItemResponse from(VirtualOrderItem item) {
        Objects.requireNonNull(item, "item must not be null");
        return new OrderItemResponse(
                item.getId(),
                item.getOrderId(),
                item.getSupplyInfoId(),
                item.getProductName(),
                item.getProductPrice(),
                item.getQuantity(),
                item.getUnit(),
                item.getSubtotal(),
                item.getCreateTime());
    }

    public Long getId() {
        return id;
    }

    public Long getOrderId() {
        return orderId;
    }

    public Long getSupplyInfoId() {
        return supplyInfoId;
    }

    public String getProductName() {
        return productName;
    }

    public BigDecimal getProductPrice() {
        return productPrice;
    }

    public BigDecimal getQuantity() {
        return quantity;
    }

    public String getUnit() {
        return unit;
    }

    public BigDecimal getSubtotal() {
        return subtotal;
    }

    public LocalDateTime getCreateTime() {
        return createTime;
    }
}
