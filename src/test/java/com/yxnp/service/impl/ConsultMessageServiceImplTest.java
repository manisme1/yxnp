package com.yxnp.service.impl;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.yxnp.dto.ConsultMessageCreateRequest;
import com.yxnp.dto.ConsultMessagePageResponse;
import com.yxnp.dto.ConsultMessageReplyRequest;
import com.yxnp.dto.ConsultMessageResponse;
import com.yxnp.dto.SupplyInfoResponse;
import com.yxnp.entity.ConsultMessage;
import com.yxnp.exception.ConsultMessageBusinessException;
import com.yxnp.mapper.ConsultMessageMapper;
import com.yxnp.mapper.SupplyInfoMapper;
import java.time.LocalDateTime;
import java.util.Collections;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.transaction.annotation.Transactional;

/**
 * 咨询消息服务纯单元测试：Mockito 模拟 Mapper，不连接 MySQL。
 */
@ExtendWith(MockitoExtension.class)
class ConsultMessageServiceImplTest {

    @Mock
    private ConsultMessageMapper consultMessageMapper;

    @Mock
    private SupplyInfoMapper supplyInfoMapper;

    private ConsultMessageServiceImpl service;

    @BeforeEach
    void setUp() {
        service = new ConsultMessageServiceImpl(consultMessageMapper, supplyInfoMapper);
    }

    @Test
    void createMessageUsesLoginSenderAndSupplyFarmerAndTrimsContent() {
        when(supplyInfoMapper.selectBuyerSupplyById(9L)).thenReturn(supply(9L, 2L));
        when(consultMessageMapper.insertMessage(any(ConsultMessage.class)))
                .thenAnswer(invocation -> {
                    ConsultMessage inserted = invocation.getArgument(0);
                    inserted.setId(101L);
                    return 1;
                });
        ConsultMessageResponse saved = response(101L, 4L, 2L);
        when(consultMessageMapper.selectBuyerMessageById(101L, 4L)).thenReturn(saved);

        ConsultMessageResponse result = service.createMessage(4L,
                new ConsultMessageCreateRequest(9L, "  想长期采购柑橘  "));

        assertThat(result).isSameAs(saved);
        ArgumentCaptor<ConsultMessage> captor = ArgumentCaptor.forClass(ConsultMessage.class);
        verify(consultMessageMapper).insertMessage(captor.capture());
        ConsultMessage inserted = captor.getValue();
        assertThat(inserted.getSupplyInfoId()).isEqualTo(9L);
        assertThat(inserted.getSenderId()).isEqualTo(4L);
        assertThat(inserted.getReceiverId()).isEqualTo(2L);
        assertThat(inserted.getContent()).isEqualTo("想长期采购柑橘");
        assertThat(inserted.getReplyContent()).isNull();
        verify(supplyInfoMapper).selectBuyerSupplyById(9L);
    }

    @Test
    void createMessageRejectsInvalidContentBeforeQueryingSupply() {
        for (String content : new String[]{null, "   ", repeat('咨', 1001)}) {
            ConsultMessageBusinessException ex = assertThrows(
                    ConsultMessageBusinessException.class,
                    () -> service.createMessage(4L,
                            new ConsultMessageCreateRequest(9L, content)));
            assertThat(ex.getCode()).isEqualTo(
                    ConsultMessageBusinessException.CODE_INVALID_CONTENT);
            assertThat(ex.getStatus().value()).isEqualTo(400);
        }
        verifyNoInteractions(consultMessageMapper, supplyInfoMapper);
    }

    @Test
    void createMessageRejectsMissingRequestAndInvalidIds() {
        assertInvalidRequest(() -> service.createMessage(null,
                new ConsultMessageCreateRequest(9L, "内容")));
        assertInvalidRequest(() -> service.createMessage(4L, null));
        assertInvalidRequest(() -> service.createMessage(4L,
                new ConsultMessageCreateRequest(null, "内容")));
        assertInvalidRequest(() -> service.createMessage(4L,
                new ConsultMessageCreateRequest(0L, "内容")));
        verifyNoInteractions(consultMessageMapper, supplyInfoMapper);
    }

    @Test
    void createMessageRejectsInvisibleOrMissingSupply() {
        when(supplyInfoMapper.selectBuyerSupplyById(9L)).thenReturn(null);

        ConsultMessageBusinessException ex = assertThrows(
                ConsultMessageBusinessException.class,
                () -> service.createMessage(4L,
                        new ConsultMessageCreateRequest(9L, "想采购")));

        assertThat(ex.getCode()).isEqualTo(
                ConsultMessageBusinessException.CODE_SUPPLY_NOT_AVAILABLE);
        assertThat(ex.getStatus().value()).isEqualTo(404);
        verify(consultMessageMapper, never()).insertMessage(any(ConsultMessage.class));
    }

