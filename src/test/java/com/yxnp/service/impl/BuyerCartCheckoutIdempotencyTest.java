package com.yxnp.service.impl;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowableOfType;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.yxnp.dto.CartCheckoutItemResult;
import com.yxnp.dto.CartCheckoutRequest;
import com.yxnp.dto.CartCheckoutResponse;
import com.yxnp.dto.OrderCreateRequest;
import com.yxnp.dto.OrderCreateResult;
import com.yxnp.dto.OrderDetailResponse;
import com.yxnp.dto.SupplyInfoResponse;
import com.yxnp.entity.CartCheckoutRecord;
import com.yxnp.entity.SysUser;
import com.yxnp.entity.VirtualOrder;
import com.yxnp.entity.VirtualOrderItem;
import com.yxnp.exception.OrderBusinessException;
import com.yxnp.mapper.CartCheckoutRecordMapper;
import com.yxnp.mapper.SupplyInfoMapper;
import com.yxnp.mapper.SysUserMapper;
import com.yxnp.mapper.VirtualOrderItemMapper;
import com.yxnp.mapper.VirtualOrderMapper;
import com.yxnp.service.VirtualOrderService;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.mockito.ArgumentCaptor;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.mock.web.MockHttpSession;

/**
 * 整次购物车结算幂等：完整成功、部分成功、全部失败、内容冲突、超时恢复和买家隔离。
 * 使用内存中的记录 Mapper 代替数据库，验证 Service 分支与结果重放，不把它称为真实 MySQL 测试。
 */
class BuyerCartCheckoutIdempotencyTest {

    private static final String CHECKOUT_KEY = "33333333-3333-4333-8333-333333333333";

    private SupplyInfoMapper supplyInfoMapper;
    private SysUserMapper sysUserMapper;
    private VirtualOrderService virtualOrderService;
    private VirtualOrderMapper virtualOrderMapper;
    private VirtualOrderItemMapper virtualOrderItemMapper;
    private InMemoryCheckoutRecordMapper recordMapper;
    private BuyerCartServiceImpl service;
    private MockHttpSession session;

    @BeforeEach
    void setUp() {
        supplyInfoMapper = mock(SupplyInfoMapper.class);
        sysUserMapper = mock(SysUserMapper.class);
        virtualOrderService = mock(VirtualOrderService.class);
        virtualOrderMapper = mock(VirtualOrderMapper.class);
        virtualOrderItemMapper = mock(VirtualOrderItemMapper.class);
        recordMapper = new InMemoryCheckoutRecordMapper();
        service = new BuyerCartServiceImpl(supplyInfoMapper, sysUserMapper, virtualOrderService,
                recordMapper, new ObjectMapper(), virtualOrderMapper, virtualOrderItemMapper);
        session = new MockHttpSession();
        active(10L);
        active(20L);
    }

    @Test
    void completedCheckoutReplaysSavedResultWithoutCallingOrderServiceAgain() throws Exception {
        useCart(10L, cartOf(5L, 2, 6L, 3));
        when(supplyInfoMapper.selectBuyerSupplyById(5L)).thenReturn(supply(5L, "徐闻菠萝", "3.80"));
        when(supplyInfoMapper.selectBuyerSupplyById(6L)).thenReturn(supply(6L, "廉江红橙", "5.60"));
        OrderDetailResponse order101 = order(101L);
        OrderDetailResponse order102 = order(102L);
        when(virtualOrderService.createOrder(eq(10L), anyString(), any(OrderCreateRequest.class)))
                .thenReturn(OrderCreateResult.created(order101))
                .thenReturn(OrderCreateResult.created(order102));

        CartCheckoutResponse first = service.checkout(10L, session, CHECKOUT_KEY, checkout());
        assertThat(first.getSuccessCount()).isEqualTo(2);
        assertThat(first.getResults()).extracting("orderId").containsExactly(101L, 102L);
        CartCheckoutRecord stored = recordMapper.record(10L, CHECKOUT_KEY);
        assertThat(stored.getStatus()).isEqualTo(1);
        assertThat(stored.getRequestFingerprint()).matches("[0-9a-f]{64}");
        assertThat(stored.getRequestJson()).contains(
                "\"items\":[{\"supplyId\":5,\"quantity\":2},{\"supplyId\":6,\"quantity\":3}]");
        String firstJson = new ObjectMapper().writeValueAsString(first);

        CartCheckoutResponse replay = service.checkout(10L, session, CHECKOUT_KEY, checkout());
        assertThat(new ObjectMapper().writeValueAsString(replay)).isEqualTo(firstJson);
        assertThat(replay.getSuccessCount()).isEqualTo(2);
        assertThat(replay.getResults()).extracting("orderId").containsExactly(101L, 102L);
        assertThat(replay.getCart().getItems()).isEmpty();
        verify(virtualOrderService, times(2)).createOrder(eq(10L), anyString(),
                any(OrderCreateRequest.class));
        assertThat(recordMapper.size()).isEqualTo(1);
    }

