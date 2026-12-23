package com.yxnp.service.impl;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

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
import java.util.Collections;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.function.Executable;
import org.mockito.ArgumentCaptor;
import org.springframework.http.HttpStatus;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.TransactionStatus;
import org.springframework.transaction.support.SimpleTransactionStatus;

/**
 * 农户发货与采购商收货的纯单元测试，不连接数据库。
 */
class VirtualOrderShipReceiveServiceImplTest {

    private static final Long ADMIN_ID = 1L;
    private static final Long FARMER_ID = 2L;
    private static final Long BUYER_ID = 4L;
    private static final Long ORDER_ID = 88L;
    private static final LocalDateTime NOW = LocalDateTime.of(2026, 12, 22, 16, 0, 0);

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
    void farmerShippingQueryUsesFixedStatusTwoAndSessionUserId() {
        when(orderMapper.countForFarmer(FARMER_ID, 2)).thenReturn(1L);
        when(orderMapper.selectForFarmer(FARMER_ID, 2, false, 0L, 10))
                .thenReturn(Collections.singletonList(order(ORDER_ID, 2)));
        when(itemMapper.selectByOrderIds(anyList()))
                .thenReturn(Collections.singletonList(item(ORDER_ID)));

        OrderPageResponse result = service.getFarmerShippingOrders(FARMER_ID, 1, 10, null);

        assertThat(result.getTotal()).isEqualTo(1L);
        assertThat(result.getRecords()).hasSize(1);
        assertThat(result.getRecords().get(0).getOrderStatus()).isEqualTo(2);
        verify(orderMapper).countForFarmer(FARMER_ID, 2);
        verify(orderMapper).selectForFarmer(FARMER_ID, 2, false, 0L, 10);
    }

    @Test
    void buyerShippedQueryUsesFixedStatusThreeAndSessionUserId() {
        when(orderMapper.countForBuyer(BUYER_ID, 3)).thenReturn(1L);
        when(orderMapper.selectForBuyer(BUYER_ID, 3, true, 0L, 10))
                .thenReturn(Collections.singletonList(order(ORDER_ID, 3)));
        when(itemMapper.selectByOrderIds(anyList()))
                .thenReturn(Collections.singletonList(item(ORDER_ID)));

        OrderPageResponse result = service.getBuyerShippedOrders(BUYER_ID, 1, 10, "oldest");

        assertThat(result.getRecords()).hasSize(1);
        assertThat(result.getRecords().get(0).getOrderStatus()).isEqualTo(3);
        verify(orderMapper).countForBuyer(BUYER_ID, 3);
        verify(orderMapper).selectForBuyer(BUYER_ID, 3, true, 0L, 10);
    }

    @Test
    void shippingQueriesRejectWrongRoleAndInvalidPagination() {
        expectBusinessError(HttpStatus.FORBIDDEN, "FORBIDDEN_ROLE",
                () -> service.getFarmerShippingOrders(BUYER_ID, 1, 10, null));
        expectBusinessError(HttpStatus.FORBIDDEN, "FORBIDDEN_ROLE",
                () -> service.getBuyerShippedOrders(FARMER_ID, 1, 10, null));
        expectBusinessError(HttpStatus.BAD_REQUEST, "INVALID_REQUEST",
                () -> service.getFarmerShippingOrders(FARMER_ID, 0, 10, null));
        expectBusinessError(HttpStatus.BAD_REQUEST, "INVALID_REQUEST",
                () -> service.getBuyerShippedOrders(BUYER_ID, 1, 101, null));
    }