    @Test
    void createMessageFailsWhenInsertDoesNotReturnId() {
        when(supplyInfoMapper.selectBuyerSupplyById(9L)).thenReturn(supply(9L, 2L));
        when(consultMessageMapper.insertMessage(any(ConsultMessage.class))).thenReturn(0);

        assertThrows(IllegalStateException.class,
                () -> service.createMessage(4L,
                        new ConsultMessageCreateRequest(9L, "想采购")));
        verify(consultMessageMapper, never()).selectBuyerMessageById(any(), any());
    }

    @Test
    void getBuyerMessagesUsesOffsetAndBuildsPageResponse() {
        ConsultMessageResponse row = response(101L, 4L, 2L);
        when(consultMessageMapper.countBuyerMessages(4L)).thenReturn(25L);
        when(consultMessageMapper.selectBuyerMessages(4L, 10L, 10))
                .thenReturn(Collections.singletonList(row));

        ConsultMessagePageResponse page = service.getBuyerMessages(4L, 2, 10);

        assertThat(page.getRecords()).containsExactly(row);
        assertThat(page.getTotal()).isEqualTo(25L);
        assertThat(page.getPage()).isEqualTo(2);
        assertThat(page.getPageSize()).isEqualTo(10);
        assertThat(page.getTotalPages()).isEqualTo(3L);
        verify(consultMessageMapper).selectBuyerMessages(4L, 10L, 10);
    }

    @Test
    void getBuyerMessagesReturnsEmptyPageWithoutQueryingRows() {
        when(consultMessageMapper.countBuyerMessages(4L)).thenReturn(0L);
        ConsultMessagePageResponse empty = service.getBuyerMessages(4L, 1, 10);
        assertThat(empty.getRecords()).isEmpty();
        assertThat(empty.getTotal()).isZero();
        assertThat(empty.getTotalPages()).isZero();

        when(consultMessageMapper.countBuyerMessages(4L)).thenReturn(3L);
        ConsultMessagePageResponse beyond = service.getBuyerMessages(4L, 3, 2);
        assertThat(beyond.getRecords()).isEmpty();
        assertThat(beyond.getTotal()).isEqualTo(3L);
        assertThat(beyond.getTotalPages()).isEqualTo(2L);
        verify(consultMessageMapper, never()).selectBuyerMessages(any(), any(Long.class),
                any(Integer.class));
    }

    @Test
    void getBuyerMessagesRejectsInvalidPageBoundaries() {
        assertInvalidRequest(() -> service.getBuyerMessages(4L, 0, 10));
        assertInvalidRequest(() -> service.getBuyerMessages(4L, 1, 0));
        assertInvalidRequest(() -> service.getBuyerMessages(4L, 1, 51));
        verifyNoInteractions(consultMessageMapper, supplyInfoMapper);
    }

    @Test
    void buyerDetailIsScopedBySenderAndMissingIsNotFound() {
        ConsultMessageResponse row = response(101L, 4L, 2L);
        when(consultMessageMapper.selectBuyerMessageById(101L, 4L)).thenReturn(row);
        assertThat(service.getBuyerMessageDetail(4L, 101L)).isSameAs(row);

        when(consultMessageMapper.selectBuyerMessageById(404L, 4L)).thenReturn(null);
        ConsultMessageBusinessException ex = assertThrows(
                ConsultMessageBusinessException.class,
                () -> service.getBuyerMessageDetail(4L, 404L));
        assertThat(ex.getCode()).isEqualTo(
                ConsultMessageBusinessException.CODE_MESSAGE_NOT_FOUND);
        assertThat(ex.getStatus().value()).isEqualTo(404);
    }

    @Test
    void getFarmerMessagesPassesOwnerAndReadFilter() {
        ConsultMessageResponse row = response(101L, 4L, 2L);
        when(consultMessageMapper.countFarmerMessages(2L, 0)).thenReturn(1L);
        when(consultMessageMapper.selectFarmerMessages(2L, 0, 0L, 10))
                .thenReturn(Collections.singletonList(row));

        ConsultMessagePageResponse page = service.getFarmerMessages(2L, 0, 1, 10);

        assertThat(page.getRecords()).containsExactly(row);
        verify(consultMessageMapper).selectFarmerMessages(2L, 0, 0L, 10);
    }

    @Test
    void getFarmerMessagesRejectsInvalidReadFilterAndOwner() {
        assertInvalidRequest(() -> service.getFarmerMessages(2L, 2, 1, 10));
        assertInvalidRequest(() -> service.getFarmerMessages(2L, -1, 1, 10));
        assertInvalidRequest(() -> service.getFarmerMessages(null, null, 1, 10));
        verifyNoInteractions(consultMessageMapper, supplyInfoMapper);
    }

