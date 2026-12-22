package com.yxnp.mapper;

import com.yxnp.entity.VirtualOrderItem;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import java.util.List;

/**
 * 订单明细 Mapper。每个订单只允许插入一条明细。
 */
@Mapper
public interface VirtualOrderItemMapper {

    int insert(VirtualOrderItem item);

    VirtualOrderItem selectByOrderId(@Param("orderId") Long orderId);

    List<VirtualOrderItem> selectByOrderIds(@Param("orderIds") List<Long> orderIds);
}
