package com.yxnp.dto;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * 管理员业务统计总览。金额统计覆盖全部订单，包含未支付订单。
 */
public class AdminStatisticsOverviewResponse {

    private final long userTotal;

    private final long farmerTotal;

    private final long buyerTotal;

    private final long supplyTotal;

    private final long demandTotal;

    private final long orderTotal;

    private final BigDecimal totalOrderAmount;

    private final List<OrderStatusItem> orderStatusDistribution;

    public AdminStatisticsOverviewResponse(long userTotal, long farmerTotal, long buyerTotal,
                                           long supplyTotal, long demandTotal, long orderTotal,
                                           BigDecimal totalOrderAmount,
                                           List<OrderStatusItem> orderStatusDistribution) {
        this.userTotal = userTotal;
        this.farmerTotal = farmerTotal;
        this.buyerTotal = buyerTotal;
        this.supplyTotal = supplyTotal;
        this.demandTotal = demandTotal;
        this.orderTotal = orderTotal;
        this.totalOrderAmount = totalOrderAmount == null ? BigDecimal.ZERO : totalOrderAmount;
        if (orderStatusDistribution == null) {
            this.orderStatusDistribution = Collections.emptyList();
        } else {
            this.orderStatusDistribution = Collections.unmodifiableList(
                    new ArrayList<OrderStatusItem>(orderStatusDistribution));
        }
    }

    public long getUserTotal() {
        return userTotal;
    }

    public long getFarmerTotal() {
        return farmerTotal;
    }

    public long getBuyerTotal() {
        return buyerTotal;
    }

    public long getSupplyTotal() {
        return supplyTotal;
    }

    public long getDemandTotal() {
        return demandTotal;
    }

    public long getOrderTotal() {
        return orderTotal;
    }

    public BigDecimal getTotalOrderAmount() {
        return totalOrderAmount;
    }

    public List<OrderStatusItem> getOrderStatusDistribution() {
        return orderStatusDistribution;
    }

    /**
     * 单个订单状态及其订单数量。
     */
    public static final class OrderStatusItem {

        private final int status;

        private final String label;

        private final long count;

        public OrderStatusItem(int status, String label, long count) {
            this.status = status;
            this.label = label;
            this.count = count;
        }

        public int getStatus() {
            return status;
        }

        public String getLabel() {
            return label;
        }

        public long getCount() {
            return count;
        }
    }
}
