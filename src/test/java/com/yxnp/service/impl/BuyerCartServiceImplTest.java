package com.yxnp.service.impl;

import com.fasterxml.jackson.databind.ObjectMapper;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowableOfType;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.yxnp.dto.BuyerCartItemResponse;
import com.yxnp.dto.BuyerCartResponse;
import com.yxnp.dto.CartCheckoutItemResult;
import com.yxnp.dto.CartCheckoutRequest;
import com.yxnp.dto.CartCheckoutResponse;
import com.yxnp.dto.CartItemAddRequest;
import com.yxnp.dto.CartItemUpdateRequest;
import com.yxnp.dto.OrderCreateRequest;
import com.yxnp.dto.OrderCreateResult;
import com.yxnp.dto.OrderDetailResponse;
import com.yxnp.dto.SupplyInfoResponse;
import com.yxnp.entity.CartCheckoutRecord;
import com.yxnp.entity.SysUser;
import com.yxnp.exception.OrderBusinessException;
import com.yxnp.exception.SupplyInfoBusinessException;
import com.yxnp.mapper.CartCheckoutRecordMapper;
import com.yxnp.mapper.SupplyInfoMapper;
import com.yxnp.mapper.SysUserMapper;
import com.yxnp.mapper.VirtualOrderItemMapper;
import com.yxnp.mapper.VirtualOrderMapper;
import com.yxnp.service.VirtualOrderService;
import java.math.BigDecimal;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.mock.web.MockHttpSession;

class BuyerCartServiceImplTest {

    private static final String CHECKOUT_KEY = "11111111-1111-4111-8111-111111111111";

    private SupplyInfoMapper supplyInfoMapper;

    private SysUserMapper sysUserMapper;

    private VirtualOrderService virtualOrderService;

    private CartCheckoutRecordMapper cartCheckoutRecordMapper;

    private VirtualOrderMapper virtualOrderMapper;

    private VirtualOrderItemMapper virtualOrderItemMapper;

    private BuyerCartServiceImpl service;

    private MockHttpSession session;

    @BeforeEach
    void setUp() {
        supplyInfoMapper = mock(SupplyInfoMapper.class);
        sysUserMapper = mock(SysUserMapper.class);
        virtualOrderService = mock(VirtualOrderService.class);
        cartCheckoutRecordMapper = mock(CartCheckoutRecordMapper.class);
        virtualOrderMapper = mock(VirtualOrderMapper.class);
        virtualOrderItemMapper = mock(VirtualOrderItemMapper.class);
        when(cartCheckoutRecordMapper.insert(any(CartCheckoutRecord.class)))
                .thenAnswer(invocation -> {
                    CartCheckoutRecord record = invocation.getArgument(0);
                    record.setId(90001L);
                    return 1;
                });
        when(cartCheckoutRecordMapper.touchProcessing(any(), anyString())).thenReturn(1);
        when(cartCheckoutRecordMapper.complete(any(), anyString(), anyString())).thenReturn(1);
        service = new BuyerCartServiceImpl(supplyInfoMapper, sysUserMapper, virtualOrderService,
                cartCheckoutRecordMapper, new ObjectMapper(),
                virtualOrderMapper, virtualOrderItemMapper);
        session = new MockHttpSession();
        active(10L);
        active(20L);
    }

    @Test
    void addMergesDuplicateAndUsesCurrentDatabasePrice() {
        when(supplyInfoMapper.selectBuyerSupplyById(5L))
                .thenReturn(supply(5L, "徐闻菠萝", "3.80"));

        BuyerCartResponse first = service.addItem(10L, session, add(5L, 10));
        BuyerCartResponse second = service.addItem(10L, session, add(5L, 5));

        assertThat(first.getItems()).hasSize(1);
        assertThat(second.getItems().get(0).getQuantity()).isEqualTo(15);
        assertThat(second.getItems().get(0).getPrice()).isEqualByComparingTo("3.80");
        assertThat(second.getItems().get(0).getSubtotal()).isEqualByComparingTo("57.00");
        assertThat(second.getTotalAmount()).isEqualByComparingTo("57.00");
        assertThat(second.getItems().get(0).isAvailable()).isTrue();
    }

