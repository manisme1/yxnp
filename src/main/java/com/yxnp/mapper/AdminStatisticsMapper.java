package com.yxnp.mapper;

import com.yxnp.dto.AdminOrderStatistics;
import com.yxnp.dto.AdminOrderStatusCount;
import com.yxnp.dto.AdminUserStatistics;
import java.util.List;
import org.apache.ibatis.annotations.Mapper;

/**
 * 管理员业务统计只读 Mapper，所有统计均基于完整业务表，不附加列表筛选条件。
 */
@Mapper
public interface AdminStatisticsMapper {

    AdminUserStatistics selectUserStatistics();

    long countSupplyInfo();

    long countPurchaseDemand();

    AdminOrderStatistics selectOrderStatistics();

    List<AdminOrderStatusCount> selectOrderStatusDistribution();
}
