package com.yxnp.service;

import com.yxnp.dto.DemandAuditRequest;
import com.yxnp.dto.DemandCreateRequest;
import com.yxnp.dto.DemandPageResponse;
import com.yxnp.dto.DemandResponse;
import com.yxnp.dto.DemandUpdateRequest;
import com.yxnp.dto.FarmerDemandResponse;

/**
 * 采购需求管理服务，包含采购商维护需求和管理员审核需求。
 */
public interface PurchaseDemandService {

    DemandResponse createDemand(Long buyerId, DemandCreateRequest request);

    DemandPageResponse getBuyerDemands(Long buyerId, Integer auditStatus, int page, int pageSize);

    DemandResponse getBuyerDemandDetail(Long buyerId, Long demandId);

    DemandResponse updateDemand(Long buyerId, Long demandId, DemandUpdateRequest request);

    void deleteDemand(Long buyerId, Long demandId);

    long getBuyerApprovedUnreadCount(Long buyerId);

    void markBuyerApprovedUnreadAsRead(Long buyerId);

    DemandPageResponse getAdminDemands(Integer auditStatus, Long categoryId,
                                      int page, int pageSize);

    DemandResponse getAdminDemandDetail(Long demandId);

    DemandResponse auditDemand(Long demandId, DemandAuditRequest request);

    DemandPageResponse<FarmerDemandResponse> getFarmerDemands(String keyword,
                                                               Long categoryId,
                                                               String region,
                                                               int page, int pageSize);

    FarmerDemandResponse getFarmerDemandDetail(Long demandId);
}
