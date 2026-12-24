package com.yxnp.service.impl;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.yxnp.dto.AdminOrderStatistics;
import com.yxnp.dto.AdminOrderStatusCount;
import com.yxnp.dto.AdminStatisticsOverviewResponse;
import com.yxnp.dto.AdminUserStatistics;
import com.yxnp.mapper.AdminStatisticsMapper;
import java.math.BigDecimal;
import java.util.Arrays;
import java.util.Collections;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * 管理员业务统计的纯单元测试，不加载 Spring、不连接数据库。
 */
class AdminStatisticsServiceImplTest {

    private AdminStatisticsMapper adminStatisticsMapper;

    private AdminStatisticsServiceImpl service;

    @BeforeEach
    void setUp() {
        adminStatisticsMapper = mock(AdminStatisticsMapper.class);
        service = new AdminStatisticsServiceImpl(adminStatisticsMapper);
    }

    @Test
    void overviewReturnsFullMetricsAndFixedFiveStatusDistribution() {
        when(adminStatisticsMapper.selectUserStatistics()).thenReturn(userStatistics(18L, 11L, 6L));
        when(adminStatisticsMapper.countSupplyInfo()).thenReturn(31L);
        when(adminStatisticsMapper.countPurchaseDemand()).thenReturn(12L);
        when(adminStatisticsMapper.selectOrderStatistics())
                .thenReturn(orderStatistics(7L, new BigDecimal("1234.50")));
        when(adminStatisticsMapper.selectOrderStatusDistribution()).thenReturn(Arrays.asList(
                statusCount(4, 2L), statusCount(0, 1L), statusCount(2, 3L)));

        AdminStatisticsOverviewResponse result = service.getOverview();

        assertThat(result.getUserTotal()).isEqualTo(18L);
        assertThat(result.getFarmerTotal()).isEqualTo(11L);
        assertThat(result.getBuyerTotal()).isEqualTo(6L);
        assertThat(result.getSupplyTotal()).isEqualTo(31L);
        assertThat(result.getDemandTotal()).isEqualTo(12L);
        assertThat(result.getOrderTotal()).isEqualTo(7L);
        assertThat(result.getTotalOrderAmount()).isEqualByComparingTo("1234.50");
        assertThat(result.getOrderStatusDistribution()).hasSize(5);
        assertThat(result.getOrderStatusDistribution())
                .extracting(AdminStatisticsOverviewResponse.OrderStatusItem::getStatus)
                .containsExactly(0, 1, 2, 3, 4);
        assertThat(result.getOrderStatusDistribution())
                .extracting(AdminStatisticsOverviewResponse.OrderStatusItem::getLabel)
                .containsExactly("待确认", "已确认待支付", "已支付待发货", "已发货", "已完成");
        assertThat(result.getOrderStatusDistribution())
                .extracting(AdminStatisticsOverviewResponse.OrderStatusItem::getCount)
                .containsExactly(1L, 0L, 3L, 0L, 2L);
        verify(adminStatisticsMapper).selectUserStatistics();
        verify(adminStatisticsMapper).countSupplyInfo();
        verify(adminStatisticsMapper).countPurchaseDemand();
        verify(adminStatisticsMapper).selectOrderStatistics();
        verify(adminStatisticsMapper).selectOrderStatusDistribution();
    }

    @Test
    void overviewFillsMissingStatusesWithZeroForEmptyOrders() {
        when(adminStatisticsMapper.selectUserStatistics()).thenReturn(userStatistics(0L, 0L, 0L));
        when(adminStatisticsMapper.countSupplyInfo()).thenReturn(0L);
        when(adminStatisticsMapper.countPurchaseDemand()).thenReturn(0L);
        when(adminStatisticsMapper.selectOrderStatistics())
                .thenReturn(orderStatistics(0L, BigDecimal.ZERO));
        when(adminStatisticsMapper.selectOrderStatusDistribution())
                .thenReturn(Collections.<AdminOrderStatusCount>emptyList());

        AdminStatisticsOverviewResponse result = service.getOverview();

        assertThat(result.getOrderTotal()).isZero();
        assertThat(result.getTotalOrderAmount()).isEqualByComparingTo("0");
        assertThat(result.getOrderStatusDistribution())
                .extracting(AdminStatisticsOverviewResponse.OrderStatusItem::getCount)
                .containsExactly(0L, 0L, 0L, 0L, 0L);
    }

