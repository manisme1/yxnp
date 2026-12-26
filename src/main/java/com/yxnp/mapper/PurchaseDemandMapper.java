package com.yxnp.mapper;

import com.yxnp.entity.PurchaseDemand;
import java.util.List;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

/**
 * 采购需求 Mapper。采购商相关查询始终带有 buyer_id 条件。
 */
@Mapper
public interface PurchaseDemandMapper {

    int insertDemand(PurchaseDemand demand);

    PurchaseDemand selectDemandById(@Param("id") Long id);

    PurchaseDemand selectDemandByIdAndBuyerId(@Param("id") Long id,
                                              @Param("buyerId") Long buyerId);

    List<PurchaseDemand> selectBuyerDemands(@Param("buyerId") Long buyerId,
                                            @Param("auditStatus") Integer auditStatus,
                                            @Param("offset") long offset,
                                            @Param("pageSize") int pageSize);

    long countBuyerDemands(@Param("buyerId") Long buyerId,
                           @Param("auditStatus") Integer auditStatus);

    List<PurchaseDemand> selectAdminDemands(@Param("auditStatus") Integer auditStatus,
                                            @Param("categoryId") Long categoryId,
                                            @Param("offset") long offset,
                                            @Param("pageSize") int pageSize);

    long countAdminDemands(@Param("auditStatus") Integer auditStatus,
                           @Param("categoryId") Long categoryId);

    List<PurchaseDemand> selectFarmerDemands(@Param("keyword") String keyword,
                                             @Param("categoryId") Long categoryId,
                                             @Param("region") String region,
                                             @Param("offset") long offset,
                                             @Param("pageSize") int pageSize);

    long countFarmerDemands(@Param("keyword") String keyword,
                            @Param("categoryId") Long categoryId,
                            @Param("region") String region);

    PurchaseDemand selectFarmerDemandDetail(@Param("id") Long id);

    int updateDemand(PurchaseDemand demand);

    int deleteOwnedDemand(@Param("id") Long id, @Param("buyerId") Long buyerId);

    int auditDemand(@Param("id") Long id, @Param("auditStatus") Integer auditStatus,
                    @Param("auditRemark") String auditRemark,
                    @Param("buyerApprovedUnread") Integer buyerApprovedUnread);

    long countBuyerApprovedUnread(@Param("buyerId") Long buyerId);

    int markBuyerApprovedUnreadAsRead(@Param("buyerId") Long buyerId);
}
