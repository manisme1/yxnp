package com.yxnp.service.impl;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.yxnp.dto.OrderCreateRequest;
import com.yxnp.dto.OrderCreateResult;
import com.yxnp.dto.OrderDetailResponse;
import com.yxnp.dto.OrderSupplySnapshot;
import com.yxnp.entity.SysUser;
import com.yxnp.entity.VirtualOrder;
import com.yxnp.entity.VirtualOrderItem;
import com.yxnp.exception.OrderBusinessException;
import com.yxnp.mapper.SysUserMapper;
import com.yxnp.mapper.VirtualOrderItemMapper;
import com.yxnp.mapper.VirtualOrderMapper;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.function.Executable;
import org.mockito.InOrder;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpStatus;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.TransactionStatus;
import org.springframework.transaction.support.SimpleTransactionStatus;

class VirtualOrderServiceImplTest {

    private static final Long BUYER_ID = 4L;

    private static final Long FARMER_ID = 2L;

    private static final Long SUPPLY_ID = 1L;

    private static final String KEY = "a1b2c3d4-e5f6-4a7b-8c9d-0e1f2a3b4c5d";

    private static final String EXPECTED_ORDER_NO = "YXNPFF072D2A9CE5130BCC9741B1C129";

    private static final LocalDateTime CREATED = LocalDateTime.of(2026, 12, 22, 14, 0, 0);

    private VirtualOrderMapper orderMapper;

    private VirtualOrderItemMapper itemMapper;

    private SysUserMapper userMapper;

    private PlatformTransactionManager transactionManager;

    private VirtualOrderServiceImpl service;

    private SysUser buyer;

    private OrderSupplySnapshot supply;

    private AtomicReference<VirtualOrder> capturedOrder;

    private AtomicReference<VirtualOrderItem> capturedItem;

    @BeforeEach
    void setUp() {
        orderMapper = mock(VirtualOrderMapper.class);
        itemMapper = mock(VirtualOrderItemMapper.class);
        userMapper = mock(SysUserMapper.class);
        transactionManager = mock(PlatformTransactionManager.class);
        when(transactionManager.getTransaction(any(TransactionDefinition.class)))
                .thenAnswer(invocation -> new SimpleTransactionStatus());

        buyer = user(BUYER_ID, 2, 1);
        supply = supply(1, 1, 1, 1, new BigDecimal("3.80"));
        capturedOrder = new AtomicReference<VirtualOrder>();
        capturedItem = new AtomicReference<VirtualOrderItem>();

        when(userMapper.selectCurrentUserById(BUYER_ID)).thenReturn(buyer);
        when(orderMapper.selectByOrderNo(anyString())).thenReturn(null);
        when(orderMapper.selectSupplyForOrder(SUPPLY_ID)).thenReturn(supply);
        when(orderMapper.deductStock(anyLong(), any(BigDecimal.class))).thenReturn(1);
        doAnswer(invocation -> {
            VirtualOrder order = invocation.getArgument(0);
            order.setId(88L);
            order.setCreateTime(CREATED);
            order.setUpdateTime(CREATED);
            capturedOrder.set(order);
            return 1;
        }).when(orderMapper).insert(any(VirtualOrder.class));
        doAnswer(invocation -> {
            VirtualOrderItem item = invocation.getArgument(0);
            item.setId(99L);
            item.setCreateTime(CREATED);
            capturedItem.set(item);
            return 1;
        }).when(itemMapper).insert(any(VirtualOrderItem.class));
        when(orderMapper.selectById(88L)).thenAnswer(invocation -> capturedOrder.get());
        when(itemMapper.selectByOrderId(88L)).thenAnswer(invocation -> capturedItem.get());

        service = new VirtualOrderServiceImpl(orderMapper, itemMapper, userMapper, transactionManager);
    }