    @Test
    void addRejectsInvalidQuantitiesAndHiddenSupply() {
        when(supplyInfoMapper.selectBuyerSupplyById(5L))
                .thenReturn(supply(5L, "徐闻菠萝", "3.80"));
        for (Integer invalid : new Integer[]{0, -1, null, 100000000}) {
            SupplyInfoBusinessException ex = catchThrowableOfType(
                    () -> service.addItem(10L, session, add(5L, invalid)),
                    SupplyInfoBusinessException.class);
            assertThat(ex.getCode()).isEqualTo("INVALID_REQUEST");
        }
        SupplyInfoBusinessException hidden = catchThrowableOfType(
                () -> service.addItem(10L, session, add(9L, 1)),
                SupplyInfoBusinessException.class);
        assertThat(hidden.getCode()).isEqualTo("SUPPLY_NOT_FOUND");
    }

    @Test
    void addAndUpdateRejectQuantitiesBeyondCurrentStock() {
        SupplyInfoResponse visible = supply(5L, "徐闻菠萝", "3.80");
        visible.setStock(new BigDecimal("3.00"));
        when(supplyInfoMapper.selectBuyerSupplyById(5L)).thenReturn(visible);

        OrderBusinessException addTooMany = catchThrowableOfType(
                () -> service.addItem(10L, session, add(5L, 4)),
                OrderBusinessException.class);
        assertThat(addTooMany.getCode()).isEqualTo("SUPPLY_STOCK_INSUFFICIENT");

        service.addItem(10L, session, add(5L, 3));
        CartItemUpdateRequest update = new CartItemUpdateRequest();
        update.setQuantity(4);
        OrderBusinessException updateTooMany = catchThrowableOfType(
                () -> service.updateItemQuantity(10L, session, 5L, update),
                OrderBusinessException.class);
        assertThat(updateTooMany.getCode()).isEqualTo("SUPPLY_STOCK_INSUFFICIENT");
    }

    @Test
    void cartIsIsolatedByBuyerEvenWhenBothUseTheSameHttpSession() {
        when(supplyInfoMapper.selectBuyerSupplyById(5L))
                .thenReturn(supply(5L, "徐闻菠萝", "3.80"));
        service.addItem(10L, session, add(5L, 2));
        service.addItem(20L, session, add(5L, 7));

        assertThat(service.getCart(10L, session).getItems().get(0).getQuantity()).isEqualTo(2);
        assertThat(service.getCart(20L, session).getItems().get(0).getQuantity()).isEqualTo(7);
    }

    @Test
    void cartRechecksCurrentStateAndExcludesUnavailableItemsFromTotal() {
        SupplyInfoResponse detail = supply(5L, "徐闻菠萝", "3.80");
        when(supplyInfoMapper.selectBuyerSupplyById(5L)).thenReturn(detail);
        service.addItem(10L, session, add(5L, 10));
        when(supplyInfoMapper.selectBuyerSupplyById(5L)).thenReturn(null);
        detail.setPrice(new BigDecimal("9.99"));
        when(supplyInfoMapper.selectResponseById(5L)).thenReturn(detail);

        BuyerCartItemResponse item = service.getCart(10L, session).getItems().get(0);
        assertThat(item.isAvailable()).isFalse();
        assertThat(item.getUnavailableReason()).isNotBlank();
        assertThat(item.getPrice()).isEqualByComparingTo("9.99");
        assertThat(item.getSubtotal()).isEqualByComparingTo("99.90");
        assertThat(service.getCart(10L, session).getTotalAmount()).isEqualByComparingTo("0.00");
    }

    @Test
    void cartMarksStockShortageAsUnavailableAndExcludesItFromTotal() {
        SupplyInfoResponse visible = supply(5L, "徐闻菠萝", "3.80");
        visible.setStock(new BigDecimal("8.00"));
        when(supplyInfoMapper.selectBuyerSupplyById(5L)).thenReturn(visible);
        service.addItem(10L, session, add(5L, 8));
        visible.setStock(new BigDecimal("7.00"));

        BuyerCartResponse cart = service.getCart(10L, session);

        assertThat(cart.getItems().get(0).isAvailable()).isFalse();
        assertThat(cart.getItems().get(0).getUnavailableReason()).contains("库存");
        assertThat(cart.getTotalAmount()).isEqualByComparingTo("0.00");
        visible.setStock(new BigDecimal("8.00"));
        assertThat(service.getCart(10L, session).getItems().get(0).isAvailable()).isTrue();
        assertThat(service.getCart(10L, session).getTotalAmount()).isEqualByComparingTo("30.40");
    }

