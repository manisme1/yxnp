package com.yxnp.service;

import com.yxnp.dto.BuyerCartResponse;
import com.yxnp.dto.CartCheckoutRequest;
import com.yxnp.dto.CartCheckoutResponse;
import com.yxnp.dto.CartItemAddRequest;
import com.yxnp.dto.CartItemUpdateRequest;
import javax.servlet.http.HttpSession;

/**
 * 采购商 Session 购物车与多商品结算服务。
 */
public interface BuyerCartService {

    BuyerCartResponse getCart(Long currentUserId, HttpSession session);

    BuyerCartResponse addItem(Long currentUserId, HttpSession session, CartItemAddRequest request);

    BuyerCartResponse updateItemQuantity(Long currentUserId, HttpSession session, Long supplyId,
                                         CartItemUpdateRequest request);

    BuyerCartResponse removeItem(Long currentUserId, HttpSession session, Long supplyId);

    BuyerCartResponse clearCart(Long currentUserId, HttpSession session);

    CartCheckoutResponse checkout(Long currentUserId, HttpSession session,
                                  String idempotencyKey, CartCheckoutRequest request);
}
