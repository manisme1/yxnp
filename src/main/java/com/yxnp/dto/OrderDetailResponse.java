package com.yxnp.dto;

import com.fasterxml.jackson.annotation.JsonFormat;
import com.yxnp.entity.VirtualOrder;
import com.yxnp.entity.VirtualOrderItem;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Objects;

/**
 * 订单主表字段和唯一明细的对外响应。
 * 不包含密码、用户隐私或数据库内部异常信息。
 */
public class OrderDetailResponse {

    private final Long orderId;

    private final String orderNo;

    private final Long supplyInfoId;

    private final Long buyerId;

    private final Long farmerId;

    private final BigDecimal orderAmount;

    private final Integer orderStatus;

    private final Integer payStatus;

    private final String payMethod;

    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private final LocalDateTime payTime;

    private final String contactName;

    private final String contactPhone;

    private final String shippingAddress;

    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private final LocalDateTime shipTime;

    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private final LocalDateTime receiveTime;

    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private final LocalDateTime createTime;

    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private final LocalDateTime updateTime;

    private final OrderItemResponse item;

    public OrderDetailResponse(Long orderId, String orderNo, Long supplyInfoId, Long buyerId,
                               Long farmerId, BigDecimal orderAmount, Integer orderStatus,
                               Integer payStatus, String payMethod, LocalDateTime payTime,
                               String contactName, String contactPhone, String shippingAddress,
                               LocalDateTime shipTime, LocalDateTime receiveTime,
                               LocalDateTime createTime, LocalDateTime updateTime,
                               OrderItemResponse item) {
        this.orderId = orderId;
        this.orderNo = orderNo;
        this.supplyInfoId = supplyInfoId;
        this.buyerId = buyerId;
        this.farmerId = farmerId;
        this.orderAmount = orderAmount;
        this.orderStatus = orderStatus;
        this.payStatus = payStatus;
        this.payMethod = payMethod;
        this.payTime = payTime;
        this.contactName = contactName;
        this.contactPhone = contactPhone;
        this.shippingAddress = shippingAddress;
        this.shipTime = shipTime;
        this.receiveTime = receiveTime;
        this.createTime = createTime;
        this.updateTime = updateTime;
        this.item = item;
    }

    public static OrderDetailResponse from(VirtualOrder order, VirtualOrderItem item) {
        Objects.requireNonNull(order, "order must not be null");
        Objects.requireNonNull(item, "item must not be null");
        return new OrderDetailResponse(
                order.getId(),
                order.getOrderNo(),
                order.getSupplyInfoId(),
                order.getBuyerId(),
                order.getFarmerId(),
                order.getOrderAmount(),
                order.getOrderStatus(),
                order.getPayStatus(),
                order.getPayMethod(),
                order.getPayTime(),
                order.getContactName(),
                order.getContactPhone(),
                order.getShippingAddress(),
                order.getShipTime(),
                order.getReceiveTime(),
                order.getCreateTime(),
                order.getUpdateTime(),
                OrderItemResponse.from(item));
    }

    public Long getOrderId() {
        return orderId;
    }

    public String getOrderNo() {
        return orderNo;
    }

    public Long getSupplyInfoId() {
        return supplyInfoId;
    }

    public Long getBuyerId() {
        return buyerId;
    }

    public Long getFarmerId() {
        return farmerId;
    }

    public BigDecimal getOrderAmount() {
        return orderAmount;
    }

    public Integer getOrderStatus() {
        return orderStatus;
    }

    public Integer getPayStatus() {
        return payStatus;
    }

    public String getPayMethod() {
        return payMethod;
    }

    public LocalDateTime getPayTime() {
        return payTime;
    }

    public String getContactName() {
        return contactName;
    }

    public String getContactPhone() {
        return contactPhone;
    }

    public String getShippingAddress() {
        return shippingAddress;
    }

    public LocalDateTime getShipTime() {
        return shipTime;
    }

    public LocalDateTime getReceiveTime() {
        return receiveTime;
    }

    public LocalDateTime getCreateTime() {
        return createTime;
    }

    public LocalDateTime getUpdateTime() {
        return updateTime;
    }

    public OrderItemResponse getItem() {
        return item;
    }
}