    @Test
    void updateRechecksVisibilityAndRequiresCartMembership() {
        SupplyInfoResponse visible = supply(5L, "徐闻菠萝", "3.80");
        when(supplyInfoMapper.selectBuyerSupplyById(5L)).thenReturn(visible);
        service.addItem(10L, session, add(5L, 2));
        CartItemUpdateRequest request = new CartItemUpdateRequest();
        request.setQuantity(8);
        assertThat(service.updateItemQuantity(10L, session, 5L, request)
                .getItems().get(0).getQuantity()).isEqualTo(8);

        when(supplyInfoMapper.selectBuyerSupplyById(5L)).thenReturn(null);
        SupplyInfoBusinessException hidden = catchThrowableOfType(
                () -> service.updateItemQuantity(10L, session, 5L, request),
                SupplyInfoBusinessException.class);
        assertThat(hidden.getCode()).isEqualTo("SUPPLY_NOT_FOUND");

        when(supplyInfoMapper.selectBuyerSupplyById(5L)).thenReturn(visible);
        when(supplyInfoMapper.selectBuyerSupplyById(6L)).thenReturn(supply(6L, "廉江红橙", "5.60"));
        SupplyInfoBusinessException missing = catchThrowableOfType(
                () -> service.updateItemQuantity(10L, session, 6L, request),
                SupplyInfoBusinessException.class);
        assertThat(missing.getCode()).isEqualTo("CART_ITEM_NOT_FOUND");
    }

    @Test
    void deleteAndClearOnlyAffectCurrentUserCart() {
        when(supplyInfoMapper.selectBuyerSupplyById(5L)).thenReturn(supply(5L, "徐闻菠萝", "3.80"));
        when(supplyInfoMapper.selectBuyerSupplyById(6L)).thenReturn(supply(6L, "廉江红橙", "5.60"));
        service.addItem(10L, session, add(5L, 2));
        service.addItem(10L, session, add(6L, 3));
        service.addItem(20L, session, add(5L, 9));

        BuyerCartResponse afterDelete = service.removeItem(10L, session, 5L);
        assertThat(afterDelete.getItems()).extracting("supplyId").containsExactly(6L);
        assertThat(service.getCart(20L, session).getItems().get(0).getQuantity()).isEqualTo(9);

        BuyerCartResponse cleared = service.clearCart(10L, session);
        assertThat(cleared.getItems()).isEmpty();
        assertThat(cleared.getTotalAmount()).isEqualByComparingTo("0.00");
        assertThat(service.getCart(20L, session).getItems()).hasSize(1);
    }

    @Test
    void checkoutReusesOrderServiceWithDerivedKeysAndRemovesSuccesses() {
        when(supplyInfoMapper.selectBuyerSupplyById(5L)).thenReturn(supply(5L, "徐闻菠萝", "3.80"));
        when(supplyInfoMapper.selectBuyerSupplyById(6L)).thenReturn(supply(6L, "廉江红橙", "5.60"));
        service.addItem(10L, session, add(5L, 2));
        service.addItem(10L, session, add(6L, 3));
        OrderDetailResponse order101 = order(101L);
        OrderDetailResponse order102 = order(102L);
        when(virtualOrderService.createOrder(eq(10L), anyString(), any(OrderCreateRequest.class)))
                .thenReturn(OrderCreateResult.created(order101))
                .thenReturn(OrderCreateResult.created(order102));

        CartCheckoutResponse result = service.checkout(10L, session, CHECKOUT_KEY, checkout());

        assertThat(result.getSuccessCount()).isEqualTo(2);
        assertThat(result.getFailureCount()).isZero();
        assertThat(result.getResults()).extracting("orderId").containsExactly(101L, 102L);
        assertThat(result.getCart().getItems()).isEmpty();
        assertThat(result.getCart().getTotalAmount()).isEqualByComparingTo("0.00");
        ArgumentCaptor<String> keys = ArgumentCaptor.forClass(String.class);
        ArgumentCaptor<OrderCreateRequest> requests = ArgumentCaptor.forClass(OrderCreateRequest.class);
        verify(virtualOrderService, times(2)).createOrder(eq(10L), keys.capture(), requests.capture());
        assertThat(keys.getAllValues()).containsExactly(
                BuyerCartServiceImpl.deriveItemIdempotencyKey(CHECKOUT_KEY, 5L),
                BuyerCartServiceImpl.deriveItemIdempotencyKey(CHECKOUT_KEY, 6L));
        assertThat(requests.getAllValues().get(0).getQuantity()).isEqualByComparingTo("2");
        assertThat(requests.getAllValues().get(0).getContactName()).isEqualTo("张三");
        assertThat(requests.getAllValues().get(1).getSupplyInfoId()).isEqualTo(6L);
    }

