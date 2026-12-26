package com.yxnp.service.impl;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.yxnp.dto.AdminOrderPageResponse;
import com.yxnp.dto.AdminOrderResponse;
import com.yxnp.dto.OrderDetailResponse;
import com.yxnp.dto.OrderPageResponse;
import com.yxnp.entity.SysUser;
import com.yxnp.entity.VirtualOrder;
import com.yxnp.entity.VirtualOrderItem;
import com.yxnp.exception.OrderBusinessException;
import com.yxnp.mapper.SysUserMapper;
import com.yxnp.mapper.VirtualOrderItemMapper;
import com.yxnp.mapper.VirtualOrderMapper;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.Collections;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.function.Executable;
import org.springframework.http.HttpStatus;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.SimpleTransactionStatus;

/**
 * 订单查询与农户确认的纯单元测试，不连接数据库。
 */
class VirtualOrderQueryServiceImplTest {

    private static final Long ADMIN_ID = 1L;
    private static final Long FARMER_ID = 2L;
    private static final Long BUYER_ID = 4L;
    private static final Long ORDER_ID = 77L;
    private static final LocalDateTime NOW = LocalDateTime.of(2026, 12, 22, 14, 0, 0);

    private VirtualOrderMapper orderMapper;
    private VirtualOrderItemMapper itemMapper;
    private SysUserMapper userMapper;
    private PlatformTransactionManager transactionManager;
    private VirtualOrderServiceImpl service;

    @BeforeEach
    void setUp() {
        orderMapper = mock(VirtualOrderMapper.class);
        itemMapper = mock(VirtualOrderItemMapper.class);
        userMapper = mock(SysUserMapper.class);
        transactionManager = mock(PlatformTransactionManager.class);
        when(transactionManager.getTransaction(any(TransactionDefinition.class)))
                .thenAnswer(invocation -> new SimpleTransactionStatus());
        when(userMapper.selectCurrentUserById(ADMIN_ID)).thenReturn(user(ADMIN_ID, 3, 1));
        when(userMapper.selectCurrentUserById(FARMER_ID)).thenReturn(user(FARMER_ID, 1, 1));
        when(userMapper.selectCurrentUserById(BUYER_ID)).thenReturn(user(BUYER_ID, 2, 1));
        service = new VirtualOrderServiceImpl(orderMapper, itemMapper, userMapper,
                transactionManager);
    }

    @Test
    void buyerQueryReturnsRequestedPageWithItemsAndStatistics() {
        VirtualOrder first = order(71L, 0);
        VirtualOrder second = order(70L, 0);
        when(orderMapper.countForBuyer(BUYER_ID, 1)).thenReturn(12L);
        when(orderMapper.selectForBuyer(BUYER_ID, 1, false, 5L, 5))
                .thenReturn(Arrays.asList(first, second));
        when(itemMapper.selectByOrderIds(anyList()))
                .thenReturn(Arrays.asList(item(71L), item(70L)));

        OrderPageResponse result = service.getMyOrders(BUYER_ID, 1, 2, 5, null);

        assertThat(result.getTotal()).isEqualTo(12L);
        assertThat(result.getPage()).isEqualTo(2);
        assertThat(result.getPageSize()).isEqualTo(5);
        assertThat(result.getTotalPages()).isEqualTo(3L);
        assertThat(result.getRecords()).hasSize(2);
        assertThat(result.getRecords().get(0).getOrderId()).isEqualTo(71L);
        assertThat(result.getRecords().get(0).getItem().getProductName())
                .isEqualTo("TEST_ORDER_测试商品");
        verify(orderMapper).selectForBuyer(BUYER_ID, 1, false, 5L, 5);
    }

    @Test
    void farmerQueryUsesItemOwnershipFilterAndSortOption() {
        VirtualOrder first = order(61L, 0);
        when(orderMapper.countForFarmer(FARMER_ID, null)).thenReturn(1L);
        when(orderMapper.selectForFarmer(FARMER_ID, null, true, 0L, 10))
                .thenReturn(Collections.singletonList(first));
        when(itemMapper.selectByOrderIds(anyList()))
                .thenReturn(Collections.singletonList(item(61L)));

        OrderPageResponse result = service.getFarmerOrders(FARMER_ID, null, 1, 10, " OLDEST ");

        assertThat(result.getTotalPages()).isEqualTo(1L);
        assertThat(result.getRecords().get(0).getOrderId()).isEqualTo(61L);
        verify(orderMapper).selectForFarmer(FARMER_ID, null, true, 0L, 10);
    }