    @Test
    void partialSuccessReplayReturnsOriginalFullResultAndDoesNotRetryFailedItem() throws Exception {
        useCart(10L, cartOf(5L, 2, 6L, 3));
        when(supplyInfoMapper.selectBuyerSupplyById(5L)).thenReturn(supply(5L, "徐闻菠萝", "3.80"));
        when(supplyInfoMapper.selectBuyerSupplyById(6L)).thenReturn(null);
        when(supplyInfoMapper.selectResponseById(6L)).thenReturn(supply(6L, "廉江红橙", "5.60"));
        OrderDetailResponse order101 = order(101L);
        when(virtualOrderService.createOrder(eq(10L), anyString(), any(OrderCreateRequest.class)))
                .thenReturn(OrderCreateResult.created(order101));

        CartCheckoutResponse first = service.checkout(10L, session, CHECKOUT_KEY, checkout());
        assertThat(first.getSuccessCount()).isEqualTo(1);
        assertThat(first.getFailureCount()).isEqualTo(1);
        assertThat(first.getResults().get(1).getErrorCode()).isEqualTo("SUPPLY_NOT_AVAILABLE");
        String firstJson = new ObjectMapper().writeValueAsString(first);
        clearInvocations(supplyInfoMapper);
        when(supplyInfoMapper.selectBuyerSupplyById(6L)).thenReturn(supply(6L, "廉江红橙", "5.60"));

        CartCheckoutResponse replay = service.checkout(10L, session, CHECKOUT_KEY, checkout());
        assertThat(new ObjectMapper().writeValueAsString(replay)).isEqualTo(firstJson);
        assertThat(replay.getResults().get(0).getOrderId()).isEqualTo(101L);
        assertThat(replay.getResults().get(1).isSuccess()).isFalse();
        assertThat(replay.getResults().get(1).getErrorCode()).isEqualTo("SUPPLY_NOT_AVAILABLE");
        assertThat(replay.getCart().getItems()).extracting("supplyId").containsExactly(6L);
        verifyNoInteractions(supplyInfoMapper);
        verify(virtualOrderService, times(1)).createOrder(eq(10L), anyString(),
                any(OrderCreateRequest.class));
    }

    @Test
    void sameKeyWithDifferentCartOrContactReturnsConflictWithoutNewOrder() {
        useCart(10L, cartOf(5L, 2));
        when(supplyInfoMapper.selectBuyerSupplyById(5L)).thenReturn(supply(5L, "徐闻菠萝", "3.80"));
        OrderDetailResponse order101 = order(101L);
        when(virtualOrderService.createOrder(eq(10L), anyString(), any(OrderCreateRequest.class)))
                .thenReturn(OrderCreateResult.created(order101));
        service.checkout(10L, session, CHECKOUT_KEY, checkout());

        useCart(10L, cartOf(6L, 1));
        assertConflict(() -> service.checkout(10L, session, CHECKOUT_KEY, checkout()));

        useCart(10L, cartOf(5L, 3));
        assertConflict(() -> service.checkout(10L, session, CHECKOUT_KEY, checkout()));

        useCart(10L, cartOf());
        CartCheckoutRequest changedName = checkout();
        changedName.setContactName("李四");
        assertConflict(() -> service.checkout(10L, session, CHECKOUT_KEY, changedName));
        CartCheckoutRequest changedPhone = checkout();
        changedPhone.setContactPhone("13800000005");
        assertConflict(() -> service.checkout(10L, session, CHECKOUT_KEY, changedPhone));
        CartCheckoutRequest changedAddress = checkout();
        changedAddress.setShippingAddress("广东省湛江市");
        assertConflict(() -> service.checkout(10L, session, CHECKOUT_KEY, changedAddress));

        verify(virtualOrderService, times(1)).createOrder(eq(10L), anyString(),
                any(OrderCreateRequest.class));
        assertThat(recordMapper.size()).isEqualTo(1);
    }

    @Test
    void differentBuyersCanUseSameKeyIndependently() {
        useCart(10L, cartOf(5L, 1));
        useCart(20L, cartOf(5L, 2));
        when(supplyInfoMapper.selectBuyerSupplyById(5L)).thenReturn(supply(5L, "徐闻菠萝", "3.80"));
        OrderDetailResponse order101 = order(101L);
        OrderDetailResponse order201 = order(201L);
        when(virtualOrderService.createOrder(eq(10L), anyString(), any(OrderCreateRequest.class)))
                .thenReturn(OrderCreateResult.created(order101));
        when(virtualOrderService.createOrder(eq(20L), anyString(), any(OrderCreateRequest.class)))
                .thenReturn(OrderCreateResult.created(order201));

        CartCheckoutResponse firstBuyer = service.checkout(10L, session, CHECKOUT_KEY, checkout());
        CartCheckoutResponse secondBuyer = service.checkout(20L, session, CHECKOUT_KEY, checkout());

        assertThat(firstBuyer.getResults().get(0).getOrderId()).isEqualTo(101L);
        assertThat(secondBuyer.getResults().get(0).getOrderId()).isEqualTo(201L);
        assertThat(recordMapper.size()).isEqualTo(2);
        assertThat(recordMapper.record(10L, CHECKOUT_KEY)).isNotNull();
        assertThat(recordMapper.record(20L, CHECKOUT_KEY)).isNotNull();
    }