    @Test
    void checkoutKeepsFailedItemsAndOnlyRemovesSuccesses() {
        when(supplyInfoMapper.selectBuyerSupplyById(5L)).thenReturn(supply(5L, "徐闻菠萝", "3.80"));
        when(supplyInfoMapper.selectBuyerSupplyById(6L)).thenReturn(supply(6L, "廉江红橙", "5.60"));
        service.addItem(10L, session, add(5L, 2));
        service.addItem(10L, session, add(6L, 3));
        SupplyInfoResponse hidden = supply(6L, "廉江红橙", "5.60");
        when(supplyInfoMapper.selectBuyerSupplyById(6L)).thenReturn(null);
        when(supplyInfoMapper.selectResponseById(6L)).thenReturn(hidden);
        OrderDetailResponse order101 = order(101L);
        when(virtualOrderService.createOrder(eq(10L), anyString(), any(OrderCreateRequest.class)))
                .thenReturn(OrderCreateResult.created(order101));

        CartCheckoutResponse result = service.checkout(10L, session, CHECKOUT_KEY, checkout());

        assertThat(result.getSuccessCount()).isEqualTo(1);
        assertThat(result.getFailureCount()).isEqualTo(1);
        CartCheckoutItemResult failure = result.getResults().get(1);
        assertThat(failure.isSuccess()).isFalse();
        assertThat(failure.getErrorCode()).isEqualTo("SUPPLY_NOT_AVAILABLE");
        assertThat(result.getCart().getItems()).extracting("supplyId").containsExactly(6L);
        assertThat(result.getCart().getItems().get(0).isAvailable()).isFalse();
        verify(virtualOrderService, times(1)).createOrder(eq(10L), anyString(),
                any(OrderCreateRequest.class));
    }

    @Test
    void checkoutReportsOrderBusinessErrorAndLeavesItemForRetry() {
        when(supplyInfoMapper.selectBuyerSupplyById(5L)).thenReturn(supply(5L, "徐闻菠萝", "3.80"));
        service.addItem(10L, session, add(5L, 2));
        when(virtualOrderService.createOrder(eq(10L), anyString(), any(OrderCreateRequest.class)))
                .thenThrow(OrderBusinessException.conflict("ORDER_STATUS_CONFLICT", "订单状态冲突"));

        CartCheckoutResponse result = service.checkout(10L, session, CHECKOUT_KEY, checkout());

        assertThat(result.getFailureCount()).isEqualTo(1);
        assertThat(result.getResults().get(0).getErrorCode()).isEqualTo("ORDER_STATUS_CONFLICT");
        assertThat(result.getCart().getItems()).extracting("supplyId").containsExactly(5L);
    }

    @Test
    void checkoutReportsStockShortageAndLeavesItemForRetry() {
        when(supplyInfoMapper.selectBuyerSupplyById(5L)).thenReturn(supply(5L, "徐闻菠萝", "3.80"));
        service.addItem(10L, session, add(5L, 2));
        when(virtualOrderService.createOrder(eq(10L), anyString(), any(OrderCreateRequest.class)))
                .thenThrow(OrderBusinessException.supplyStockInsufficient());

        CartCheckoutResponse result = service.checkout(10L, session, CHECKOUT_KEY, checkout());

        assertThat(result.getFailureCount()).isEqualTo(1);
        assertThat(result.getResults().get(0).getErrorCode()).isEqualTo("SUPPLY_STOCK_INSUFFICIENT");
        assertThat(result.getCart().getItems()).extracting("supplyId").containsExactly(5L);
    }

