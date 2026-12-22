package com.yxnp.mapper;

import com.yxnp.dto.OrderSupplySnapshot;
import com.yxnp.entity.VirtualOrder;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

/**
 * 订单主表及创建订单所需只读数据的 Mapper。
 */
@Mapper
public interface VirtualOrderMapper {

    int insert(VirtualOrder order);

    VirtualOrder selectById(@Param("id") Long id);

    VirtualOrder selectByOrderNo(@Param("orderNo") String orderNo);

    OrderSupplySnapshot selectSupplyForOrder(@Param("supplyInfoId") Long supplyInfoId);
}