    @Test
    void adminQueryPassesStatusAndOrderNoKeyword() {
        VirtualOrder order = order(ORDER_ID, 1);
        when(orderMapper.countForAdmin(1, "YXNP77", null, null, null, null, null))
                .thenReturn(1L);
        when(orderMapper.selectForAdmin(1, "YXNP77", null, null, null, null, null,
                true, 0L, 10))
                .thenReturn(Collections.singletonList(order));
        when(itemMapper.selectByOrderIds(anyList())).thenReturn(Collections.singletonList(item(ORDER_ID)));

        AdminOrderPageResponse result = service.getAdminOrders(ADMIN_ID, 1, "  YXNP77  ",
                null, null, null, null, null, 1, 10, "oldest");

        assertThat(result.getRecords()).hasSize(1);
        verify(orderMapper).selectForAdmin(1, "YXNP77", null, null, null, null, null,
                true, 0L, 10);
    }

    @Test
    void adminQueryPassesAllOptionalFiltersAndUsesExclusiveEndOfDayBoundary() {
        VirtualOrder order = order(ORDER_ID, 2);
        order.setPayStatus(1);
        order.setBuyerName("林海");
        order.setFarmerName("陈志强");
        LocalDateTime start = LocalDateTime.of(2026, 12, 1, 0, 0, 0);
        LocalDateTime endExclusive = LocalDateTime.of(2026, 12, 22, 0, 0, 0);
        when(orderMapper.countForAdmin(2, "YXNP77", BUYER_ID, FARMER_ID, 1,
                start, endExclusive)).thenReturn(1L);
        when(orderMapper.selectForAdmin(2, "YXNP77", BUYER_ID, FARMER_ID, 1,
                start, endExclusive, false, 0L, 10))
                .thenReturn(Collections.singletonList(order));
        when(itemMapper.selectByOrderIds(anyList())).thenReturn(Collections.singletonList(item(ORDER_ID)));

        AdminOrderPageResponse result = service.getAdminOrders(ADMIN_ID, 2, "  YXNP77  ",
                BUYER_ID, FARMER_ID, 1, " 2026-12-01 ", "2026-12-21", 1, 10, null);

        AdminOrderResponse record = result.getRecords().get(0);
        assertThat(result.getTotal()).isEqualTo(1L);
        assertThat(record.getBuyerName()).isEqualTo("林海");
        assertThat(record.getFarmerName()).isEqualTo("陈志强");
        assertThat(record.getPayStatus()).isEqualTo(1);
        verify(orderMapper).countForAdmin(2, "YXNP77", BUYER_ID, FARMER_ID, 1,
                start, endExclusive);
        verify(orderMapper).selectForAdmin(2, "YXNP77", BUYER_ID, FARMER_ID, 1,
                start, endExclusive, false, 0L, 10);
    }

    @Test
    void adminQueryAllowsSameDayRangeAndEmptyResultSkipsRecordQuery() {
        LocalDateTime start = LocalDateTime.of(2026, 12, 21, 0, 0, 0);
        LocalDateTime endExclusive = LocalDateTime.of(2026, 12, 22, 0, 0, 0);
        when(orderMapper.countForAdmin(null, null, null, null, null, start, endExclusive))
                .thenReturn(0L);

        AdminOrderPageResponse result = service.getAdminOrders(ADMIN_ID, null, null,
                null, null, null, "2026-12-21", "2026-12-21", 1, 10, null);

        assertThat(result.getRecords()).isEmpty();
        assertThat(result.getTotalPages()).isZero();
        verify(orderMapper, never()).selectForAdmin(any(), any(), any(), any(), any(), any(),
                any(), anyBoolean(), anyLong(), anyInt());
    }

