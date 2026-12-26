package com.yxnp.mapper;

import com.yxnp.dto.SupplyInfoResponse;
import com.yxnp.entity.SupplyInfo;
import java.math.BigDecimal;
import java.util.List;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

/**
 * 供应信息管理、管理员审核和发布前分类校验所需的 Mapper。
 */
@Mapper
public interface SupplyInfoMapper {

    int insertSupplyInfo(SupplyInfo supplyInfo);

    SupplyInfo selectById(@Param("id") Long id);

    SupplyInfo selectByIdForUpdate(@Param("id") Long id);

    int countEnabledCategory(@Param("categoryId") Long categoryId);

    SupplyInfoResponse selectResponseById(@Param("id") Long id);

    SupplyInfoResponse selectResponseForFarmer(@Param("id") Long id,
                                               @Param("farmerId") Long farmerId);

    long countFarmerSupplies(@Param("farmerId") Long farmerId,
                             @Param("auditStatus") Integer auditStatus,
                             @Param("shelfStatus") Integer shelfStatus);

    List<SupplyInfoResponse> selectFarmerSupplies(@Param("farmerId") Long farmerId,
                                                  @Param("auditStatus") Integer auditStatus,
                                                  @Param("shelfStatus") Integer shelfStatus,
                                                  @Param("offset") long offset,
                                                  @Param("pageSize") int pageSize);

    long countPendingSupplies();

    List<SupplyInfoResponse> selectPendingSupplies(@Param("offset") long offset,
                                                   @Param("pageSize") int pageSize);

    int updateSupplyInfo(SupplyInfo supplyInfo);

    long countOrderItemsBySupplyId(@Param("supplyId") Long supplyId);

    long countVirtualOrdersBySupplyId(@Param("supplyId") Long supplyId);

    long countConsultMessagesBySupplyId(@Param("supplyId") Long supplyId);

    int deleteSupplyById(@Param("supplyId") Long supplyId,
                         @Param("farmerId") Long farmerId);

    int updateShelfStatusForFarmer(@Param("supplyId") Long supplyId,
                                   @Param("farmerId") Long farmerId,
                                   @Param("shelfStatus") Integer shelfStatus);

    int updateStockForFarmer(@Param("supplyId") Long supplyId,
                             @Param("farmerId") Long farmerId,
                             @Param("stock") BigDecimal stock);

    int auditPendingSupply(@Param("supplyId") Long supplyId,
                           @Param("auditStatus") Integer auditStatus,
                           @Param("auditRemark") String auditRemark);

    long countBuyerSupplies(@Param("keyword") String keyword,
                            @Param("categoryId") Long categoryId);

    List<SupplyInfoResponse> selectBuyerSupplies(@Param("keyword") String keyword,
                                                 @Param("categoryId") Long categoryId,
                                                 @Param("sortPrice") String sortPrice,
                                                 @Param("offset") long offset,
                                                 @Param("pageSize") int pageSize);

    SupplyInfoResponse selectBuyerSupplyById(@Param("id") Long id);
}