    @Test
    void allFailedCheckoutIsCompletedAndReplayedAsOriginalFailures() throws Exception {
        useCart(10L, cartOf(5L, 1));
        when(supplyInfoMapper.selectBuyerSupplyById(5L)).thenReturn(null);
        when(supplyInfoMapper.selectResponseById(5L)).thenReturn(null);

        CartCheckoutResponse first = service.checkout(10L, session, CHECKOUT_KEY, checkout());
        assertThat(first.getSuccessCount()).isZero();
        assertThat(first.getFailureCount()).isEqualTo(1);
        assertThat(first.getResults().get(0).getErrorCode()).isEqualTo("SUPPLY_NOT_AVAILABLE");
        assertThat(recordMapper.record(10L, CHECKOUT_KEY).getStatus()).isEqualTo(1);

        CartCheckoutResponse replay = service.checkout(10L, session, CHECKOUT_KEY, checkout());
        assertThat(replay.getSuccessCount()).isZero();
        assertThat(replay.getFailureCount()).isEqualTo(1);
        assertThat(replay.getResults().get(0).getErrorCode())
                .isEqualTo(first.getResults().get(0).getErrorCode());
        verify(virtualOrderService, never()).createOrder(any(), anyString(),
                any(OrderCreateRequest.class));
    }

    @Test
    void freshProcessingRecordReturnsCheckoutInProgressAndDoesNotCallOrderServiceAgain() {
        useCart(10L, cartOf(5L, 1));
        when(supplyInfoMapper.selectBuyerSupplyById(5L)).thenReturn(supply(5L, "徐闻菠萝", "3.80"));
        OrderDetailResponse order101 = order(101L);
        when(virtualOrderService.createOrder(eq(10L), anyString(), any(OrderCreateRequest.class)))
                .thenReturn(OrderCreateResult.created(order101));
        service.checkout(10L, session, CHECKOUT_KEY, checkout());
        CartCheckoutRecord record = recordMapper.record(10L, CHECKOUT_KEY);
        record.setStatus(CartCheckoutRecord.STATUS_PROCESSING);
        record.setCheckoutResult(null);
        record.setUpdatedAt(LocalDateTime.now());
        stubMatchingOrder(10L, 5L, 1, 101L);

        OrderBusinessException ex = catchThrowableOfType(
                () -> service.checkout(10L, session, CHECKOUT_KEY, checkout()),
                OrderBusinessException.class);
        assertThat(ex.getCode()).isEqualTo("CHECKOUT_IN_PROGRESS");
        verify(virtualOrderService, times(1)).createOrder(eq(10L), anyString(),
                any(OrderCreateRequest.class));
    }

    @Test
    void staleProcessingRecordIsClaimedWithNewTokenAndReplaysExistingOrders() {
        useCart(10L, cartOf(5L, 1));
        when(supplyInfoMapper.selectBuyerSupplyById(5L)).thenReturn(supply(5L, "徐闻菠萝", "3.80"));
        OrderDetailResponse order101 = order(101L);
        when(virtualOrderService.createOrder(eq(10L), anyString(), any(OrderCreateRequest.class)))
                .thenReturn(OrderCreateResult.created(order101));
        service.checkout(10L, session, CHECKOUT_KEY, checkout());
        CartCheckoutRecord record = recordMapper.record(10L, CHECKOUT_KEY);
        String oldToken = record.getProcessingToken();
        record.setStatus(CartCheckoutRecord.STATUS_PROCESSING);
        record.setCheckoutResult(null);
        record.setProcessingToken("old-token");
        record.setUpdatedAt(LocalDateTime.now().minusMinutes(2));
        when(virtualOrderService.createOrder(eq(10L), anyString(),
                any(OrderCreateRequest.class)))
                .thenReturn(OrderCreateResult.replayed(order101));
        stubMatchingOrder(10L, 5L, 1, 101L);

        CartCheckoutResponse recovered = service.checkout(10L, session, CHECKOUT_KEY, checkout());

        assertThat(recovered.getSuccessCount()).isEqualTo(1);
        assertThat(recovered.getResults().get(0).getOrderId()).isEqualTo(101L);
        assertThat(recovered.getResults().get(0).isReplayed()).isTrue();
        assertThat(record.getStatus()).isEqualTo(1);
        assertThat(record.getProcessingToken()).isNotEqualTo("old-token");
        assertThat(record.getProcessingToken()).isNotEqualTo(oldToken);
        String savedResult = record.getCheckoutResult();
        assertThat(recordMapper.complete(record.getId(), "old-token", "stale-overwrite")).isZero();
        assertThat(record.getCheckoutResult()).isEqualTo(savedResult);
        verify(virtualOrderService, times(2)).createOrder(eq(10L), anyString(),
                any(OrderCreateRequest.class));

        service.checkout(10L, session, CHECKOUT_KEY, checkout());
        verify(virtualOrderService, times(2)).createOrder(eq(10L), anyString(),
                any(OrderCreateRequest.class));
    }