    @Test
    void checkoutValidatesHeaderContactAndDoesNotTouchOrderServiceWhenInvalid() {
        OrderBusinessException missing = catchThrowableOfType(
                () -> service.checkout(10L, session, null, checkout()),
                OrderBusinessException.class);
        assertThat(missing.getCode()).isEqualTo("IDEMPOTENCY_KEY_REQUIRED");
        OrderBusinessException bad = catchThrowableOfType(
                () -> service.checkout(10L, session, "not-a-uuid", checkout()),
                OrderBusinessException.class);
        assertThat(bad.getCode()).isEqualTo("IDEMPOTENCY_KEY_REQUIRED");
        CartCheckoutRequest emptyContact = checkout();
        emptyContact.setContactName("   ");
        SupplyInfoBusinessException contact = catchThrowableOfType(
                () -> service.checkout(10L, session, CHECKOUT_KEY, emptyContact),
                SupplyInfoBusinessException.class);
        assertThat(contact.getCode()).isEqualTo("INVALID_REQUEST");
        verifyNoInteractions(virtualOrderService);
    }

    @Test
    void derivedIdempotencyKeyIsStableUuidAndDistinctPerItemAndCheckout() {
        String keyA = BuyerCartServiceImpl.deriveItemIdempotencyKey(CHECKOUT_KEY, 5L);
        assertThat(keyA).matches("[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}");
        assertThat(BuyerCartServiceImpl.deriveItemIdempotencyKey(CHECKOUT_KEY, 5L)).isEqualTo(keyA);
        assertThat(BuyerCartServiceImpl.deriveItemIdempotencyKey(CHECKOUT_KEY, 6L)).isNotEqualTo(keyA);
        assertThat(BuyerCartServiceImpl.deriveItemIdempotencyKey(
                "22222222-2222-4222-8222-222222222222", 5L)).isNotEqualTo(keyA);
    }

    @Test
    void inactiveAndNonBuyerCannotAccessCart() {
        when(sysUserMapper.selectCurrentUserById(10L)).thenReturn(user(10L, 1, 1));
        SupplyInfoBusinessException forbidden = catchThrowableOfType(
                () -> service.getCart(10L, session), SupplyInfoBusinessException.class);
        assertThat(forbidden.getCode()).isEqualTo("FORBIDDEN_ROLE");
        when(sysUserMapper.selectCurrentUserById(10L)).thenReturn(user(10L, 2, 0));
        SupplyInfoBusinessException disabled = catchThrowableOfType(
                () -> service.getCart(10L, session), SupplyInfoBusinessException.class);
        assertThat(disabled.getCode()).isEqualTo("ACCOUNT_DISABLED");
        verify(supplyInfoMapper, never()).selectBuyerSupplyById(any());
    }

    private void active(long userId) {
        when(sysUserMapper.selectCurrentUserById(userId)).thenReturn(user(userId, 2, 1));
    }

    private SysUser user(long id, int role, int status) {
        SysUser user = new SysUser();
        user.setId(id);
        user.setRole(role);
        user.setStatus(status);
        return user;
    }

    private SupplyInfoResponse supply(long id, String name, String price) {
        SupplyInfoResponse response = new SupplyInfoResponse();
        response.setId(id);
        response.setProductName(name);
        response.setFarmerUsername("farmer");
        response.setFarmerRealName("陈志强");
        response.setCategoryName("水果");
        response.setPrice(new BigDecimal(price));
        response.setStock(new BigDecimal("100000.00"));
        response.setUnit("斤");
        response.setOrigin("徐闻");
        response.setImageUrl("/images/" + id + ".png");
        return response;
    }

    private CartItemAddRequest add(Long supplyId, Integer quantity) {
        CartItemAddRequest request = new CartItemAddRequest();
        request.setSupplyInfoId(supplyId);
        request.setQuantity(quantity);
        return request;
    }

    private CartCheckoutRequest checkout() {
        CartCheckoutRequest request = new CartCheckoutRequest();
        request.setContactName("  张三  ");
        request.setContactPhone("13800000004");
        request.setShippingAddress("广东省徐闻县");
        return request;
    }

    private OrderDetailResponse order(long orderId) {
        OrderDetailResponse order = mock(OrderDetailResponse.class);
        when(order.getOrderId()).thenReturn(orderId);
        when(order.getOrderNo()).thenReturn("YXNP" + orderId);
        when(order.getOrderAmount()).thenReturn(new BigDecimal("38.00"));
        return order;
    }
}
