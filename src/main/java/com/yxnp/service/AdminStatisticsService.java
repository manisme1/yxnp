package com.yxnp.service;

import com.yxnp.dto.AdminStatisticsOverviewResponse;

/**
 * 管理员业务统计总览服务。
 */
public interface AdminStatisticsService {

    AdminStatisticsOverviewResponse getOverview();
}
