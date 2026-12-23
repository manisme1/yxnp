package com.yxnp.dto;

import com.yxnp.entity.VirtualOrder;
import com.yxnp.entity.VirtualOrderItem;

/**
 * 管理员订单视图：保留普通订单详情字段，并增加采购商和农户展示姓名。
 */
public class AdminOrderResponse extends OrderDetailResponse {

    private final String buyerName;

    private final String farmerName;

    public AdminOrderResponse(OrderDetailResponse detail, String buyerName, String farmerName) {
        super(detail.getOrderId(), detail.getOrderNo(), detail.getSupplyInfoId(),
                detail.getBuyerId(), detail.getFarmerId(), detail.getOrderAmount(),
                detail.getOrderStatus(), detail.getPayStatus(), detail.getPayMethod(),
                detail.getPayTime(), detail.getContactName(), detail.getContactPhone(),
                detail.getShippingAddress(), detail.getShipTime(), detail.getReceiveTime(),
                detail.getCreateTime(), detail.getUpdateTime(), detail.getItem());
        this.buyerName = buyerName;
        this.farmerName = farmerName;
    }

    public static AdminOrderResponse from(VirtualOrder order, VirtualOrderItem item) {
        return new AdminOrderResponse(OrderDetailResponse.from(order, item),
                order.getBuyerName(), order.getFarmerName());
    }

    public String getBuyerName() {
        return buyerName;
    }

    public String getFarmerName() {
        return farmerName;
    }
}