    @Test
    void farmerDetailIsScopedByReceiver() {
        ConsultMessageResponse row = response(101L, 4L, 2L);
        when(consultMessageMapper.selectFarmerMessageById(101L, 2L)).thenReturn(row);
        assertThat(service.getFarmerMessageDetail(2L, 101L)).isSameAs(row);

        when(consultMessageMapper.selectFarmerMessageById(101L, 2L)).thenReturn(null);
        assertThrows(ConsultMessageBusinessException.class,
                () -> service.getFarmerMessageDetail(2L, 101L));
    }

    @Test
    void replyMessageTrimsContentAndReturnsSavedRow() {
        ConsultMessageResponse before = response(101L, 4L, 2L);
        ConsultMessageResponse after = response(101L, 4L, 2L);
        after.setReplyContent("农户回复");
        after.setReplyTime(LocalDateTime.of(2026, 12, 23, 21, 0));
        after.setIsRead(1);
        when(consultMessageMapper.selectFarmerMessageById(101L, 2L))
                .thenReturn(before, after);
        when(consultMessageMapper.replyMessage(101L, 2L, "农户回复")).thenReturn(1);

        ConsultMessageResponse result = service.replyMessage(2L, 101L,
                new ConsultMessageReplyRequest("  农户回复  "));

        assertThat(result.getReplyContent()).isEqualTo("农户回复");
        assertThat(result.getIsRead()).isEqualTo(1);
        verify(consultMessageMapper).replyMessage(101L, 2L, "农户回复");
        verify(consultMessageMapper, times(2)).selectFarmerMessageById(101L, 2L);
    }

    @Test
    void replyMessageRejectsSecondReplyWithoutUpdating() {
        ConsultMessageResponse replied = response(101L, 4L, 2L);
        replied.setReplyContent("已回复");
        when(consultMessageMapper.selectFarmerMessageById(101L, 2L)).thenReturn(replied);

        ConsultMessageBusinessException ex = assertThrows(
                ConsultMessageBusinessException.class,
                () -> service.replyMessage(2L, 101L, new ConsultMessageReplyRequest("再次回复")));

        assertThat(ex.getCode()).isEqualTo(
                ConsultMessageBusinessException.CODE_ALREADY_REPLIED);
        assertThat(ex.getStatus().value()).isEqualTo(409);
        verify(consultMessageMapper, never()).replyMessage(any(), any(), any());
    }

    @Test
    void replyMessageConvertsConcurrentReplyToConflict() {
        ConsultMessageResponse before = response(101L, 4L, 2L);
        when(consultMessageMapper.selectFarmerMessageById(101L, 2L)).thenReturn(before);
        when(consultMessageMapper.replyMessage(101L, 2L, "农户回复")).thenReturn(0);

        ConsultMessageBusinessException ex = assertThrows(
                ConsultMessageBusinessException.class,
                () -> service.replyMessage(2L, 101L, new ConsultMessageReplyRequest("农户回复")));

        assertThat(ex.getCode()).isEqualTo(
                ConsultMessageBusinessException.CODE_ALREADY_REPLIED);
        assertThat(ex.getStatus().value()).isEqualTo(409);
        verify(consultMessageMapper).replyMessage(101L, 2L, "农户回复");
        verify(consultMessageMapper).selectFarmerMessageById(101L, 2L);
    }

    @Test
    void replyMessageRejectsBlankAndOverlongContent() {
        ConsultMessageResponse before = response(101L, 4L, 2L);
        when(consultMessageMapper.selectFarmerMessageById(101L, 2L)).thenReturn(before);
        for (String content : new String[]{"   ", repeat('答', 1001)}) {
            ConsultMessageBusinessException ex = assertThrows(
                    ConsultMessageBusinessException.class,
                    () -> service.replyMessage(2L, 101L,
                            new ConsultMessageReplyRequest(content)));
            assertThat(ex.getCode()).isEqualTo(
                    ConsultMessageBusinessException.CODE_INVALID_CONTENT);
        }
        assertInvalidRequest(() -> service.replyMessage(2L, 101L, null));
        verify(consultMessageMapper, never()).replyMessage(any(), any(), any());
    }

    @Test
    void replyMessageRejectsMissingOrForeignMessage() {
        when(consultMessageMapper.selectFarmerMessageById(101L, 2L)).thenReturn(null);
        ConsultMessageBusinessException ex = assertThrows(
                ConsultMessageBusinessException.class,
                () -> service.replyMessage(2L, 101L, new ConsultMessageReplyRequest("回复")));
        assertThat(ex.getCode()).isEqualTo(
                ConsultMessageBusinessException.CODE_MESSAGE_NOT_FOUND);
        verify(consultMessageMapper, never()).replyMessage(any(), any(), any());
    }

