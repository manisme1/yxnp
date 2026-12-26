package com.yxnp.service;

import com.yxnp.dto.OrderCreateRequest;
import com.yxnp.dto.OrderCreateResult;
import com.yxnp.dto.OrderDetailResponse;
import com.yxnp.dto.OrderPageResponse;
import com.yxnp.dto.AdminOrderPageResponse;
import com.yxnp.dto.AdminOrderResponse;

/**
 * 单商品订单的创建、分页查询、详情查看、农户确认、发货和采购商收货。
 */
public interface VirtualOrderService {

    /**
     * 创建一条订单及其唯一明细。
     *
     * @param currentUserId  现有鉴权机制提供的当前登录用户 ID
     * @param idempotencyKey 请求头 Idempotency-Key（UUID）
     * @param request        创建订单请求
     * @return 首次创建或幂等重放的结果
     */
    OrderCreateResult createOrder(Long currentUserId, String idempotencyKey, OrderCreateRequest request);

    /**
     * 采购商分页查询自己的订单。
     *
     * @param currentUserId 当前登录用户 ID
     * @param status        可选订单状态筛选
     * @param page          页码，从 1 开始
     * @param pageSize      每页条数，1 到 100
     * @param sort          排序：newest（默认）或 oldest
     */
    OrderPageResponse getMyOrders(Long currentUserId, Integer status, int page, int pageSize,
                                  String sort);

    /**
     * 农户分页查询与自己在售商品相关的订单。
     * 订单归属按订单明细关联的 supply_info.farmer_id 判断，不依赖订单主表的农户字段。
     */
    OrderPageResponse getFarmerOrders(Long currentUserId, Integer status, int page, int pageSize,
                                      String sort);

    /**
     * 农户分页查询自己商品对应的已支付待发货订单（order_status=2）。
     */
    OrderPageResponse getFarmerShippingOrders(Long currentUserId, int page, int pageSize,
                                              String sort);

    /**
     * 采购商分页查询自己的已发货待收货订单（order_status=3）。
     */
    OrderPageResponse getBuyerShippedOrders(Long currentUserId, int page, int pageSize,
                                            String sort);

    /**
     * 管理员分页查询所有订单，可按状态、订单号、买方、卖方、支付状态和创建日期筛选。
     */
    AdminOrderPageResponse getAdminOrders(Long currentUserId, Integer status, String orderNo,
                                          Long buyerId, Long farmerId, Integer payStatus,
                                          String startTime, String endTime,
                                          int page, int pageSize, String sort);

    /**
     * 管理员查看任意订单详情，并返回买卖双方的展示姓名。
     */
    AdminOrderResponse getAdminOrderDetail(Long currentUserId, Long orderId);

    /**
     * 按当前登录用户的角色和订单归属返回订单详情。
     */
    OrderDetailResponse getOrderDetail(Long currentUserId, Long orderId);

    /**
     * 当前登录农户将待确认订单（order_status=0）确认，状态变为 1。
     * 使用行锁和带状态条件的 UPDATE 防止并发重复确认。
     */
    OrderDetailResponse confirmOrder(Long currentUserId, Long orderId);

    /**
     * 当前登录采购商将本人已确认但未支付的订单支付，订单状态变为 2，支付状态变为 1。
     * 使用行锁和带购买人、订单状态、支付状态条件的 UPDATE 防止并发重复支付。
     */
    OrderDetailResponse payOrder(Long currentUserId, Long orderId);

    /**
     * 当前登录农户将已支付待发货订单（order_status=2）发货，状态变为 3。
     * 使用行锁和带状态条件的 UPDATE 防止并发重复发货。
     */
    OrderDetailResponse shipOrder(Long currentUserId, Long orderId);

    /**
     * 当前登录采购商将本人已发货订单（order_status=3）确认收货，状态变为 4。
     * 使用行锁和带状态、买家属主条件的 UPDATE 防止并发重复收货。
     */
    OrderDetailResponse receiveOrder(Long currentUserId, Long orderId);

    /**
     * 查询当前登录农户的“已完成但尚未查看”订单数量。
     */
    long getFarmerCompletedUnreadCount(Long currentUserId);

    /**
     * 将当前登录农户的全部已完成订单提示标为已读。
     */
    void markFarmerCompletedUnreadAsRead(Long currentUserId);
}