    @Test
    void farmerShipsPaidPendingOrderAndKeepsPaymentFieldsUntouched() {
        VirtualOrder pending = order(ORDER_ID, 2);
        pending.setPayStatus(1);
        pending.setPayTime(NOW.minusHours(1));
        when(orderMapper.selectByIdForUpdate(ORDER_ID)).thenReturn(pending);
        when(orderMapper.countFarmerOwnedOrder(ORDER_ID, FARMER_ID)).thenReturn(1);
        when(orderMapper.shipPaidOrder(eq(ORDER_ID), eq(FARMER_ID), any(LocalDateTime.class)))
                .thenReturn(1);
        VirtualOrder shipped = order(ORDER_ID, 3);
        shipped.setPayStatus(1);
        shipped.setPayTime(NOW.minusHours(1));
        shipped.setShipTime(NOW);
        when(orderMapper.selectById(ORDER_ID)).thenReturn(shipped);
        when(itemMapper.selectByOrderId(ORDER_ID)).thenReturn(item(ORDER_ID));

        LocalDateTime before = LocalDateTime.now();
        OrderDetailResponse result = service.shipOrder(FARMER_ID, ORDER_ID);
        LocalDateTime after = LocalDateTime.now();

        assertThat(result.getOrderStatus()).isEqualTo(3);
        assertThat(result.getPayStatus()).isEqualTo(1);
        assertThat(result.getPayTime()).isEqualTo(NOW.minusHours(1));
        assertThat(result.getOrderAmount()).isEqualByComparingTo("76.00");
        ArgumentCaptor<LocalDateTime> captor = ArgumentCaptor.forClass(LocalDateTime.class);
        verify(orderMapper).shipPaidOrder(eq(ORDER_ID), eq(FARMER_ID), captor.capture());
        assertThat(captor.getValue()).isAfterOrEqualTo(before).isBeforeOrEqualTo(after);
        verify(transactionManager).commit(any(TransactionStatus.class));
        verify(transactionManager, never()).rollback(any(TransactionStatus.class));
    }

    @Test
    void shipRejectsWrongRoleDisabledUserMissingOrderAndNonOwner() {
        expectBusinessError(HttpStatus.FORBIDDEN, "FORBIDDEN_ROLE",
                () -> service.shipOrder(BUYER_ID, ORDER_ID));
        expectBusinessError(HttpStatus.FORBIDDEN, "FORBIDDEN_ROLE",
                () -> service.shipOrder(ADMIN_ID, ORDER_ID));
        when(userMapper.selectCurrentUserById(9L)).thenReturn(user(9L, 1, 0));
        expectBusinessError(HttpStatus.FORBIDDEN, "ACCOUNT_DISABLED",
                () -> service.shipOrder(9L, ORDER_ID));

        when(orderMapper.selectByIdForUpdate(999L)).thenReturn(null);
        expectBusinessError(HttpStatus.NOT_FOUND, "ORDER_NOT_FOUND",
                () -> service.shipOrder(FARMER_ID, 999L));

        when(orderMapper.selectByIdForUpdate(ORDER_ID)).thenReturn(order(ORDER_ID, 2));
        when(orderMapper.countFarmerOwnedOrder(ORDER_ID, FARMER_ID)).thenReturn(0);
        expectBusinessError(HttpStatus.FORBIDDEN, "ORDER_ACCESS_DENIED",
                () -> service.shipOrder(FARMER_ID, ORDER_ID));
        verify(orderMapper, never()).shipPaidOrder(any(), any(), any());
    }

    @Test
    void shipRejectsNonPendingStatesAndClassifiesRepeatedShipment() {
        when(orderMapper.countFarmerOwnedOrder(ORDER_ID, FARMER_ID)).thenReturn(1);
        when(orderMapper.selectByIdForUpdate(ORDER_ID))
                .thenReturn(order(ORDER_ID, 0), order(ORDER_ID, 1),
                        order(ORDER_ID, 3), order(ORDER_ID, 4));
        expectBusinessError(HttpStatus.CONFLICT, "ORDER_STATUS_CONFLICT",
                () -> service.shipOrder(FARMER_ID, ORDER_ID));
        expectBusinessError(HttpStatus.CONFLICT, "ORDER_STATUS_CONFLICT",
                () -> service.shipOrder(FARMER_ID, ORDER_ID));
        expectBusinessError(HttpStatus.CONFLICT, "ORDER_ALREADY_SHIPPED",
                () -> service.shipOrder(FARMER_ID, ORDER_ID));
        expectBusinessError(HttpStatus.CONFLICT, "ORDER_STATUS_CONFLICT",
                () -> service.shipOrder(FARMER_ID, ORDER_ID));
        verify(orderMapper, never()).shipPaidOrder(any(), any(), any());
    }

