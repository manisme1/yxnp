package com.yxnp.service;

import com.yxnp.dto.SupplyInfoPageResponse;
import com.yxnp.dto.SupplyInfoResponse;

/**
 * 采购商只读浏览供应信息的服务。
 */
public interface BuyerSupplyService {

    SupplyInfoPageResponse getBuyerSupplies(Long currentUserId, String keyword, Long categoryId,
                                             String sortPrice, int page, int pageSize);

    SupplyInfoResponse getBuyerSupplyDetail(Long currentUserId, Long supplyId);
}