    @Test
    void adminQueryRejectsInvalidDatesPayStatusAndIdsBeforeMapperQueries() {
        expectBusinessError(HttpStatus.BAD_REQUEST, "INVALID_REQUEST",
                () -> service.getAdminOrders(ADMIN_ID, null, null, 0L, null, null,
                        null, null, 1, 10, null));
        expectBusinessError(HttpStatus.BAD_REQUEST, "INVALID_REQUEST",
                () -> service.getAdminOrders(ADMIN_ID, null, null, null, -1L, null,
                        null, null, 1, 10, null));
        expectBusinessError(HttpStatus.BAD_REQUEST, "INVALID_REQUEST",
                () -> service.getAdminOrders(ADMIN_ID, null, null, null, null, 2,
                        null, null, 1, 10, null));
        expectBusinessError(HttpStatus.BAD_REQUEST, "INVALID_REQUEST",
                () -> service.getAdminOrders(ADMIN_ID, null, null, null, null, null,
                        "2026-02-30", null, 1, 10, null));
        expectBusinessError(HttpStatus.BAD_REQUEST, "INVALID_REQUEST",
                () -> service.getAdminOrders(ADMIN_ID, null, null, null, null, null,
                        "2026/12/01", null, 1, 10, null));
        expectBusinessError(HttpStatus.BAD_REQUEST, "INVALID_REQUEST",
                () -> service.getAdminOrders(ADMIN_ID, null, null, null, null, null,
                        "2026-12-22", "2026-12-21", 1, 10, null));
        verify(orderMapper, never()).countForAdmin(any(), any(), any(), any(), any(), any(), any());
    }

    @Test
    void adminDetailUsesAdminOnlyQueryAndReturnsDisplayNames() {
        VirtualOrder order = order(ORDER_ID, 2);
        order.setBuyerName("林海");
        order.setFarmerName("陈志强");
        when(orderMapper.selectForAdminById(ORDER_ID)).thenReturn(order);
        when(itemMapper.selectByOrderId(ORDER_ID)).thenReturn(item(ORDER_ID));

        AdminOrderResponse result = service.getAdminOrderDetail(ADMIN_ID, ORDER_ID);

        assertThat(result.getOrderId()).isEqualTo(ORDER_ID);
        assertThat(result.getBuyerName()).isEqualTo("林海");
        assertThat(result.getFarmerName()).isEqualTo("陈志强");
        assertThat(result.getItem().getProductName()).isEqualTo("TEST_ORDER_测试商品");
        verify(orderMapper).selectForAdminById(ORDER_ID);
    }

    @Test
    void adminDetailRejectsWrongRoleInvalidIdAndMissingOrderSafely() {
        expectBusinessError(HttpStatus.FORBIDDEN, "FORBIDDEN_ROLE",
                () -> service.getAdminOrderDetail(BUYER_ID, ORDER_ID));
        expectBusinessError(HttpStatus.BAD_REQUEST, "INVALID_REQUEST",
                () -> service.getAdminOrderDetail(ADMIN_ID, 0L));
        when(orderMapper.selectForAdminById(999L)).thenReturn(null);
        expectBusinessError(HttpStatus.NOT_FOUND, "ORDER_NOT_FOUND",
                () -> service.getAdminOrderDetail(ADMIN_ID, 999L));
    }

    @Test
    void emptyResultSkipsRecordQuery() {
        when(orderMapper.countForBuyer(BUYER_ID, null)).thenReturn(0L);

        OrderPageResponse result = service.getMyOrders(BUYER_ID, null, 1, 10, "newest");

        assertThat(result.getRecords()).isEmpty();
        assertThat(result.getTotal()).isZero();
        assertThat(result.getTotalPages()).isZero();
        verify(orderMapper, never()).selectForBuyer(any(), any(), anyBoolean(), anyLong(), anyInt());
    }

    @Test
    void invalidPageSizeAndSortAreRejectedBeforeMapperQueries() {
        expectBusinessError(HttpStatus.BAD_REQUEST, "INVALID_REQUEST",
                () -> service.getMyOrders(BUYER_ID, null, 0, 10, null));
        expectBusinessError(HttpStatus.BAD_REQUEST, "INVALID_REQUEST",
                () -> service.getMyOrders(BUYER_ID, null, 1, 0, null));
        expectBusinessError(HttpStatus.BAD_REQUEST, "INVALID_REQUEST",
                () -> service.getMyOrders(BUYER_ID, null, 1, 101, null));
        expectBusinessError(HttpStatus.BAD_REQUEST, "INVALID_REQUEST",
                () -> service.getMyOrders(BUYER_ID, null, 1, 10, "priceAsc"));
        verify(orderMapper, never()).countForBuyer(any(), any());
    }