    @Test
    void duplicateInsertFallsBackToConcurrentProcessingRecordWithoutCreatingOrder() {
        useCart(10L, cartOf(5L, 1));
        CartCheckoutRecord concurrent = new CartCheckoutRecord();
        concurrent.setId(77L);
        concurrent.setBuyerId(10L);
        concurrent.setIdempotencyKey(CHECKOUT_KEY);
        concurrent.setRequestJson("{\"buyerId\":10,\"contactName\":\"张三\","
                + "\"contactPhone\":\"13800000004\",\"shippingAddress\":\"广东省徐闻县\","
                + "\"items\":[{\"supplyId\":5,\"quantity\":1}]}");
        concurrent.setRequestFingerprint(sha256Hex(concurrent.getRequestJson()));
        concurrent.setStatus(CartCheckoutRecord.STATUS_PROCESSING);
        concurrent.setProcessingToken("other-worker");
        concurrent.setUpdatedAt(LocalDateTime.now());
        CartCheckoutRecordMapper raceMapper = mock(CartCheckoutRecordMapper.class);
        when(raceMapper.selectByBuyerAndKey(10L, CHECKOUT_KEY))
                .thenReturn(null).thenReturn(concurrent).thenReturn(concurrent);
        when(raceMapper.insert(any(CartCheckoutRecord.class)))
                .thenThrow(new DuplicateKeyException("duplicate buyer and key"));
        BuyerCartServiceImpl raceService = new BuyerCartServiceImpl(supplyInfoMapper, sysUserMapper,
                virtualOrderService, raceMapper, new ObjectMapper(),
                virtualOrderMapper, virtualOrderItemMapper);

        OrderBusinessException ex = catchThrowableOfType(
                () -> raceService.checkout(10L, session, CHECKOUT_KEY, checkout()),
                OrderBusinessException.class);

        assertThat(ex.getCode()).isEqualTo("CHECKOUT_IN_PROGRESS");
        verify(raceMapper, times(1)).insert(any(CartCheckoutRecord.class));
        verify(virtualOrderService, never()).createOrder(any(), anyString(),
                any(OrderCreateRequest.class));
    }

    @Test
    void staleRecoveryRejectsCartQuantityChangedAfterOrderSucceeded() {
        useCart(10L, cartOf(5L, 2));
        when(supplyInfoMapper.selectBuyerSupplyById(5L)).thenReturn(supply(5L, "徐闻菠萝", "3.80"));
        OrderDetailResponse order101 = order(101L);
        when(virtualOrderService.createOrder(eq(10L), anyString(), any(OrderCreateRequest.class)))
                .thenReturn(OrderCreateResult.created(order101));
        service.checkout(10L, session, CHECKOUT_KEY, checkout());
        CartCheckoutRecord record = recordMapper.record(10L, CHECKOUT_KEY);
        record.setStatus(CartCheckoutRecord.STATUS_PROCESSING);
        record.setCheckoutResult(null);
        record.setProcessingToken("old-token");
        record.setUpdatedAt(LocalDateTime.now().minusMinutes(2));
        useCart(10L, cartOf(5L, 3));
        OrderBusinessException ex = catchThrowableOfType(
                () -> service.checkout(10L, session, CHECKOUT_KEY, checkout()),
                OrderBusinessException.class);
        assertThat(ex).isNotNull();
        assertThat(ex.getCode()).isEqualTo("IDEMPOTENCY_CONFLICT");
        @SuppressWarnings("unchecked")
        LinkedHashMap<Long, Integer> cartAfterRecovery =
                (LinkedHashMap<Long, Integer>) session.getAttribute(
                        BuyerCartServiceImpl.CART_ATTRIBUTE_PREFIX + 10L);
        assertThat(cartAfterRecovery).containsEntry(5L, 3);
        assertThat(record.getStatus()).isEqualTo(CartCheckoutRecord.STATUS_PROCESSING);
        assertThat(record.getProcessingToken()).isEqualTo("old-token");
        assertThat(record.getCheckoutResult()).isNull();
        verify(virtualOrderService, times(1)).createOrder(eq(10L), anyString(),
                any(OrderCreateRequest.class));
    }