    @Test
    void shipRejectsUnpaidOrderInPaidPendingStatus() {
        when(orderMapper.selectByIdForUpdate(ORDER_ID)).thenReturn(order(ORDER_ID, 2));
        when(orderMapper.countFarmerOwnedOrder(ORDER_ID, FARMER_ID)).thenReturn(1);

        expectBusinessError(HttpStatus.CONFLICT, "ORDER_NOT_PAID",
                () -> service.shipOrder(FARMER_ID, ORDER_ID));

        verify(orderMapper, never()).shipPaidOrder(any(), any(), any());
        verify(transactionManager).rollback(any(TransactionStatus.class));
    }

    @Test
    void buyerPaysConfirmedOrderWithSimulatedPaymentAndServerTime() {
        VirtualOrder confirmed = order(ORDER_ID, 1);
        VirtualOrder paid = order(ORDER_ID, 2);
        paid.setPayStatus(1);
        paid.setPayMethod("SIMULATED");
        when(orderMapper.selectByIdForUpdate(ORDER_ID)).thenReturn(confirmed);
        when(orderMapper.payConfirmedOrder(eq(ORDER_ID), eq(BUYER_ID), any(LocalDateTime.class)))
                .thenAnswer(invocation -> {
                    paid.setPayTime(invocation.getArgument(2));
                    return 1;
                });
        when(orderMapper.selectById(ORDER_ID)).thenReturn(paid);
        when(itemMapper.selectByOrderId(ORDER_ID)).thenReturn(item(ORDER_ID));

        LocalDateTime before = LocalDateTime.now();
        OrderDetailResponse result = service.payOrder(BUYER_ID, ORDER_ID);
        LocalDateTime after = LocalDateTime.now();

        assertThat(result.getOrderStatus()).isEqualTo(2);
        assertThat(result.getPayStatus()).isEqualTo(1);
        assertThat(result.getPayMethod()).isEqualTo("SIMULATED");
        assertThat(result.getPayTime()).isNotNull().isAfterOrEqualTo(before)
                .isBeforeOrEqualTo(after);
        ArgumentCaptor<LocalDateTime> captor = ArgumentCaptor.forClass(LocalDateTime.class);
        verify(orderMapper).payConfirmedOrder(eq(ORDER_ID), eq(BUYER_ID), captor.capture());
        assertThat(result.getPayTime()).isEqualTo(captor.getValue());
        verify(orderMapper).selectByIdForUpdate(ORDER_ID);
        verify(orderMapper).selectById(ORDER_ID);
        verify(transactionManager).commit(any(TransactionStatus.class));
        verify(transactionManager, never()).rollback(any(TransactionStatus.class));
    }

    @Test
    void payRejectsWrongRoleDisabledUserMissingOrderAndNonBuyer() {
        expectBusinessError(HttpStatus.FORBIDDEN, "FORBIDDEN_ROLE",
                () -> service.payOrder(FARMER_ID, ORDER_ID));
        expectBusinessError(HttpStatus.FORBIDDEN, "FORBIDDEN_ROLE",
                () -> service.payOrder(ADMIN_ID, ORDER_ID));
        when(userMapper.selectCurrentUserById(9L)).thenReturn(user(9L, 2, 0));
        expectBusinessError(HttpStatus.FORBIDDEN, "ACCOUNT_DISABLED",
                () -> service.payOrder(9L, ORDER_ID));

        when(orderMapper.selectByIdForUpdate(999L)).thenReturn(null);
        expectBusinessError(HttpStatus.NOT_FOUND, "ORDER_NOT_FOUND",
                () -> service.payOrder(BUYER_ID, 999L));

        when(userMapper.selectCurrentUserById(5L)).thenReturn(user(5L, 2, 1));
        when(orderMapper.selectByIdForUpdate(ORDER_ID)).thenReturn(order(ORDER_ID, 1));
        expectBusinessError(HttpStatus.FORBIDDEN, "ORDER_ACCESS_DENIED",
                () -> service.payOrder(5L, ORDER_ID));

        verify(orderMapper, never()).payConfirmedOrder(any(), any(), any());
        verify(transactionManager, times(2)).rollback(any(TransactionStatus.class));
        verify(transactionManager, never()).commit(any(TransactionStatus.class));
    }