    @Test
    void invalidStatusFilterIsRejected() {
        expectBusinessError(HttpStatus.BAD_REQUEST, "INVALID_REQUEST",
                () -> service.getAdminOrders(ADMIN_ID, 5, null, null, null, null,
                        null, null, 1, 10, null));
        expectBusinessError(HttpStatus.BAD_REQUEST, "INVALID_REQUEST",
                () -> service.getFarmerOrders(FARMER_ID, -1, 1, 10, null));
    }

    @Test
    void buyerCanReadOwnOrderDetailAndCannotReadAnotherBuyersOrder() {
        VirtualOrder order = order(ORDER_ID, 0);
        when(orderMapper.selectById(ORDER_ID)).thenReturn(order);
        when(itemMapper.selectByOrderId(ORDER_ID)).thenReturn(item(ORDER_ID));

        OrderDetailResponse result = service.getOrderDetail(BUYER_ID, ORDER_ID);
        assertThat(result.getOrderId()).isEqualTo(ORDER_ID);
        assertThat(result.getBuyerId()).isEqualTo(BUYER_ID);
        assertThat(result.getItem().getQuantity()).isEqualByComparingTo("20.00");

        when(userMapper.selectCurrentUserById(5L)).thenReturn(user(5L, 2, 1));
        expectBusinessError(HttpStatus.FORBIDDEN, "ORDER_ACCESS_DENIED",
                () -> service.getOrderDetail(5L, ORDER_ID));
        verify(itemMapper).selectByOrderId(ORDER_ID);
    }

    @Test
    void farmerCanReadOnlyOrderOwnedThroughItemSupplyAndAdminCanReadAny() {
        VirtualOrder order = order(ORDER_ID, 0);
        when(orderMapper.selectById(ORDER_ID)).thenReturn(order);
        when(itemMapper.selectByOrderId(ORDER_ID)).thenReturn(item(ORDER_ID));
        when(orderMapper.countFarmerOwnedOrder(ORDER_ID, FARMER_ID)).thenReturn(1);
        when(orderMapper.countFarmerOwnedOrder(ORDER_ID, 9L)).thenReturn(0);
        when(userMapper.selectCurrentUserById(9L)).thenReturn(user(9L, 1, 1));

        assertThat(service.getOrderDetail(FARMER_ID, ORDER_ID).getOrderId()).isEqualTo(ORDER_ID);
        assertThat(service.getOrderDetail(ADMIN_ID, ORDER_ID).getOrderId()).isEqualTo(ORDER_ID);
        expectBusinessError(HttpStatus.FORBIDDEN, "ORDER_ACCESS_DENIED",
                () -> service.getOrderDetail(9L, ORDER_ID));
    }

    @Test
    void missingOrInvalidOrderIdIsReportedWithoutLeakingInternalError() {
        when(orderMapper.selectById(999L)).thenReturn(null);
        expectBusinessError(HttpStatus.NOT_FOUND, "ORDER_NOT_FOUND",
                () -> service.getOrderDetail(BUYER_ID, 999L));
        expectBusinessError(HttpStatus.BAD_REQUEST, "INVALID_REQUEST",
                () -> service.getOrderDetail(BUYER_ID, 0L));
        expectBusinessError(HttpStatus.BAD_REQUEST, "INVALID_REQUEST",
                () -> service.getOrderDetail(BUYER_ID, null));
    }

    @Test
    void wrongRoleAndUnknownOrDisabledSessionUserCannotQuery() {
        expectBusinessError(HttpStatus.FORBIDDEN, "FORBIDDEN_ROLE",
                () -> service.getMyOrders(FARMER_ID, null, 1, 10, null));
        expectBusinessError(HttpStatus.FORBIDDEN, "FORBIDDEN_ROLE",
                () -> service.getAdminOrders(BUYER_ID, null, null, null, null, null,
                        null, null, 1, 10, null));
        when(userMapper.selectCurrentUserById(404L)).thenReturn(null);
        expectBusinessError(HttpStatus.UNAUTHORIZED, "UNAUTHENTICATED",
                () -> service.getFarmerOrders(404L, null, 1, 10, null));
        when(userMapper.selectCurrentUserById(4L)).thenReturn(user(4L, 2, 0));
        expectBusinessError(HttpStatus.FORBIDDEN, "ACCOUNT_DISABLED",
                () -> service.getMyOrders(4L, null, 1, 10, null));
    }

