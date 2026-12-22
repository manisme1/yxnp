package com.yxnp.dto;

import java.math.BigDecimal;

/**
 * 采购商创建订单请求。
 * 有意不包含 buyerId、farmerId、商品名称、单价、订单金额或状态字段。
 */
public class OrderCreateRequest {

    private Long supplyInfoId;

    private BigDecimal quantity;

    private String contactName;

    private String contactPhone;

    private String shippingAddress;

    public OrderCreateRequest() {
    }

    public OrderCreateRequest(Long supplyInfoId, BigDecimal quantity, String contactName,
                              String contactPhone, String shippingAddress) {
        this.supplyInfoId = supplyInfoId;
        this.quantity = quantity;
        this.contactName = contactName;
        this.contactPhone = contactPhone;
        this.shippingAddress = shippingAddress;
    }

    public Long getSupplyInfoId() {
        return supplyInfoId;
    }

    public void setSupplyInfoId(Long supplyInfoId) {
        this.supplyInfoId = supplyInfoId;
    }

    public BigDecimal getQuantity() {
        return quantity;
    }

    public void setQuantity(BigDecimal quantity) {
        this.quantity = quantity;
    }

    public String getContactName() {
        return contactName;
    }

    public void setContactName(String contactName) {
        this.contactName = contactName;
    }

    public String getContactPhone() {
        return contactPhone;
    }

    public void setContactPhone(String contactPhone) {
        this.contactPhone = contactPhone;
    }

    public String getShippingAddress() {
        return shippingAddress;
    }

    public void setShippingAddress(String shippingAddress) {
        this.shippingAddress = shippingAddress;
    }
}