    @Test
    void createsOrderWithServerSidePriceAndSnapshots() {
        OrderCreateResult result = service.createOrder(BUYER_ID, KEY, request("20.00"));

        assertThat(result.isReplayed()).isFalse();
        OrderDetailResponse response = result.getOrder();
        assertThat(response.getOrderId()).isEqualTo(88L);
        assertThat(response.getOrderNo()).isEqualTo(EXPECTED_ORDER_NO).hasSize(32);
        assertThat(response.getBuyerId()).isEqualTo(BUYER_ID);
        assertThat(response.getFarmerId()).isEqualTo(FARMER_ID);
        assertThat(response.getSupplyInfoId()).isEqualTo(SUPPLY_ID);
        assertThat(response.getOrderAmount()).isEqualByComparingTo("76.00");
        assertThat(response.getOrderStatus()).isZero();
        assertThat(response.getPayStatus()).isZero();
        assertThat(response.getPayMethod()).isEqualTo("SIMULATED");
        assertThat(response.getPayTime()).isNull();
        assertThat(response.getCreateTime()).isEqualTo(CREATED);
        assertThat(response.getItem().getOrderId()).isEqualTo(88L);
        assertThat(response.getItem().getProductName()).isEqualTo("徐闻菠萝");
        assertThat(response.getItem().getProductPrice()).isEqualByComparingTo("3.80");
        assertThat(response.getItem().getQuantity()).isEqualByComparingTo("20.00");
        assertThat(response.getItem().getUnit()).isEqualTo("斤");
        assertThat(response.getItem().getSubtotal()).isEqualByComparingTo("76.00");

        VirtualOrder savedOrder = capturedOrder.get();
        VirtualOrderItem savedItem = capturedItem.get();
        assertThat(savedOrder.getBuyerId()).isEqualTo(BUYER_ID);
        assertThat(savedOrder.getFarmerId()).isEqualTo(FARMER_ID);
        assertThat(savedOrder.getOrderAmount()).isEqualByComparingTo("76.00");
        assertThat(savedOrder.getPayTime()).isNull();
        assertThat(savedOrder.getShipTime()).isNull();
        assertThat(savedOrder.getReceiveTime()).isNull();
        assertThat(savedItem.getSubtotal()).isEqualByComparingTo(savedOrder.getOrderAmount());

        verify(orderMapper, times(1)).insert(any(VirtualOrder.class));
        verify(itemMapper, times(1)).insert(any(VirtualOrderItem.class));
        verify(orderMapper).deductStock(SUPPLY_ID, new BigDecimal("20.00"));
        InOrder inOrder = inOrder(orderMapper, itemMapper);
        inOrder.verify(orderMapper).selectSupplyForOrder(SUPPLY_ID);
        inOrder.verify(orderMapper).deductStock(SUPPLY_ID, new BigDecimal("20.00"));
        inOrder.verify(orderMapper).insert(any(VirtualOrder.class));
        inOrder.verify(itemMapper).insert(any(VirtualOrderItem.class));
        verify(transactionManager).commit(any(TransactionStatus.class));
        verify(transactionManager, never()).rollback(any(TransactionStatus.class));
    }

    @Test
    void replaysExistingOrderForSameIdempotencyKey() {
        VirtualOrder existing = existingOrder();
        VirtualOrderItem existingItem = existingItem();
        when(orderMapper.selectByOrderNo(EXPECTED_ORDER_NO)).thenReturn(existing);
        when(itemMapper.selectByOrderId(50L)).thenReturn(existingItem);

        OrderCreateResult result = service.createOrder(BUYER_ID, KEY, request("20.00"));

        assertThat(result.isReplayed()).isTrue();
        assertThat(result.getOrder().getOrderId()).isEqualTo(50L);
        assertThat(result.getOrder().getOrderNo()).isEqualTo(EXPECTED_ORDER_NO);
        verify(orderMapper, never()).insert(any(VirtualOrder.class));
        verify(itemMapper, never()).insert(any(VirtualOrderItem.class));
        verify(orderMapper, never()).deductStock(anyLong(), any(BigDecimal.class));
        verify(transactionManager, never()).getTransaction(any(TransactionDefinition.class));
    }

    @Test
    void concurrentRetryReplaysWinnerWhenPreviousRequestConsumedLastStock() {
        VirtualOrder winner = existingOrder();
        VirtualOrderItem winnerItem = existingItem();
        when(orderMapper.selectByOrderNo(anyString())).thenReturn(null, winner);
        when(itemMapper.selectByOrderId(50L)).thenReturn(winnerItem);
        supply.setStock(new BigDecimal("20.00"));
        when(orderMapper.deductStock(SUPPLY_ID, new BigDecimal("20.00"))).thenReturn(0);

        OrderCreateResult result = service.createOrder(BUYER_ID, KEY, request("20.00"));

        assertThat(result.isReplayed()).isTrue();
        assertThat(result.getOrder().getOrderId()).isEqualTo(50L);
        verify(orderMapper, times(1)).deductStock(SUPPLY_ID, new BigDecimal("20.00"));
        verify(orderMapper, never()).insert(any(VirtualOrder.class));
        verify(transactionManager).rollback(any(TransactionStatus.class));
        verify(transactionManager, never()).commit(any(TransactionStatus.class));
    }