    @Test
    void processingRecordRejectsChangedItemOrQuantityBeforeStaleClaim() {
        useCart(10L, cartOf(5L, 2));
        when(supplyInfoMapper.selectBuyerSupplyById(5L)).thenReturn(supply(5L, "徐闻菠萝", "3.80"));
        OrderDetailResponse order101 = order(101L);
        when(virtualOrderService.createOrder(eq(10L), anyString(), any(OrderCreateRequest.class)))
                .thenReturn(OrderCreateResult.created(order101));
        service.checkout(10L, session, CHECKOUT_KEY, checkout());
        CartCheckoutRecord record = recordMapper.record(10L, CHECKOUT_KEY);
        record.setStatus(CartCheckoutRecord.STATUS_PROCESSING);
        record.setCheckoutResult(null);
        record.setProcessingToken("old-token");
        record.setUpdatedAt(LocalDateTime.now().minusMinutes(2));

        useCart(10L, cartOf(6L, 1));
        assertConflict(() -> service.checkout(10L, session, CHECKOUT_KEY, checkout()));
        assertThat(record.getStatus()).isEqualTo(CartCheckoutRecord.STATUS_PROCESSING);
        assertThat(record.getProcessingToken()).isEqualTo("old-token");
        assertThat(record.getCheckoutResult()).isNull();

        record.setUpdatedAt(LocalDateTime.now());
        useCart(10L, cartOf(5L, 3));
        assertConflict(() -> service.checkout(10L, session, CHECKOUT_KEY, checkout()));
        assertThat(record.getStatus()).isEqualTo(CartCheckoutRecord.STATUS_PROCESSING);
        assertThat(record.getProcessingToken()).isEqualTo("old-token");

        verify(virtualOrderService, times(1)).createOrder(eq(10L), anyString(),
                any(OrderCreateRequest.class));
    }

    @Test
    void processingRecordRejectsChangedContactDetailsBeforeStaleClaim() {
        useCart(10L, cartOf(5L, 1));
        when(supplyInfoMapper.selectBuyerSupplyById(5L)).thenReturn(supply(5L, "徐闻菠萝", "3.80"));
        OrderDetailResponse order101 = order(101L);
        when(virtualOrderService.createOrder(eq(10L), anyString(), any(OrderCreateRequest.class)))
                .thenReturn(OrderCreateResult.created(order101));
        service.checkout(10L, session, CHECKOUT_KEY, checkout());
        CartCheckoutRecord record = recordMapper.record(10L, CHECKOUT_KEY);
        record.setStatus(CartCheckoutRecord.STATUS_PROCESSING);
        record.setCheckoutResult(null);
        record.setProcessingToken("old-token");
        record.setUpdatedAt(LocalDateTime.now().minusMinutes(2));
        useCart(10L, cartOf(5L, 1));

        CartCheckoutRequest changedName = checkout();
        changedName.setContactName("李四");
        assertConflict(() -> service.checkout(10L, session, CHECKOUT_KEY, changedName));
        CartCheckoutRequest changedPhone = checkout();
        changedPhone.setContactPhone("13800000005");
        assertConflict(() -> service.checkout(10L, session, CHECKOUT_KEY, changedPhone));
        CartCheckoutRequest changedAddress = checkout();
        changedAddress.setShippingAddress("广东省湛江市");
        assertConflict(() -> service.checkout(10L, session, CHECKOUT_KEY, changedAddress));

        assertThat(record.getStatus()).isEqualTo(CartCheckoutRecord.STATUS_PROCESSING);
        assertThat(record.getProcessingToken()).isEqualTo("old-token");
        assertThat(record.getCheckoutResult()).isNull();
        verify(virtualOrderService, times(1)).createOrder(eq(10L), anyString(),
                any(OrderCreateRequest.class));
    }

