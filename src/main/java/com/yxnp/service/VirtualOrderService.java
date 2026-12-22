package com.yxnp.service;

import com.yxnp.dto.OrderCreateRequest;
import com.yxnp.dto.OrderCreateResult;

/**
 * 当前阶段仅提供采购商创建单商品订单能力，不提供订单查询和状态流转。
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
}