    @Test
    void rejectsIdempotencyKeyReuseWithDifferentRequest() {
        VirtualOrder existing = existingOrder();
        when(orderMapper.selectByOrderNo(EXPECTED_ORDER_NO)).thenReturn(existing);
        when(itemMapper.selectByOrderId(50L)).thenReturn(existingItem());

        expectBusinessError(HttpStatus.CONFLICT, OrderBusinessException.CODE_IDEMPOTENCY_CONFLICT,
                () -> service.createOrder(BUYER_ID, KEY, request("21.00")));

        verify(orderMapper, never()).insert(any(VirtualOrder.class));
    }

    @Test
    void rejectsMissingOrMalformedIdempotencyKey() {
        expectBusinessError(HttpStatus.BAD_REQUEST,
                OrderBusinessException.CODE_IDEMPOTENCY_KEY_REQUIRED,
                () -> service.createOrder(BUYER_ID, null, request("20.00")));
        expectBusinessError(HttpStatus.BAD_REQUEST,
                OrderBusinessException.CODE_IDEMPOTENCY_KEY_REQUIRED,
                () -> service.createOrder(BUYER_ID, "not-a-uuid", request("20.00")));

        verify(orderMapper, never()).selectByOrderNo(anyString());
    }

    @Test
    void rejectsUnauthenticatedUser() {
        when(userMapper.selectCurrentUserById(404L)).thenReturn(null);

        expectBusinessError(HttpStatus.UNAUTHORIZED, OrderBusinessException.CODE_UNAUTHENTICATED,
                () -> service.createOrder(404L, KEY, request("20.00")));

        verify(orderMapper, never()).insert(any(VirtualOrder.class));
    }

    @Test
    void rejectsDisabledBuyer() {
        buyer.setStatus(0);

        expectBusinessError(HttpStatus.FORBIDDEN, OrderBusinessException.CODE_ACCOUNT_DISABLED,
                () -> service.createOrder(BUYER_ID, KEY, request("20.00")));

        verify(orderMapper, never()).insert(any(VirtualOrder.class));
    }

    @Test
    void rejectsNonBuyerRole() {
        buyer.setRole(1);

        expectBusinessError(HttpStatus.FORBIDDEN, OrderBusinessException.CODE_FORBIDDEN_ROLE,
                () -> service.createOrder(BUYER_ID, KEY, request("20.00")));

        verify(orderMapper, never()).insert(any(VirtualOrder.class));
    }

    @Test
    void rejectsInvalidBasicRequestFields() {
        expectBusinessError(HttpStatus.BAD_REQUEST, OrderBusinessException.CODE_INVALID_REQUEST,
                () -> service.createOrder(BUYER_ID, KEY, null));
        OrderCreateRequest noSupply = request("20.00");
        noSupply.setSupplyInfoId(null);
        expectBusinessError(HttpStatus.BAD_REQUEST, OrderBusinessException.CODE_INVALID_REQUEST,
                () -> service.createOrder(BUYER_ID, KEY, noSupply));

        OrderCreateRequest blankName = request("20.00");
        blankName.setContactName("   ");
        expectBusinessError(HttpStatus.BAD_REQUEST, OrderBusinessException.CODE_INVALID_REQUEST,
                () -> service.createOrder(BUYER_ID, KEY, blankName));

        OrderCreateRequest longPhone = request("20.00");
        longPhone.setContactPhone("123456789012345678901");
        expectBusinessError(HttpStatus.BAD_REQUEST, OrderBusinessException.CODE_INVALID_REQUEST,
                () -> service.createOrder(BUYER_ID, KEY, longPhone));

        verify(orderMapper, never()).insert(any(VirtualOrder.class));
    }

