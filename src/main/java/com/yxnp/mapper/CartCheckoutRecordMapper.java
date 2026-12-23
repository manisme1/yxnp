package com.yxnp.mapper;

import com.yxnp.entity.CartCheckoutRecord;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

/**
 * 购物车整次结算幂等记录 Mapper。
 */
@Mapper
public interface CartCheckoutRecordMapper {

    CartCheckoutRecord selectByBuyerAndKey(@Param("buyerId") Long buyerId,
                                           @Param("idempotencyKey") String idempotencyKey);

    int insert(CartCheckoutRecord record);

    int claimStale(@Param("id") Long id,
                   @Param("processingToken") String processingToken);

    int touchProcessing(@Param("id") Long id,
                        @Param("processingToken") String processingToken);

    int complete(@Param("id") Long id,
                 @Param("processingToken") String processingToken,
                 @Param("checkoutResult") String checkoutResult);
}