    @Test
    void staleProcessingRecoversAfterPartialSuccessAndReplaysExistingOrder() {
        useCart(10L, cartOf(5L, 2, 6L, 3));
        when(supplyInfoMapper.selectBuyerSupplyById(5L)).thenReturn(supply(5L, "徐闻菠萝", "3.80"));
        when(supplyInfoMapper.selectBuyerSupplyById(6L)).thenReturn(supply(6L, "廉江红橙", "5.60"));
        OrderDetailResponse order101 = order(101L);
        OrderDetailResponse order102 = order(102L);
        when(virtualOrderService.createOrder(eq(10L), anyString(), any(OrderCreateRequest.class)))
                .thenReturn(OrderCreateResult.created(order101))
                .thenThrow(new IllegalStateException("simulated crash after first order"))
                .thenReturn(OrderCreateResult.replayed(order101))
                .thenReturn(OrderCreateResult.created(order102));

        IllegalStateException ex = catchThrowableOfType(
                () -> service.checkout(10L, session, CHECKOUT_KEY, checkout()),
                IllegalStateException.class);
        assertThat(ex).hasMessage("simulated crash after first order");
        CartCheckoutRecord record = recordMapper.record(10L, CHECKOUT_KEY);
        assertThat(record.getStatus()).isEqualTo(CartCheckoutRecord.STATUS_PROCESSING);
        assertThat(record.getCheckoutResult()).isNull();
        @SuppressWarnings("unchecked")
        LinkedHashMap<Long, Integer> cartAfterCrash =
                (LinkedHashMap<Long, Integer>) session.getAttribute(
                        BuyerCartServiceImpl.CART_ATTRIBUTE_PREFIX + 10L);
        assertThat(cartAfterCrash).hasSize(1).containsEntry(6L, 3);

        stubMatchingOrder(10L, 5L, 2, 101L);
        record.setUpdatedAt(LocalDateTime.now().minusMinutes(2));
        CartCheckoutResponse recovered = service.checkout(10L, session, CHECKOUT_KEY, checkout());

        assertThat(recovered.getSuccessCount()).isEqualTo(2);
        assertThat(recovered.getFailureCount()).isZero();
        assertThat(recovered.getResults().get(0).isReplayed()).isTrue();
        assertThat(recovered.getResults().get(0).getOrderId()).isEqualTo(101L);
        assertThat(recovered.getResults().get(1).isReplayed()).isFalse();
        assertThat(recovered.getResults().get(1).getOrderId()).isEqualTo(102L);
        assertThat(record.getStatus()).isEqualTo(CartCheckoutRecord.STATUS_COMPLETED);
        assertThat(record.getCheckoutResult()).isNotBlank();
        @SuppressWarnings("unchecked")
        LinkedHashMap<Long, Integer> cartAfterRecovery =
                (LinkedHashMap<Long, Integer>) session.getAttribute(
                        BuyerCartServiceImpl.CART_ATTRIBUTE_PREFIX + 10L);
        assertThat(cartAfterRecovery).isEmpty();

        ArgumentCaptor<String> keys = ArgumentCaptor.forClass(String.class);
        verify(virtualOrderService, times(4)).createOrder(eq(10L), keys.capture(),
                any(OrderCreateRequest.class));
        String key5 = BuyerCartServiceImpl.deriveItemIdempotencyKey(CHECKOUT_KEY, 5L);
        String key6 = BuyerCartServiceImpl.deriveItemIdempotencyKey(CHECKOUT_KEY, 6L);
        assertThat(keys.getAllValues()).containsExactly(key5, key6, key5, key6);
    }

    @Test
    void staleProcessingAllowsRecoveryWhenSuccessfulOrderStillInCart() {
        useCart(10L, cartOf(5L, 2, 6L, 3));
        when(supplyInfoMapper.selectBuyerSupplyById(5L)).thenReturn(supply(5L, "徐闻菠萝", "3.80"));
        when(supplyInfoMapper.selectBuyerSupplyById(6L)).thenReturn(supply(6L, "廉江红橙", "5.60"));
        OrderDetailResponse order101 = order(101L);
        OrderDetailResponse order102 = order(102L);
        when(virtualOrderService.createOrder(eq(10L), anyString(), any(OrderCreateRequest.class)))
                .thenReturn(OrderCreateResult.created(order101))
                .thenThrow(new IllegalStateException("simulated crash before cart removal"))
                .thenReturn(OrderCreateResult.replayed(order101))
                .thenReturn(OrderCreateResult.created(order102));

        catchThrowableOfType(
                () -> service.checkout(10L, session, CHECKOUT_KEY, checkout()),
                IllegalStateException.class);
        CartCheckoutRecord record = recordMapper.record(10L, CHECKOUT_KEY);
        assertThat(record.getStatus()).isEqualTo(CartCheckoutRecord.STATUS_PROCESSING);
        useCart(10L, cartOf(5L, 2, 6L, 3));
        record.setUpdatedAt(LocalDateTime.now().minusMinutes(2));

        CartCheckoutResponse recovered = service.checkout(10L, session, CHECKOUT_KEY, checkout());

        assertThat(recovered.getSuccessCount()).isEqualTo(2);
        assertThat(recovered.getResults().get(0).isReplayed()).isTrue();
        assertThat(recovered.getResults().get(1).getOrderId()).isEqualTo(102L);
        assertThat(record.getStatus()).isEqualTo(CartCheckoutRecord.STATUS_COMPLETED);
        @SuppressWarnings("unchecked")
        LinkedHashMap<Long, Integer> cartAfterRecovery =
                (LinkedHashMap<Long, Integer>) session.getAttribute(
                        BuyerCartServiceImpl.CART_ATTRIBUTE_PREFIX + 10L);
        assertThat(cartAfterRecovery).isEmpty();
        verify(virtualOrderService, times(4)).createOrder(eq(10L), anyString(),
                any(OrderCreateRequest.class));
    }