    @Test
    void rejectsNonPositiveQuantity() {
        for (String value : new String[]{null, "0", "0.00", "-1.00"}) {
            OrderCreateRequest request = request("20.00");
            request.setQuantity(value == null ? null : new BigDecimal(value));
            expectBusinessError(HttpStatus.BAD_REQUEST, OrderBusinessException.CODE_INVALID_REQUEST,
                    () -> service.createOrder(BUYER_ID, KEY, request));
        }
        verify(orderMapper, never()).insert(any(VirtualOrder.class));
    }

    @Test
    void rejectsQuantityWithMoreThanTwoDecimals() {
        expectBusinessError(HttpStatus.BAD_REQUEST, OrderBusinessException.CODE_INVALID_REQUEST,
                () -> service.createOrder(BUYER_ID, KEY, request("0.001")));
        verify(orderMapper, never()).insert(any(VirtualOrder.class));
    }

    @Test
    void rejectsQuantityAboveDecimalRange() {
        expectBusinessError(HttpStatus.BAD_REQUEST, OrderBusinessException.CODE_INVALID_REQUEST,
                () -> service.createOrder(BUYER_ID, KEY, request("100000000.00")));
        verify(orderMapper, never()).insert(any(VirtualOrder.class));
    }

    @Test
    void acceptsQuantityWithTrailingZerosAndNormalizesToTwoDecimals() {
        OrderCreateResult result = service.createOrder(BUYER_ID, KEY, request("20.000"));

        assertThat(result.getOrder().getItem().getQuantity()).isEqualByComparingTo("20.00");
        assertThat(capturedItem.get().getQuantity().scale()).isEqualTo(2);
    }

    @Test
    void rejectsMissingSupply() {
        when(orderMapper.selectSupplyForOrder(SUPPLY_ID)).thenReturn(null);

        expectBusinessError(HttpStatus.NOT_FOUND, OrderBusinessException.CODE_SUPPLY_NOT_FOUND,
                () -> service.createOrder(BUYER_ID, KEY, request("20.00")));

        verify(itemMapper, never()).insert(any(VirtualOrderItem.class));
        verify(transactionManager).rollback(any(TransactionStatus.class));
    }

    @Test
    void rejectsSupplyWhoseCategoryIsDisabled() {
        // selectSupplyForOrder 连接分类并在 SQL 层限制 c.status = 1，分类禁用时返回 null。
        when(orderMapper.selectSupplyForOrder(SUPPLY_ID)).thenReturn(null);

        expectBusinessError(HttpStatus.NOT_FOUND, OrderBusinessException.CODE_SUPPLY_NOT_FOUND,
                () -> service.createOrder(BUYER_ID, KEY, request("20.00")));

        verify(orderMapper, never()).insert(any(VirtualOrder.class));
        verify(itemMapper, never()).insert(any(VirtualOrderItem.class));
        verify(transactionManager).rollback(any(TransactionStatus.class));
        verify(transactionManager, never()).commit(any(TransactionStatus.class));
    }

    @Test
    void rejectsUnapprovedSupply() {
        supply.setAuditStatus(0);
        expectSupplyUnavailable();
    }

    @Test
    void rejectsOffShelfSupply() {
        supply.setShelfStatus(0);
        expectSupplyUnavailable();
    }

    @Test
    void rejectsInactiveFarmerSupply() {
        supply.setFarmerStatus(0);
        expectSupplyUnavailable();
    }

    @Test
    void rejectsNonFarmerOwnerSupply() {
        supply.setFarmerRole(3);
        expectSupplyUnavailable();
    }

    @Test
    void rejectsZeroNegativeOrNullSupplyPrice() {
        supply.setPrice(BigDecimal.ZERO);
        expectSupplyUnavailable();

        when(orderMapper.selectByOrderNo(anyString())).thenReturn(null);
        supply.setPrice(new BigDecimal("-0.01"));
        expectSupplyUnavailable();

        when(orderMapper.selectByOrderNo(anyString())).thenReturn(null);
        supply.setPrice(null);
        expectSupplyUnavailable();
    }