    @Test
    void payRejectsUnconfirmedUnpaidAndAlreadyPaidOrders() {
        VirtualOrder paidConfirmed = order(ORDER_ID, 1);
        paidConfirmed.setPayStatus(1);
        VirtualOrder paidWaiting = order(ORDER_ID, 2);
        paidWaiting.setPayStatus(1);
        VirtualOrder paidShipped = order(ORDER_ID, 3);
        paidShipped.setPayStatus(1);
        VirtualOrder paidCompleted = order(ORDER_ID, 4);
        paidCompleted.setPayStatus(1);
        when(orderMapper.selectByIdForUpdate(ORDER_ID)).thenReturn(
                order(ORDER_ID, 0), paidConfirmed, order(ORDER_ID, 2),
                paidWaiting, paidShipped, paidCompleted);

        expectBusinessError(HttpStatus.CONFLICT, "ORDER_STATUS_CONFLICT",
                () -> service.payOrder(BUYER_ID, ORDER_ID));
        expectBusinessError(HttpStatus.CONFLICT, "ORDER_ALREADY_PAID",
                () -> service.payOrder(BUYER_ID, ORDER_ID));
        expectBusinessError(HttpStatus.CONFLICT, "ORDER_STATUS_CONFLICT",
                () -> service.payOrder(BUYER_ID, ORDER_ID));
        expectBusinessError(HttpStatus.CONFLICT, "ORDER_ALREADY_PAID",
                () -> service.payOrder(BUYER_ID, ORDER_ID));
        expectBusinessError(HttpStatus.CONFLICT, "ORDER_ALREADY_PAID",
                () -> service.payOrder(BUYER_ID, ORDER_ID));
        expectBusinessError(HttpStatus.CONFLICT, "ORDER_ALREADY_PAID",
                () -> service.payOrder(BUYER_ID, ORDER_ID));

        verify(orderMapper, never()).payConfirmedOrder(any(), any(), any());
    }

    @Test
    void payConditionalUpdateLosingRaceToPaidRequestIsClassifiedAsAlreadyPaid() {
        when(orderMapper.selectByIdForUpdate(ORDER_ID)).thenReturn(order(ORDER_ID, 1));
        when(orderMapper.payConfirmedOrder(eq(ORDER_ID), eq(BUYER_ID), any(LocalDateTime.class)))
                .thenReturn(0);
        VirtualOrder paid = order(ORDER_ID, 2);
        paid.setPayStatus(1);
        when(orderMapper.selectById(ORDER_ID)).thenReturn(paid);

        expectBusinessError(HttpStatus.CONFLICT, "ORDER_ALREADY_PAID",
                () -> service.payOrder(BUYER_ID, ORDER_ID));

        verify(transactionManager).rollback(any(TransactionStatus.class));
        verify(transactionManager, never()).commit(any(TransactionStatus.class));
    }

    @Test
    void payUnexpectedUpdateFailureRollsBackAndDoesNotReturnSuccess() {
        when(orderMapper.selectByIdForUpdate(ORDER_ID)).thenReturn(order(ORDER_ID, 1));
        when(orderMapper.payConfirmedOrder(eq(ORDER_ID), eq(BUYER_ID), any(LocalDateTime.class)))
                .thenThrow(new IllegalStateException("simulated payment update failure"));

        assertThrows(IllegalStateException.class, () -> service.payOrder(BUYER_ID, ORDER_ID));

        verify(transactionManager).rollback(any(TransactionStatus.class));
        verify(transactionManager, never()).commit(any(TransactionStatus.class));
    }

    @Test
    void paySuccessfulUpdateWithoutReadbackFailsInsteadOfReturningFalseSuccess() {
        when(orderMapper.selectByIdForUpdate(ORDER_ID)).thenReturn(order(ORDER_ID, 1));
        when(orderMapper.payConfirmedOrder(eq(ORDER_ID), eq(BUYER_ID), any(LocalDateTime.class)))
                .thenReturn(1);
        when(orderMapper.selectById(ORDER_ID)).thenReturn(null);

        IllegalStateException ex = assertThrows(IllegalStateException.class,
                () -> service.payOrder(BUYER_ID, ORDER_ID));

        assertThat(ex.getMessage()).contains("支付后回读失败");
        verify(transactionManager).rollback(any(TransactionStatus.class));
        verify(transactionManager, never()).commit(any(TransactionStatus.class));
    }