    @Test
    void farmerConfirmsPendingOrderAndKeepsPaymentStateUntouched() {
        VirtualOrder pending = order(ORDER_ID, 0);
        VirtualOrder confirmed = order(ORDER_ID, 1);
        when(orderMapper.selectByIdForUpdate(ORDER_ID)).thenReturn(pending);
        when(orderMapper.countFarmerOwnedOrder(ORDER_ID, FARMER_ID)).thenReturn(1);
        when(orderMapper.confirmPendingOrder(ORDER_ID, FARMER_ID)).thenReturn(1);
        when(orderMapper.selectById(ORDER_ID)).thenReturn(confirmed);
        when(itemMapper.selectByOrderId(ORDER_ID)).thenReturn(item(ORDER_ID));

        OrderDetailResponse result = service.confirmOrder(FARMER_ID, ORDER_ID);

        assertThat(result.getOrderStatus()).isEqualTo(1);
        assertThat(result.getPayStatus()).isZero();
        assertThat(result.getPayTime()).isNull();
        assertThat(result.getOrderAmount()).isEqualByComparingTo("76.00");
        verify(orderMapper).confirmPendingOrder(ORDER_ID, FARMER_ID);
        verify(orderMapper).selectByIdForUpdate(ORDER_ID);
        verify(transactionManager).commit(any(org.springframework.transaction.TransactionStatus.class));
        verify(transactionManager, never()).rollback(any(org.springframework.transaction.TransactionStatus.class));
    }

    @Test
    void nonOwnerAndNonFarmerCannotConfirm() {
        VirtualOrder pending = order(ORDER_ID, 0);
        when(orderMapper.selectByIdForUpdate(ORDER_ID)).thenReturn(pending);
        when(orderMapper.countFarmerOwnedOrder(ORDER_ID, 9L)).thenReturn(0);
        when(userMapper.selectCurrentUserById(9L)).thenReturn(user(9L, 1, 1));

        expectBusinessError(HttpStatus.FORBIDDEN, "ORDER_ACCESS_DENIED",
                () -> service.confirmOrder(9L, ORDER_ID));
        verify(orderMapper, never()).confirmPendingOrder(any(), any());

        expectBusinessError(HttpStatus.FORBIDDEN, "FORBIDDEN_ROLE",
                () -> service.confirmOrder(BUYER_ID, ORDER_ID));
        expectBusinessError(HttpStatus.FORBIDDEN, "FORBIDDEN_ROLE",
                () -> service.confirmOrder(ADMIN_ID, ORDER_ID));
    }

    @Test
    void repeatedConfirmationAndOtherStatusesAreConflicts() {
        when(orderMapper.selectByIdForUpdate(ORDER_ID)).thenReturn(order(ORDER_ID, 1));
        when(orderMapper.countFarmerOwnedOrder(ORDER_ID, FARMER_ID)).thenReturn(1);
        expectBusinessError(HttpStatus.CONFLICT, "ORDER_ALREADY_CONFIRMED",
                () -> service.confirmOrder(FARMER_ID, ORDER_ID));
        verify(orderMapper, never()).confirmPendingOrder(any(), any());

        when(orderMapper.selectByIdForUpdate(ORDER_ID)).thenReturn(order(ORDER_ID, 2));
        expectBusinessError(HttpStatus.CONFLICT, "ORDER_STATUS_CONFLICT",
                () -> service.confirmOrder(FARMER_ID, ORDER_ID));
    }

    @Test
    void invalidConfirmTargetsAndLostConditionalUpdateAreReportedSafely() {
        when(orderMapper.selectByIdForUpdate(999L)).thenReturn(null);
        expectBusinessError(HttpStatus.NOT_FOUND, "ORDER_NOT_FOUND",
                () -> service.confirmOrder(FARMER_ID, 999L));
        expectBusinessError(HttpStatus.BAD_REQUEST, "INVALID_REQUEST",
                () -> service.confirmOrder(FARMER_ID, -1L));
        expectBusinessError(HttpStatus.UNAUTHORIZED, "UNAUTHENTICATED",
                () -> service.confirmOrder(404L, ORDER_ID));
        when(userMapper.selectCurrentUserById(4L)).thenReturn(user(4L, 2, 0));
        expectBusinessError(HttpStatus.FORBIDDEN, "ACCOUNT_DISABLED",
                () -> service.confirmOrder(4L, ORDER_ID));
    }