    @Test
    void rejectsInsufficientStockWithoutCreatingOrderOrDeducting() {
        supply.setStock(new BigDecimal("19.99"));

        expectBusinessError(HttpStatus.CONFLICT,
                OrderBusinessException.CODE_SUPPLY_STOCK_INSUFFICIENT,
                () -> service.createOrder(BUYER_ID, KEY, request("20.00")));

        verify(orderMapper, never()).deductStock(anyLong(), any(BigDecimal.class));
        verify(orderMapper, never()).insert(any(VirtualOrder.class));
        verify(itemMapper, never()).insert(any(VirtualOrderItem.class));
        verify(transactionManager).rollback(any(TransactionStatus.class));
        verify(transactionManager, never()).commit(any(TransactionStatus.class));
    }

    @Test
    void rejectsNullStockAndFailedConditionalDeduction() {
        supply.setStock(null);
        expectBusinessError(HttpStatus.CONFLICT,
                OrderBusinessException.CODE_SUPPLY_STOCK_INSUFFICIENT,
                () -> service.createOrder(BUYER_ID, KEY, request("20.00")));
        verify(orderMapper, never()).deductStock(anyLong(), any(BigDecimal.class));

        when(orderMapper.selectByOrderNo(anyString())).thenReturn(null);
        supply.setStock(new BigDecimal("100.00"));
        when(orderMapper.deductStock(SUPPLY_ID, new BigDecimal("20.00"))).thenReturn(0);
        expectBusinessError(HttpStatus.CONFLICT,
                OrderBusinessException.CODE_SUPPLY_STOCK_INSUFFICIENT,
                () -> service.createOrder(BUYER_ID, KEY, request("20.00")));
        verify(orderMapper, times(1)).deductStock(SUPPLY_ID, new BigDecimal("20.00"));
        verify(orderMapper, never()).insert(any(VirtualOrder.class));
        verify(transactionManager, atLeastOnce()).rollback(any(TransactionStatus.class));
    }

    @Test
    void allowsPurchaseWhenQuantityEqualsCurrentStock() {
        supply.setStock(new BigDecimal("20.00"));

        OrderCreateResult result = service.createOrder(BUYER_ID, KEY, request("20.00"));

        assertThat(result.isReplayed()).isFalse();
        verify(orderMapper, times(1)).deductStock(SUPPLY_ID, new BigDecimal("20.00"));
        verify(transactionManager).commit(any(TransactionStatus.class));
        verify(transactionManager, never()).rollback(any(TransactionStatus.class));
    }

    @Test
    void rejectsSelfPurchase() {
        supply.setFarmerId(BUYER_ID);

        expectBusinessError(HttpStatus.CONFLICT,
                OrderBusinessException.CODE_SELF_PURCHASE_NOT_ALLOWED,
                () -> service.createOrder(BUYER_ID, KEY, request("20.00")));

        verify(orderMapper, never()).deductStock(anyLong(), any(BigDecimal.class));
        verify(orderMapper, never()).insert(any(VirtualOrder.class));
    }

    @Test
    void rejectsAmountOverflow() {
        supply.setPrice(new BigDecimal("99999999.99"));

        expectBusinessError(HttpStatus.BAD_REQUEST, OrderBusinessException.CODE_AMOUNT_OUT_OF_RANGE,
                () -> service.createOrder(BUYER_ID, KEY, request("99999999.99")));

        verify(orderMapper, never()).deductStock(anyLong(), any(BigDecimal.class));
        verify(orderMapper, never()).insert(any(VirtualOrder.class));
        verify(transactionManager).rollback(any(TransactionStatus.class));
    }

    @Test
    void roundsSubtotalHalfUpAndKeepsOrderAmountConsistent() {
        supply.setPrice(new BigDecimal("2.22"));

        OrderCreateResult result = service.createOrder(BUYER_ID, KEY, request("1.11"));

        assertThat(result.getOrder().getOrderAmount()).isEqualByComparingTo("2.46");
        assertThat(result.getOrder().getItem().getSubtotal()).isEqualByComparingTo("2.46");
        assertThat(result.getOrder().getItem().getProductPrice()).isEqualByComparingTo("2.22");
    }

    @Test
    void trimsContactFieldsBeforePersisting() {
        OrderCreateRequest request = request("20.00");
        request.setContactName("  林海  ");
        request.setContactPhone(" 13800000004 ");
        request.setShippingAddress("  广东省湛江市赤坎区海田路 88 号  ");

        OrderCreateResult result = service.createOrder(BUYER_ID, KEY, request);

        assertThat(result.getOrder().getContactName()).isEqualTo("林海");
        assertThat(result.getOrder().getContactPhone()).isEqualTo("13800000004");
        assertThat(result.getOrder().getShippingAddress()).isEqualTo("广东省湛江市赤坎区海田路 88 号");
    }

