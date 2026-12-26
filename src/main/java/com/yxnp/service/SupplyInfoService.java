package com.yxnp.service;

import com.yxnp.dto.AuditSupplyRequest;
import com.yxnp.dto.SupplyInfoCreateRequest;
import com.yxnp.dto.SupplyInfoPageResponse;
import com.yxnp.dto.SupplyInfoResponse;
import com.yxnp.dto.SupplyInfoUpdateRequest;
import com.yxnp.dto.UpdateShelfStatusRequest;
import com.yxnp.dto.UpdateStockRequest;

/**
 * 农户供应信息管理与管理员审核服务。
 */
public interface SupplyInfoService {

    SupplyInfoResponse createSupply(Long currentUserId, SupplyInfoCreateRequest request);

    SupplyInfoPageResponse getFarmerSupplies(Long currentUserId, Integer auditStatus,
                                              Integer shelfStatus, int page, int pageSize);

    SupplyInfoResponse getFarmerSupplyDetail(Long currentUserId, Long supplyId);

    SupplyInfoResponse updateSupply(Long currentUserId, Long supplyId,
                                    SupplyInfoUpdateRequest request);

    void deleteSupply(Long currentUserId, Long supplyId);

    SupplyInfoResponse updateShelfStatus(Long currentUserId, Long supplyId,
                                         UpdateShelfStatusRequest request);

    SupplyInfoResponse updateStock(Long currentUserId, Long supplyId, UpdateStockRequest request);

    SupplyInfoPageResponse getPendingSupplies(Long currentAdminId, int page, int pageSize);

    SupplyInfoResponse getAdminSupplyDetail(Long currentAdminId, Long supplyId);

    SupplyInfoResponse auditSupply(Long currentAdminId, Long supplyId, AuditSupplyRequest request);
}