    @Test
    void existingRecordWithFingerprintMismatchFailsClosed() {
        useCart(10L, cartOf(5L, 1));
        when(supplyInfoMapper.selectBuyerSupplyById(5L)).thenReturn(supply(5L, "徐闻菠萝", "3.80"));
        OrderDetailResponse order101 = order(101L);
        when(virtualOrderService.createOrder(eq(10L), anyString(), any(OrderCreateRequest.class)))
                .thenReturn(OrderCreateResult.created(order101));
        service.checkout(10L, session, CHECKOUT_KEY, checkout());
        CartCheckoutRecord record = recordMapper.record(10L, CHECKOUT_KEY);
        record.setRequestFingerprint(
                "0000000000000000000000000000000000000000000000000000000000000000");

        IllegalStateException ex = catchThrowableOfType(
                () -> service.checkout(10L, session, CHECKOUT_KEY, checkout()),
                IllegalStateException.class);

        assertThat(ex).hasMessageContaining("指纹");
        verify(virtualOrderService, times(1)).createOrder(eq(10L), anyString(),
                any(OrderCreateRequest.class));
    }

    @Test
    void existingRecordRejectsSnapshotBuyerMismatch() {
        useCart(10L, cartOf(5L, 1));
        when(supplyInfoMapper.selectBuyerSupplyById(5L)).thenReturn(supply(5L, "徐闻菠萝", "3.80"));
        OrderDetailResponse order101 = order(101L);
        when(virtualOrderService.createOrder(eq(10L), anyString(), any(OrderCreateRequest.class)))
                .thenReturn(OrderCreateResult.created(order101));
        service.checkout(10L, session, CHECKOUT_KEY, checkout());
        CartCheckoutRecord record = recordMapper.record(10L, CHECKOUT_KEY);
        String tampered = record.getRequestJson().replace("\"buyerId\":10", "\"buyerId\":20");
        record.setRequestJson(tampered);
        record.setRequestFingerprint(sha256Hex(tampered));

        IllegalStateException ex = catchThrowableOfType(
                () -> service.checkout(10L, session, CHECKOUT_KEY, checkout()),
                IllegalStateException.class);

        assertThat(ex).hasMessageContaining("采购商");
        verify(virtualOrderService, times(1)).createOrder(eq(10L), anyString(),
                any(OrderCreateRequest.class));
    }

    private void assertConflict(ThrowingCallable callable) {
        OrderBusinessException ex = catchThrowableOfType(callable,
                OrderBusinessException.class);
        assertThat(ex).isNotNull();
        assertThat(ex.getCode()).isEqualTo("IDEMPOTENCY_CONFLICT");
    }

    private void stubMatchingOrder(long buyerId, long supplyId, int quantity, long orderId) {
        String itemKey = BuyerCartServiceImpl.deriveItemIdempotencyKey(CHECKOUT_KEY, supplyId);
        VirtualOrder order = new VirtualOrder();
        order.setId(orderId);
        order.setOrderNo(VirtualOrderServiceImpl.buildOrderNumber(buyerId, itemKey));
        order.setBuyerId(buyerId);
        order.setSupplyInfoId(supplyId);
        order.setContactName("张三");
        order.setContactPhone("13800000004");
        order.setShippingAddress("广东省徐闻县");
        order.setOrderStatus(4);
        VirtualOrderItem item = new VirtualOrderItem();
        item.setId(orderId);
        item.setOrderId(orderId);
        item.setSupplyInfoId(supplyId);
        item.setQuantity(BigDecimal.valueOf(quantity));
        when(virtualOrderMapper.selectByOrderNo(order.getOrderNo())).thenReturn(order);
        when(virtualOrderItemMapper.selectByOrderId(orderId)).thenReturn(item);
    }