    @Test
    void rollsBackWhenOrderInsertAffectsNoRow() {
        when(orderMapper.insert(any(VirtualOrder.class))).thenReturn(0);

        assertThatThrownBy(() -> service.createOrder(BUYER_ID, KEY, request("20.00")))
                .isInstanceOf(IllegalStateException.class);

        verify(itemMapper, never()).insert(any(VirtualOrderItem.class));
        verify(transactionManager).rollback(any(TransactionStatus.class));
        verify(transactionManager, never()).commit(any(TransactionStatus.class));
    }

    @Test
    void rollsBackWhenOrderInsertThrows() {
        when(orderMapper.insert(any(VirtualOrder.class)))
                .thenThrow(new DataAccessResourceFailureException("模拟订单主表插入失败"));

        assertThatThrownBy(() -> service.createOrder(BUYER_ID, KEY, request("20.00")))
                .isInstanceOf(DataAccessResourceFailureException.class);

        verify(itemMapper, never()).insert(any(VirtualOrderItem.class));
        verify(transactionManager).rollback(any(TransactionStatus.class));
        verify(transactionManager, never()).commit(any(TransactionStatus.class));
    }

    @Test
    void rollsBackWhenItemInsertThrows() {
        when(itemMapper.insert(any(VirtualOrderItem.class)))
                .thenThrow(new DataAccessResourceFailureException("模拟订单明细插入失败"));

        assertThatThrownBy(() -> service.createOrder(BUYER_ID, KEY, request("20.00")))
                .isInstanceOf(DataAccessResourceFailureException.class);

        verify(orderMapper, times(1)).insert(any(VirtualOrder.class));
        verify(orderMapper).deductStock(SUPPLY_ID, new BigDecimal("20.00"));
        verify(transactionManager).rollback(any(TransactionStatus.class));
        verify(transactionManager, never()).commit(any(TransactionStatus.class));
    }

    @Test
    void rollsBackWhenItemInsertAffectsNoRow() {
        when(itemMapper.insert(any(VirtualOrderItem.class))).thenReturn(0);

        assertThatThrownBy(() -> service.createOrder(BUYER_ID, KEY, request("20.00")))
                .isInstanceOf(IllegalStateException.class);

        verify(orderMapper, times(1)).insert(any(VirtualOrder.class));
        verify(transactionManager).rollback(any(TransactionStatus.class));
        verify(transactionManager, never()).commit(any(TransactionStatus.class));
    }

    @Test
    void replaysWinnerAfterDuplicateOrderNumberRace() {
        VirtualOrder winner = existingOrder();
        VirtualOrderItem winnerItem = existingItem();
        when(orderMapper.selectByOrderNo(anyString())).thenReturn(null, winner);
        when(orderMapper.insert(any(VirtualOrder.class)))
                .thenThrow(new DuplicateKeyException("模拟订单编号唯一键冲突"));
        when(itemMapper.selectByOrderId(50L)).thenReturn(winnerItem);

        OrderCreateResult result = service.createOrder(BUYER_ID, KEY, request("20.00"));

        assertThat(result.isReplayed()).isTrue();
        assertThat(result.getOrder().getOrderId()).isEqualTo(50L);
        verify(orderMapper, times(1)).insert(any(VirtualOrder.class));
        verify(transactionManager).rollback(any(TransactionStatus.class));
        verify(transactionManager, never()).commit(any(TransactionStatus.class));
    }

    @Test
    void reportsOrderNumberConflictWhenDuplicateWinnerCannotBeLoaded() {
        when(orderMapper.insert(any(VirtualOrder.class)))
                .thenThrow(new DuplicateKeyException("模拟订单编号唯一键冲突"));

        expectBusinessError(HttpStatus.CONFLICT,
                OrderBusinessException.CODE_ORDER_NUMBER_CONFLICT,
                () -> service.createOrder(BUYER_ID, KEY, request("20.00")));

        verify(transactionManager).rollback(any(TransactionStatus.class));
    }

