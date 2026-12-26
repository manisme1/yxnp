package com.yxnp.mapper;

import com.yxnp.dto.OrderSupplySnapshot;
import com.yxnp.entity.VirtualOrder;
import java.math.BigDecimal;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import java.time.LocalDateTime;
import java.util.List;

/**
 * 订单主表及创建订单所需只读数据的 Mapper。
 */
@Mapper
public interface VirtualOrderMapper {

    int insert(VirtualOrder order);

    VirtualOrder selectById(@Param("id") Long id);

    VirtualOrder selectByOrderNo(@Param("orderNo") String orderNo);

    OrderSupplySnapshot selectSupplyForOrder(@Param("supplyInfoId") Long supplyInfoId);

    int deductStock(@Param("supplyId") Long supplyId, @Param("quantity") BigDecimal quantity);

    long countForBuyer(@Param("buyerId") Long buyerId, @Param("status") Integer status);

    List<VirtualOrder> selectForBuyer(@Param("buyerId") Long buyerId,
                                      @Param("status") Integer status,
                                      @Param("sortOldest") boolean sortOldest,
                                      @Param("offset") long offset,
                                      @Param("pageSize") int pageSize);

    long countForFarmer(@Param("farmerId") Long farmerId, @Param("status") Integer status);

    List<VirtualOrder> selectForFarmer(@Param("farmerId") Long farmerId,
                                       @Param("status") Integer status,
                                       @Param("sortOldest") boolean sortOldest,
                                       @Param("offset") long offset,
                                       @Param("pageSize") int pageSize);

    long countForAdmin(@Param("status") Integer status,
                       @Param("orderNo") String orderNo,
                       @Param("buyerId") Long buyerId,
                       @Param("farmerId") Long farmerId,
                       @Param("payStatus") Integer payStatus,
                       @Param("startTime") LocalDateTime startTime,
                       @Param("endTimeExclusive") LocalDateTime endTimeExclusive);

    List<VirtualOrder> selectForAdmin(@Param("status") Integer status,
                                      @Param("orderNo") String orderNo,
                                      @Param("buyerId") Long buyerId,
                                      @Param("farmerId") Long farmerId,
                                      @Param("payStatus") Integer payStatus,
                                      @Param("startTime") LocalDateTime startTime,
                                      @Param("endTimeExclusive") LocalDateTime endTimeExclusive,
                                      @Param("sortOldest") boolean sortOldest,
                                      @Param("offset") long offset,
                                      @Param("pageSize") int pageSize);

    VirtualOrder selectForAdminById(@Param("orderId") Long orderId);

    int countFarmerOwnedOrder(@Param("orderId") Long orderId, @Param("farmerId") Long farmerId);

    VirtualOrder selectByIdForUpdate(@Param("id") Long id);

    int confirmPendingOrder(@Param("orderId") Long orderId, @Param("farmerId") Long farmerId);

    int payConfirmedOrder(@Param("orderId") Long orderId, @Param("buyerId") Long buyerId,
                          @Param("payTime") LocalDateTime payTime);

    int shipPaidOrder(@Param("orderId") Long orderId, @Param("farmerId") Long farmerId,
                      @Param("shipTime") LocalDateTime shipTime);

    int receiveShippedOrder(@Param("orderId") Long orderId, @Param("buyerId") Long buyerId,
                            @Param("receiveTime") LocalDateTime receiveTime);

    long countFarmerCompletedUnread(@Param("farmerId") Long farmerId);

    int markFarmerCompletedUnreadAsRead(@Param("farmerId") Long farmerId);
}