    @Test
    void markMessageReadUpdatesOwnUnreadMessage() {
        ConsultMessageResponse read = response(101L, 4L, 2L);
        read.setIsRead(1);
        when(consultMessageMapper.markMessageRead(101L, 2L)).thenReturn(1);
        when(consultMessageMapper.selectFarmerMessageById(101L, 2L)).thenReturn(read);

        ConsultMessageResponse result = service.markMessageRead(2L, 101L);

        assertThat(result.getIsRead()).isEqualTo(1);
        verify(consultMessageMapper).markMessageRead(101L, 2L);
    }

    @Test
    void markMessageReadIsIdempotentForAlreadyReadOwnMessage() {
        ConsultMessageResponse read = response(101L, 4L, 2L);
        read.setIsRead(1);
        when(consultMessageMapper.markMessageRead(101L, 2L)).thenReturn(0);
        when(consultMessageMapper.selectFarmerMessageById(101L, 2L)).thenReturn(read);

        ConsultMessageResponse result = service.markMessageRead(2L, 101L);

        assertThat(result.getIsRead()).isEqualTo(1);
        verify(consultMessageMapper).selectFarmerMessageById(101L, 2L);
    }

    @Test
    void markMessageReadRejectsMissingOrForeignMessage() {
        when(consultMessageMapper.markMessageRead(101L, 2L)).thenReturn(0);
        when(consultMessageMapper.selectFarmerMessageById(101L, 2L)).thenReturn(null);

        ConsultMessageBusinessException ex = assertThrows(
                ConsultMessageBusinessException.class,
                () -> service.markMessageRead(2L, 101L));

        assertThat(ex.getCode()).isEqualTo(
                ConsultMessageBusinessException.CODE_MESSAGE_NOT_FOUND);
    }

    @Test
    void mutatingMethodsAreTransactionalAndQueriesAreNot() throws Exception {
        assertThat(ConsultMessageServiceImpl.class
                .getMethod("createMessage", Long.class, ConsultMessageCreateRequest.class)
                .getAnnotation(Transactional.class)).isNotNull();
        assertThat(ConsultMessageServiceImpl.class
                .getMethod("replyMessage", Long.class, Long.class,
                        ConsultMessageReplyRequest.class)
                .getAnnotation(Transactional.class)).isNotNull();
        assertThat(ConsultMessageServiceImpl.class
                .getMethod("markMessageRead", Long.class, Long.class)
                .getAnnotation(Transactional.class)).isNotNull();
        assertThat(ConsultMessageServiceImpl.class
                .getMethod("getBuyerMessages", Long.class, int.class, int.class)
                .getAnnotation(Transactional.class)).isNull();
        assertThat(ConsultMessageServiceImpl.class
                .getMethod("getFarmerMessages", Long.class, Integer.class, int.class, int.class)
                .getAnnotation(Transactional.class)).isNull();
    }

    private void assertInvalidRequest(Runnable invocation) {
        ConsultMessageBusinessException ex = assertThrows(
                ConsultMessageBusinessException.class, invocation::run);
        assertThat(ex.getCode()).isEqualTo(
                ConsultMessageBusinessException.CODE_INVALID_REQUEST);
        assertThat(ex.getStatus().value()).isEqualTo(400);
    }

    private SupplyInfoResponse supply(Long id, Long farmerId) {
        SupplyInfoResponse supply = new SupplyInfoResponse();
        supply.setId(id);
        supply.setFarmerId(farmerId);
        supply.setProductName("生态柑橘");
        return supply;
    }

    private ConsultMessageResponse response(Long id, Long senderId, Long receiverId) {
        ConsultMessageResponse response = new ConsultMessageResponse();
        response.setId(id);
        response.setSupplyInfoId(9L);
        response.setSupplyTitle("生态柑橘");
        response.setSenderId(senderId);
        response.setSenderUsername("buyer01");
        response.setSenderName("采购商");
        response.setReceiverId(receiverId);
        response.setReceiverUsername("farmer01");
        response.setReceiverName("农户");
        response.setContent("想长期采购柑橘");
        response.setIsRead(0);
        response.setCreateTime(LocalDateTime.of(2026, 12, 23, 20, 0));
        response.setUpdateTime(LocalDateTime.of(2026, 12, 23, 20, 0));
        return response;
    }

    private static String repeat(char value, int count) {
        StringBuilder builder = new StringBuilder(count);
        for (int i = 0; i < count; i++) {
            builder.append(value);
        }
        return builder.toString();
    }
}