    private void expectSupplyUnavailable() {
        expectBusinessError(HttpStatus.CONFLICT, OrderBusinessException.CODE_SUPPLY_NOT_AVAILABLE,
                () -> service.createOrder(BUYER_ID, KEY, request("20.00")));
        verify(orderMapper, never()).deductStock(anyLong(), any(BigDecimal.class));
        verify(orderMapper, never()).insert(any(VirtualOrder.class));
        verify(transactionManager, atLeastOnce()).rollback(any(TransactionStatus.class));
        verify(transactionManager, never()).commit(any(TransactionStatus.class));
    }

    private OrderBusinessException expectBusinessError(HttpStatus status, String code,
                                                       Executable executable) {
        try {
            executable.execute();
        } catch (OrderBusinessException ex) {
            assertThat(ex.getStatus()).isEqualTo(status);
            assertThat(ex.getCode()).isEqualTo(code);
            assertThat(ex.getMessage()).doesNotContain("password", "jdbc:", "SQL");
            return ex;
        } catch (Throwable other) {
            throw new AssertionError("期望 OrderBusinessException，但实际是 " + other, other);
        }
        throw new AssertionError("期望抛出 OrderBusinessException(" + code + ")");
    }

    private OrderCreateRequest request(String quantity) {
        return new OrderCreateRequest(SUPPLY_ID, new BigDecimal(quantity), "林海",
                "13800000004", "广东省湛江市赤坎区海田路 88 号");
    }

    private SysUser user(Long id, int role, int status) {
        SysUser user = new SysUser();
        user.setId(id);
        user.setUsername("buyer01");
        user.setRealName("林海");
        user.setRole(role);
        user.setStatus(status);
        return user;
    }

    private OrderSupplySnapshot supply(int audit, int shelf, int farmerRole, int farmerStatus,
                                       BigDecimal price) {
        OrderSupplySnapshot snapshot = new OrderSupplySnapshot();
        snapshot.setId(SUPPLY_ID);
        snapshot.setFarmerId(FARMER_ID);
        snapshot.setProductName("徐闻菠萝");
        snapshot.setPrice(price);
        snapshot.setStock(new BigDecimal("100000.00"));
        snapshot.setUnit("斤");
        snapshot.setAuditStatus(audit);
        snapshot.setShelfStatus(shelf);
        snapshot.setFarmerRole(farmerRole);
        snapshot.setFarmerStatus(farmerStatus);
        return snapshot;
    }

    private VirtualOrder existingOrder() {
        VirtualOrder order = new VirtualOrder();
        order.setId(50L);
        order.setOrderNo(EXPECTED_ORDER_NO);
        order.setSupplyInfoId(SUPPLY_ID);
        order.setBuyerId(BUYER_ID);
        order.setFarmerId(FARMER_ID);
        order.setOrderAmount(new BigDecimal("76.00"));
        order.setOrderStatus(0);
        order.setPayStatus(0);
        order.setPayMethod("SIMULATED");
        order.setContactName("林海");
        order.setContactPhone("13800000004");
        order.setShippingAddress("广东省湛江市赤坎区海田路 88 号");
        order.setCreateTime(CREATED);
        order.setUpdateTime(CREATED);
        return order;
    }

    private VirtualOrderItem existingItem() {
        VirtualOrderItem item = new VirtualOrderItem();
        item.setId(60L);
        item.setOrderId(50L);
        item.setSupplyInfoId(SUPPLY_ID);
        item.setProductName("徐闻菠萝");
        item.setProductPrice(new BigDecimal("3.80"));
        item.setQuantity(new BigDecimal("20.00"));
        item.setUnit("斤");
        item.setSubtotal(new BigDecimal("76.00"));
        item.setCreateTime(CREATED);
        return item;
    }

    @Test
    void orderNumberRuleIsDeterministicAndBuyerScoped() {
        String first = VirtualOrderServiceImpl.buildOrderNumber(BUYER_ID, KEY);
        String second = VirtualOrderServiceImpl.buildOrderNumber(BUYER_ID, KEY);
        String anotherBuyer = VirtualOrderServiceImpl.buildOrderNumber(5L, KEY);

        assertThat(first).isEqualTo(EXPECTED_ORDER_NO).hasSize(32);
        assertThat(second).isEqualTo(first);
        assertThat(anotherBuyer).isNotEqualTo(first);
        assertThat(anotherBuyer).startsWith("YXNP").hasSize(32);
    }
}
