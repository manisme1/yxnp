package com.yxnp.dto;

/**
 * 创建订单的内部结果：区分首次创建和幂等重放，供 Controller 选择 HTTP 状态码。
 */
public class OrderCreateResult {

    private final OrderDetailResponse order;

    private final boolean replayed;

    public OrderCreateResult(OrderDetailResponse order, boolean replayed) {
        this.order = order;
        this.replayed = replayed;
    }

    public static OrderCreateResult created(OrderDetailResponse order) {
        return new OrderCreateResult(order, false);
    }

    public static OrderCreateResult replayed(OrderDetailResponse order) {
        return new OrderCreateResult(order, true);
    }

    public OrderDetailResponse getOrder() {
        return order;
    }

    public boolean isReplayed() {
        return replayed;
    }
}