    @Test
    void invalidPayTargetsAndUnauthenticatedBuyerFailBeforeTransaction() {
        expectBusinessError(HttpStatus.BAD_REQUEST, "INVALID_REQUEST",
                () -> service.payOrder(BUYER_ID, 0L));
        expectBusinessError(HttpStatus.BAD_REQUEST, "INVALID_REQUEST",
                () -> service.payOrder(BUYER_ID, null));
        expectBusinessError(HttpStatus.UNAUTHORIZED, "UNAUTHENTICATED",
                () -> service.payOrder(404L, ORDER_ID));

        verify(orderMapper, never()).selectByIdForUpdate(any());
        verify(orderMapper, never()).payConfirmedOrder(any(), any(), any());
    }

    @Test
    void shipConditionalUpdateLosingRaceIsReportedAsAlreadyShipped() {
        VirtualOrder pending = order(ORDER_ID, 2);
        pending.setPayStatus(1);
        when(orderMapper.selectByIdForUpdate(ORDER_ID)).thenReturn(pending);
        when(orderMapper.countFarmerOwnedOrder(ORDER_ID, FARMER_ID)).thenReturn(1);
        when(orderMapper.shipPaidOrder(eq(ORDER_ID), eq(FARMER_ID), any(LocalDateTime.class)))
                .thenReturn(0);
        when(orderMapper.selectById(ORDER_ID)).thenReturn(order(ORDER_ID, 3));

        expectBusinessError(HttpStatus.CONFLICT, "ORDER_ALREADY_SHIPPED",
                () -> service.shipOrder(FARMER_ID, ORDER_ID));
        verify(transactionManager).rollback(any(TransactionStatus.class));
    }

    @Test
    void buyerReceivesShippedOwnOrderAndSetsReceiveTime() {
        when(orderMapper.selectByIdForUpdate(ORDER_ID)).thenReturn(order(ORDER_ID, 3));
        when(orderMapper.receiveShippedOrder(eq(ORDER_ID), eq(BUYER_ID), any(LocalDateTime.class)))
                .thenReturn(1);
        VirtualOrder received = order(ORDER_ID, 4);
        received.setReceiveTime(NOW);
        when(orderMapper.selectById(ORDER_ID)).thenReturn(received);
        when(itemMapper.selectByOrderId(ORDER_ID)).thenReturn(item(ORDER_ID));

        LocalDateTime before = LocalDateTime.now();
        OrderDetailResponse result = service.receiveOrder(BUYER_ID, ORDER_ID);
        LocalDateTime after = LocalDateTime.now();

        assertThat(result.getOrderStatus()).isEqualTo(4);
        assertThat(result.getPayStatus()).isZero();
        assertThat(result.getPayTime()).isNull();
        ArgumentCaptor<LocalDateTime> captor = ArgumentCaptor.forClass(LocalDateTime.class);
        verify(orderMapper).receiveShippedOrder(eq(ORDER_ID), eq(BUYER_ID), captor.capture());
        assertThat(captor.getValue()).isAfterOrEqualTo(before).isBeforeOrEqualTo(after);
        verify(transactionManager).commit(any(TransactionStatus.class));
    }

    @Test
    void receiveRejectsWrongRoleOtherBuyerAndMissingOrder() {
        expectBusinessError(HttpStatus.FORBIDDEN, "FORBIDDEN_ROLE",
                () -> service.receiveOrder(FARMER_ID, ORDER_ID));
        expectBusinessError(HttpStatus.FORBIDDEN, "FORBIDDEN_ROLE",
                () -> service.receiveOrder(ADMIN_ID, ORDER_ID));
        when(userMapper.selectCurrentUserById(5L)).thenReturn(user(5L, 2, 1));
        when(orderMapper.selectByIdForUpdate(ORDER_ID)).thenReturn(order(ORDER_ID, 3));
        expectBusinessError(HttpStatus.FORBIDDEN, "ORDER_ACCESS_DENIED",
                () -> service.receiveOrder(5L, ORDER_ID));

        when(orderMapper.selectByIdForUpdate(999L)).thenReturn(null);
        expectBusinessError(HttpStatus.NOT_FOUND, "ORDER_NOT_FOUND",
                () -> service.receiveOrder(BUYER_ID, 999L));
        verify(orderMapper, never()).receiveShippedOrder(any(), any(), any());
    }