    private static String sha256Hex(String value) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256")
                    .digest(value.getBytes(StandardCharsets.UTF_8));
            StringBuilder builder = new StringBuilder(64);
            for (byte b : digest) {
                builder.append(Character.forDigit((b >>> 4) & 0x0F, 16))
                        .append(Character.forDigit(b & 0x0F, 16));
            }
            return builder.toString();
        } catch (Exception ex) {
            throw new IllegalStateException(ex);
        }
    }

    private void active(long userId) {
        SysUser user = new SysUser();
        user.setId(userId);
        user.setRole(2);
        user.setStatus(1);
        when(sysUserMapper.selectCurrentUserById(userId)).thenReturn(user);
    }

    private SupplyInfoResponse supply(long id, String name, String price) {
        SupplyInfoResponse response = new SupplyInfoResponse();
        response.setId(id);
        response.setProductName(name);
        response.setCategoryName("水果");
        response.setFarmerUsername("farmer");
        response.setFarmerRealName("陈志强");
        response.setPrice(new BigDecimal(price));
        response.setStock(new BigDecimal("100000.00"));
        response.setUnit("斤");
        response.setOrigin("徐闻");
        response.setImageUrl("/images/" + id + ".png");
        return response;
    }

    private OrderDetailResponse order(long orderId) {
        OrderDetailResponse order = mock(OrderDetailResponse.class);
        when(order.getOrderId()).thenReturn(orderId);
        when(order.getOrderNo()).thenReturn("YXNP" + orderId);
        when(order.getOrderAmount()).thenReturn(new BigDecimal("38.00"));
        return order;
    }

    private CartCheckoutRequest checkout() {
        CartCheckoutRequest request = new CartCheckoutRequest();
        request.setContactName(" 张三 ");
        request.setContactPhone("13800000004");
        request.setShippingAddress("广东省徐闻县");
        return request;
    }

    private LinkedHashMap<Long, Integer> cartOf(long... values) {
        LinkedHashMap<Long, Integer> cart = new LinkedHashMap<Long, Integer>();
        for (int i = 0; i < values.length; i += 2) {
            cart.put(values[i], (int) values[i + 1]);
        }
        return cart;
    }

    private void useCart(long userId, LinkedHashMap<Long, Integer> cart) {
        session.setAttribute(BuyerCartServiceImpl.CART_ATTRIBUTE_PREFIX + userId, cart);
    }

    private static final class InMemoryCheckoutRecordMapper implements CartCheckoutRecordMapper {

        private final Map<String, CartCheckoutRecord> records =
                new LinkedHashMap<String, CartCheckoutRecord>();
        private long nextId = 1L;

        @Override
        public CartCheckoutRecord selectByBuyerAndKey(Long buyerId, String idempotencyKey) {
            CartCheckoutRecord record = records.get(key(buyerId, idempotencyKey));
            return record == null ? null : copy(record);
        }

        @Override
        public int insert(CartCheckoutRecord record) {
            String key = key(record.getBuyerId(), record.getIdempotencyKey());
            if (records.containsKey(key)) {
                throw new DuplicateKeyException("duplicate cart checkout buyer and key");
            }
            record.setId(nextId++);
            LocalDateTime now = LocalDateTime.now();
            record.setCreatedAt(now);
            record.setUpdatedAt(now);
            records.put(key, copy(record));
            return 1;
        }

        @Override
        public int claimStale(Long id, String processingToken) {
            CartCheckoutRecord record = find(id);
            if (record != null && record.getStatus() == 0
                    && record.getUpdatedAt() != null
                    && record.getUpdatedAt().isBefore(LocalDateTime.now().minusSeconds(60))) {
                record.setProcessingToken(processingToken);
                record.setUpdatedAt(LocalDateTime.now());
                return 1;
            }
            return 0;
        }

        @Override
        public int touchProcessing(Long id, String processingToken) {
            CartCheckoutRecord record = find(id);
            if (record != null && record.getStatus() == 0
                    && processingToken.equals(record.getProcessingToken())) {
                record.setUpdatedAt(LocalDateTime.now());
                return 1;
            }
            return 0;
        }

        @Override
        public int complete(Long id, String processingToken, String checkoutResult) {
            CartCheckoutRecord record = find(id);
            if (record != null && record.getStatus() == 0
                    && processingToken.equals(record.getProcessingToken())) {
                record.setCheckoutResult(checkoutResult);
                record.setStatus(1);
                record.setUpdatedAt(LocalDateTime.now());
                return 1;
            }
            return 0;
        }

        int size() {
            return records.size();
        }

        CartCheckoutRecord record(Long buyerId, String idempotencyKey) {
            return records.get(key(buyerId, idempotencyKey));
        }

        private CartCheckoutRecord find(Long id) {
            for (CartCheckoutRecord record : records.values()) {
                if (id.equals(record.getId())) {
                    return record;
                }
            }
            return null;
        }

        private static String key(Long buyerId, String idempotencyKey) {
            return buyerId + "|" + idempotencyKey;
        }

        private static CartCheckoutRecord copy(CartCheckoutRecord source) {
            CartCheckoutRecord target = new CartCheckoutRecord();
            target.setId(source.getId());
            target.setBuyerId(source.getBuyerId());
            target.setIdempotencyKey(source.getIdempotencyKey());
            target.setRequestFingerprint(source.getRequestFingerprint());
            target.setRequestJson(source.getRequestJson());
            target.setCheckoutResult(source.getCheckoutResult());
            target.setStatus(source.getStatus());
            target.setProcessingToken(source.getProcessingToken());
            target.setCreatedAt(source.getCreatedAt());
            target.setUpdatedAt(source.getUpdatedAt());
            return target;
        }
    }
}
