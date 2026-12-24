package com.yxnp.service.impl;

import com.yxnp.dto.AdminOrderStatistics;
import com.yxnp.dto.AdminOrderStatusCount;
import com.yxnp.dto.AdminStatisticsOverviewResponse;
import com.yxnp.dto.AdminUserStatistics;
import com.yxnp.mapper.AdminStatisticsMapper;
import com.yxnp.service.AdminStatisticsService;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 汇总完整业务表的管理员统计，并补齐没有订单记录的状态。
 */
@Service
public class AdminStatisticsServiceImpl implements AdminStatisticsService {

    private static final String[] ORDER_STATUS_LABELS = {
            "待确认", "已确认待支付", "已支付待发货", "已发货", "已完成"
    };

    private final AdminStatisticsMapper adminStatisticsMapper;

    public AdminStatisticsServiceImpl(AdminStatisticsMapper adminStatisticsMapper) {
        this.adminStatisticsMapper = adminStatisticsMapper;
    }

    @Override
    @Transactional(readOnly = true)
    public AdminStatisticsOverviewResponse getOverview() {
        AdminUserStatistics userStatistics = adminStatisticsMapper.selectUserStatistics();
        if (userStatistics == null) {
            throw new IllegalStateException("用户统计查询结果为空");
        }

        AdminOrderStatistics orderStatistics = adminStatisticsMapper.selectOrderStatistics();
        if (orderStatistics == null) {
            throw new IllegalStateException("订单统计查询结果为空");
        }
        long orderTotal = requireCount(orderStatistics.getOrderTotal(), "订单总数");
        BigDecimal totalOrderAmount = orderStatistics.getTotalOrderAmount() == null
                ? BigDecimal.ZERO : orderStatistics.getTotalOrderAmount();

        long[] statusCounts = new long[ORDER_STATUS_LABELS.length];
        List<AdminOrderStatusCount> statusRows =
                adminStatisticsMapper.selectOrderStatusDistribution();
        if (statusRows != null) {
            for (AdminOrderStatusCount row : statusRows) {
                if (row == null || row.getStatus() == null
                        || row.getStatus() < 0 || row.getStatus() >= statusCounts.length) {
                    continue;
                }
                statusCounts[row.getStatus()] += requireCount(row.getOrderCount(), "订单状态数量");
            }
        }
        List<AdminStatisticsOverviewResponse.OrderStatusItem> distribution =
                new ArrayList<AdminStatisticsOverviewResponse.OrderStatusItem>();
        for (int status = 0; status < ORDER_STATUS_LABELS.length; status++) {
            distribution.add(new AdminStatisticsOverviewResponse.OrderStatusItem(
                    status, ORDER_STATUS_LABELS[status], statusCounts[status]));
        }

        return new AdminStatisticsOverviewResponse(
                requireCount(userStatistics.getUserTotal(), "用户总数"),
                requireCount(userStatistics.getFarmerTotal(), "农户数量"),
                requireCount(userStatistics.getBuyerTotal(), "采购商数量"),
                adminStatisticsMapper.countSupplyInfo(),
                adminStatisticsMapper.countPurchaseDemand(),
                orderTotal,
                totalOrderAmount,
                distribution);
    }

    private long requireCount(Long value, String name) {
        if (value == null) {
            throw new IllegalStateException(name + "查询结果为空");
        }
        return value;
    }
}