    @Test
    void receiveRejectsNotShippedStatesAndClassifiesRepeatedReceipt() {
        when(orderMapper.selectByIdForUpdate(ORDER_ID))
                .thenReturn(order(ORDER_ID, 0), order(ORDER_ID, 1),
                        order(ORDER_ID, 2), order(ORDER_ID, 4));
        expectBusinessError(HttpStatus.CONFLICT, "ORDER_STATUS_CONFLICT",
                () -> service.receiveOrder(BUYER_ID, ORDER_ID));
        expectBusinessError(HttpStatus.CONFLICT, "ORDER_STATUS_CONFLICT",
                () -> service.receiveOrder(BUYER_ID, ORDER_ID));
        expectBusinessError(HttpStatus.CONFLICT, "ORDER_STATUS_CONFLICT",
                () -> service.receiveOrder(BUYER_ID, ORDER_ID));
        expectBusinessError(HttpStatus.CONFLICT, "ORDER_ALREADY_RECEIVED",
                () -> service.receiveOrder(BUYER_ID, ORDER_ID));
        verify(orderMapper, never()).receiveShippedOrder(any(), any(), any());
    }

    @Test
    void receiveConditionalUpdateLosingRaceIsReportedAsAlreadyReceived() {
        when(orderMapper.selectByIdForUpdate(ORDER_ID)).thenReturn(order(ORDER_ID, 3));
        when(orderMapper.receiveShippedOrder(eq(ORDER_ID), eq(BUYER_ID), any(LocalDateTime.class)))
                .thenReturn(0);
        when(orderMapper.selectById(ORDER_ID)).thenReturn(order(ORDER_ID, 4));

        expectBusinessError(HttpStatus.CONFLICT, "ORDER_ALREADY_RECEIVED",
                () -> service.receiveOrder(BUYER_ID, ORDER_ID));
        verify(transactionManager).rollback(any(TransactionStatus.class));
    }

    @Test
    void invalidShipReceiveTargetsAreRejectedBeforeTransactions() {
        expectBusinessError(HttpStatus.BAD_REQUEST, "INVALID_REQUEST",
                () -> service.shipOrder(FARMER_ID, 0L));
        expectBusinessError(HttpStatus.BAD_REQUEST, "INVALID_REQUEST",
                () -> service.shipOrder(FARMER_ID, null));
        expectBusinessError(HttpStatus.BAD_REQUEST, "INVALID_REQUEST",
                () -> service.receiveOrder(BUYER_ID, -1L));
        expectBusinessError(HttpStatus.UNAUTHORIZED, "UNAUTHENTICATED",
                () -> service.receiveOrder(404L, ORDER_ID));
        verify(orderMapper, never()).selectByIdForUpdate(any());
    }

    @Test
    void unexpectedUpdateExceptionRollsBackTransaction() {
        VirtualOrder pending = order(ORDER_ID, 2);
        pending.setPayStatus(1);
        when(orderMapper.selectByIdForUpdate(ORDER_ID)).thenReturn(pending);
        when(orderMapper.countFarmerOwnedOrder(ORDER_ID, FARMER_ID)).thenReturn(1);
        when(orderMapper.shipPaidOrder(eq(ORDER_ID), eq(FARMER_ID), any(LocalDateTime.class)))
                .thenThrow(new IllegalStateException("simulated database failure"));

        assertThrows(IllegalStateException.class, () -> service.shipOrder(FARMER_ID, ORDER_ID));

        verify(transactionManager).rollback(any(TransactionStatus.class));
        verify(transactionManager, never()).commit(any(TransactionStatus.class));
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