    @Test
    void conditionalUpdateAffectedZeroIsClassifiedAsAlreadyConfirmedWhenStateIsOne() {
        when(orderMapper.selectByIdForUpdate(ORDER_ID)).thenReturn(order(ORDER_ID, 0));
        when(orderMapper.countFarmerOwnedOrder(ORDER_ID, FARMER_ID)).thenReturn(1);
        when(orderMapper.confirmPendingOrder(ORDER_ID, FARMER_ID)).thenReturn(0);
        when(orderMapper.selectById(ORDER_ID)).thenReturn(order(ORDER_ID, 1));

        expectBusinessError(HttpStatus.CONFLICT, "ORDER_ALREADY_CONFIRMED",
                () -> service.confirmOrder(FARMER_ID, ORDER_ID));
    }

    @Test
    void farmerReadsAndClearsCompletedOrderUnreadUsingLoginUser() {
        when(orderMapper.countFarmerCompletedUnread(FARMER_ID)).thenReturn(2L);

        assertThat(service.getFarmerCompletedUnreadCount(FARMER_ID)).isEqualTo(2L);

        service.markFarmerCompletedUnreadAsRead(FARMER_ID);

        verify(orderMapper).countFarmerCompletedUnread(FARMER_ID);
        verify(orderMapper).markFarmerCompletedUnreadAsRead(FARMER_ID);
    }

    @Test
    void nonFarmerCannotReadOrClearCompletedOrderUnread() {
        expectBusinessError(HttpStatus.FORBIDDEN, "FORBIDDEN_ROLE",
                () -> service.getFarmerCompletedUnreadCount(BUYER_ID));
        expectBusinessError(HttpStatus.FORBIDDEN, "FORBIDDEN_ROLE",
                () -> service.markFarmerCompletedUnreadAsRead(BUYER_ID));
        verify(orderMapper, never()).countFarmerCompletedUnread(anyLong());
        verify(orderMapper, never()).markFarmerCompletedUnreadAsRead(anyLong());
    }

    private void expectBusinessError(HttpStatus status, String code, Executable executable) {
        OrderBusinessException ex = assertThrows(OrderBusinessException.class, executable);
        assertThat(ex.getStatus()).isEqualTo(status);
        assertThat(ex.getCode()).isEqualTo(code);
    }

    private SysUser user(Long id, int role, int status) {
        SysUser user = new SysUser();
        user.setId(id);
        user.setRole(role);
        user.setStatus(status);
        return user;
    }

    private VirtualOrder order(long id, int status) {
        VirtualOrder order = new VirtualOrder();
        order.setId(id);
        order.setOrderNo(String.format("YXNP%028X", id));
        order.setSupplyInfoId(20001L);
        order.setBuyerId(BUYER_ID);
        order.setFarmerId(FARMER_ID);
        order.setOrderAmount(new BigDecimal("76.00"));
        order.setOrderStatus(status);
        order.setPayStatus(0);
        order.setPayMethod("SIMULATED");
        order.setContactName("TEST_ORDER_测试联系人");
        order.setContactPhone("19900002001");
        order.setShippingAddress("TEST_ORDER_测试收货地址 100 号");
        order.setCreateTime(NOW.plusMinutes(id));
        order.setUpdateTime(NOW.plusMinutes(id));
        return order;
    }

    private VirtualOrderItem item(long orderId) {
        VirtualOrderItem item = new VirtualOrderItem();
        item.setId(orderId + 1000L);
        item.setOrderId(orderId);
        item.setSupplyInfoId(20001L);
        item.setProductName("TEST_ORDER_测试商品");
        item.setProductPrice(new BigDecimal("3.80"));
        item.setQuantity(new BigDecimal("20.00"));
        item.setUnit("箱");
        item.setSubtotal(new BigDecimal("76.00"));
        item.setCreateTime(NOW.plusMinutes(orderId));
        return item;
    }
}