    @Test
    void overviewTreatsMissingOrderAmountAsZero() {
        when(adminStatisticsMapper.selectUserStatistics()).thenReturn(userStatistics(1L, 0L, 1L));
        when(adminStatisticsMapper.countSupplyInfo()).thenReturn(0L);
        when(adminStatisticsMapper.countPurchaseDemand()).thenReturn(0L);
        when(adminStatisticsMapper.selectOrderStatistics()).thenReturn(orderStatistics(0L, null));
        when(adminStatisticsMapper.selectOrderStatusDistribution()).thenReturn(null);

        AdminStatisticsOverviewResponse result = service.getOverview();

        assertThat(result.getTotalOrderAmount()).isEqualByComparingTo("0");
        assertThat(result.getOrderStatusDistribution()).hasSize(5);
    }

    @Test
    void overviewSumsDuplicateStatusesAndIgnoresUnknownOrIncompleteRows() {
        when(adminStatisticsMapper.selectUserStatistics()).thenReturn(userStatistics(3L, 1L, 2L));
        when(adminStatisticsMapper.countSupplyInfo()).thenReturn(1L);
        when(adminStatisticsMapper.countPurchaseDemand()).thenReturn(1L);
        when(adminStatisticsMapper.selectOrderStatistics())
                .thenReturn(orderStatistics(4L, new BigDecimal("20.00")));
        AdminOrderStatusCount nullRow = null;
        when(adminStatisticsMapper.selectOrderStatusDistribution()).thenReturn(Arrays.asList(
                nullRow, statusCount(-1, 5L), statusCount(5, 6L), null, statusCount(0, 2L),
                statusCount(0, 2L)));

        AdminStatisticsOverviewResponse result = service.getOverview();

        assertThat(result.getOrderStatusDistribution())
                .extracting(AdminStatisticsOverviewResponse.OrderStatusItem::getCount)
                .containsExactly(4L, 0L, 0L, 0L, 0L);
    }

    @Test
    void overviewRejectsNullAggregateResultsOrNullCounts() {
        when(adminStatisticsMapper.selectUserStatistics()).thenReturn(null);
        assertThatThrownBy(() -> service.getOverview())
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("用户统计");

        AdminUserStatistics user = userStatistics(null, 1L, 1L);
        when(adminStatisticsMapper.selectUserStatistics()).thenReturn(user);
        when(adminStatisticsMapper.selectOrderStatistics())
                .thenReturn(orderStatistics(0L, BigDecimal.ZERO));
        when(adminStatisticsMapper.selectOrderStatusDistribution())
                .thenReturn(Collections.<AdminOrderStatusCount>emptyList());
        assertThatThrownBy(() -> service.getOverview())
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("用户总数");
    }

    @Test
    void overviewRejectsMissingOrderSummaryAndNullStatusCount() {
        when(adminStatisticsMapper.selectUserStatistics()).thenReturn(userStatistics(1L, 1L, 0L));
        when(adminStatisticsMapper.selectOrderStatistics()).thenReturn(null);
        assertThatThrownBy(() -> service.getOverview())
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("订单统计");

        when(adminStatisticsMapper.selectOrderStatistics())
                .thenReturn(orderStatistics(1L, BigDecimal.ONE));
        when(adminStatisticsMapper.selectOrderStatusDistribution())
                .thenReturn(Collections.singletonList(statusCount(0, null)));
        assertThatThrownBy(() -> service.getOverview())
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("订单状态数量");
    }

    private AdminUserStatistics userStatistics(Long total, Long farmers, Long buyers) {
        AdminUserStatistics statistics = new AdminUserStatistics();
        statistics.setUserTotal(total);
        statistics.setFarmerTotal(farmers);
        statistics.setBuyerTotal(buyers);
        return statistics;
    }

    private AdminOrderStatistics orderStatistics(Long total, BigDecimal amount) {
        AdminOrderStatistics statistics = new AdminOrderStatistics();
        statistics.setOrderTotal(total);
        statistics.setTotalOrderAmount(amount);
        return statistics;
    }

    private AdminOrderStatusCount statusCount(Integer status, Long count) {
        AdminOrderStatusCount statistics = new AdminOrderStatusCount();
        statistics.setStatus(status);
        statistics.setOrderCount(count);
        return statistics;
    }
}
