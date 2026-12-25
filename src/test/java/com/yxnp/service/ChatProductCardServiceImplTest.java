package com.yxnp.service;

import com.yxnp.dto.ChatConversationResponse;
import com.yxnp.dto.ChatMessagePageResponse;
import com.yxnp.dto.ChatMessageResponse;
import com.yxnp.dto.ChatMessageSendRequest;
import com.yxnp.dto.ChatProductCardSendRequest;
import com.yxnp.dto.SupplyInfoResponse;
import com.yxnp.entity.ChatConversation;
import com.yxnp.entity.ChatMessage;
import com.yxnp.entity.SysUser;
import com.yxnp.exception.ChatBusinessException;
import com.yxnp.mapper.ChatMessageMapper;
import com.yxnp.mapper.SupplyInfoMapper;
import com.yxnp.mapper.SysUserMapper;
import com.yxnp.service.impl.ChatMessageServiceImpl;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.transaction.annotation.Transactional;

import java.lang.reflect.Method;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.Collections;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ChatProductCardServiceImplTest {

    private static final Long BUYER_ID = 4L;
    private static final Long FARMER_ID = 2L;
    private static final Long ADMIN_ID = 1L;
    private static final Long OTHER_FARMER_ID = 99L;
    private static final Long CONVERSATION_ID = 31L;
    private static final Long SUPPLY_ID = 15L;
    private static final LocalDateTime TIME = LocalDateTime.of(2026, 12, 25, 18, 30, 0);

    @Mock
    private ChatConversationService chatConversationService;

    @Mock
    private ChatMessageMapper chatMessageMapper;

    @Mock
    private SysUserMapper sysUserMapper;

    @Mock
    private SupplyInfoMapper supplyInfoMapper;

    private ChatMessageServiceImpl service;

    @BeforeEach
    void setUp() {
        service = new ChatMessageServiceImpl(
                chatConversationService, chatMessageMapper, sysUserMapper, supplyInfoMapper);
    }

    @Test
    void buyerSendProductCardUsesServerTypeSnapshotSenderAndUpdatesConversationTime() {
        when(sysUserMapper.selectCurrentUserById(BUYER_ID)).thenReturn(user(BUYER_ID, 2));
        when(chatConversationService.getAccessibleConversation(BUYER_ID, CONVERSATION_ID))
                .thenReturn(normalConversation());
        arrangeSuccessfulSend(supply(FARMER_ID));

        ChatMessageResponse result = service.sendProductCard(
                BUYER_ID, CONVERSATION_ID, new ChatProductCardSendRequest(SUPPLY_ID));

        ArgumentCaptor<ChatMessage> captor = ArgumentCaptor.forClass(ChatMessage.class);
        verify(chatMessageMapper).insertProductCardMessage(captor.capture());
        ChatMessage inserted = captor.getValue();
        assertThat(inserted.getConversationId()).isEqualTo(CONVERSATION_ID);
        assertThat(inserted.getSenderId()).isEqualTo(BUYER_ID);
        assertThat(inserted.getSenderRole()).isEqualTo(2);
        assertThat(inserted.getMessageType()).isEqualTo("PRODUCT_CARD");
        assertThat(inserted.getContent()).isNull();
        assertThat(inserted.getSupplyInfoId()).isEqualTo(SUPPLY_ID);
        assertThat(inserted.getSupplyName()).isEqualTo("高山土豆");
        assertThat(inserted.getSupplyPrice()).isEqualByComparingTo("4.50");
        assertThat(inserted.getSupplyImageUrl()).isEqualTo("/uploads/supply/test.jpg");
        assertThat(inserted.getSupplyUnit()).isEqualTo("斤");
        assertThat(inserted.getSupplyOrigin()).isEqualTo("云南昭通");
        assertThat(inserted.getSupplyCategoryName()).isEqualTo("蔬菜");
        assertThat(inserted.getSupplyDescription()).isEqualTo("农户当日采收");

        assertThat(result.getId()).isEqualTo(88L);
        assertThat(result.getMessageType()).isEqualTo("PRODUCT_CARD");
        assertThat(result.getContent()).isNull();
        assertThat(result.getSupplyName()).isEqualTo("高山土豆");
        assertThat(result.getSupplyPrice()).isEqualByComparingTo("4.50");
        assertThat(result.isMine()).isTrue();
        verify(chatMessageMapper).updateConversationLastMessage(CONVERSATION_ID, TIME);
        verify(chatMessageMapper, never()).insertTextMessage(any(ChatMessage.class));
    }

    @Test
    void farmerCanSendCardAndSenderRoleComesFromActiveDatabaseUser() {
        when(sysUserMapper.selectCurrentUserById(FARMER_ID)).thenReturn(user(FARMER_ID, 1));
        when(chatConversationService.getAccessibleConversation(FARMER_ID, CONVERSATION_ID))
                .thenReturn(normalConversation());
        arrangeSuccessfulSend(supply(FARMER_ID));

        ChatMessageResponse result = service.sendProductCard(
                FARMER_ID, CONVERSATION_ID, new ChatProductCardSendRequest(SUPPLY_ID));

        assertThat(result.getSenderId()).isEqualTo(FARMER_ID);
        assertThat(result.getSenderRole()).isEqualTo(1);
        verify(chatMessageMapper).insertProductCardMessage(any(ChatMessage.class));
        verify(chatMessageMapper).updateConversationLastMessage(CONVERSATION_ID, TIME);
    }

    @Test
    void invalidMissingOrNonPositiveSupplyIdIsRejectedBeforeSupplyQuery() {
        when(sysUserMapper.selectCurrentUserById(BUYER_ID)).thenReturn(user(BUYER_ID, 2));
        when(chatConversationService.getAccessibleConversation(BUYER_ID, CONVERSATION_ID))
                .thenReturn(normalConversation());

        assertThatThrownBy(() -> service.sendProductCard(BUYER_ID, CONVERSATION_ID, null))
                .isInstanceOfSatisfying(ChatBusinessException.class, error -> {
                    assertThat(error.getStatus().value()).isEqualTo(400);
                    assertThat(error.getCode()).isEqualTo("INVALID_REQUEST");
                    assertThat(error.getMessage()).isEqualTo("商品卡片请求不能为空");
                });
        for (Long invalidId : Arrays.asList(null, 0L, -3L)) {
            assertThatThrownBy(() -> service.sendProductCard(
                    BUYER_ID, CONVERSATION_ID, new ChatProductCardSendRequest(invalidId)))
                    .isInstanceOfSatisfying(ChatBusinessException.class, error -> {
                        assertThat(error.getStatus().value()).isEqualTo(400);
                        assertThat(error.getCode()).isEqualTo("INVALID_REQUEST");
                        assertThat(error.getMessage()).isEqualTo("供应信息ID必须为正整数");
                    });
        }

        verifyNoInteractions(supplyInfoMapper);
        verifyNoInteractions(chatMessageMapper);
    }

    @Test
    void nonexistentOrInvisibleSupplyIsRejectedByExistingBuyerVisibilityQuery() {
        when(sysUserMapper.selectCurrentUserById(BUYER_ID)).thenReturn(user(BUYER_ID, 2));
        when(chatConversationService.getAccessibleConversation(BUYER_ID, CONVERSATION_ID))
                .thenReturn(normalConversation());
        when(supplyInfoMapper.selectBuyerSupplyById(SUPPLY_ID)).thenReturn(null);

        assertThatThrownBy(() -> service.sendProductCard(
                BUYER_ID, CONVERSATION_ID, new ChatProductCardSendRequest(SUPPLY_ID)))
                .isInstanceOfSatisfying(ChatBusinessException.class, error -> {
                    assertThat(error.getStatus().value()).isEqualTo(404);
                    assertThat(error.getCode()).isEqualTo("CHAT_SUPPLY_NOT_AVAILABLE");
                    assertThat(error.getMessage()).isEqualTo("商品不存在或暂不可发送");
                });

        verifyNoInteractions(chatMessageMapper);
    }

    @Test
    void supplyOwnedByAnotherFarmerCannotBeSentIntoTheConversation() {
        when(sysUserMapper.selectCurrentUserById(BUYER_ID)).thenReturn(user(BUYER_ID, 2));
        when(chatConversationService.getAccessibleConversation(BUYER_ID, CONVERSATION_ID))
                .thenReturn(normalConversation());
        SupplyInfoResponse otherFarmersSupply = supply(OTHER_FARMER_ID);
        when(supplyInfoMapper.selectBuyerSupplyById(SUPPLY_ID)).thenReturn(otherFarmersSupply);

        assertThatThrownBy(() -> service.sendProductCard(
                BUYER_ID, CONVERSATION_ID, new ChatProductCardSendRequest(SUPPLY_ID)))
                .isInstanceOfSatisfying(ChatBusinessException.class, error -> {
                    assertThat(error.getStatus().value()).isEqualTo(404);
                    assertThat(error.getCode()).isEqualTo("CHAT_SUPPLY_NOT_AVAILABLE");
                });

        verifyNoInteractions(chatMessageMapper);
    }

    @Test
    void forbiddenConversationStopsCardSendBeforeReadingSupplyOrWritingMessage() {
        when(sysUserMapper.selectCurrentUserById(BUYER_ID)).thenReturn(user(BUYER_ID, 2));
        when(chatConversationService.getAccessibleConversation(BUYER_ID, CONVERSATION_ID))
                .thenThrow(ChatBusinessException.conversationForbidden());

        assertThatThrownBy(() -> service.sendProductCard(
                BUYER_ID, CONVERSATION_ID, new ChatProductCardSendRequest(SUPPLY_ID)))
                .isInstanceOfSatisfying(ChatBusinessException.class, error -> {
                    assertThat(error.getStatus().value()).isEqualTo(403);
                    assertThat(error.getCode()).isEqualTo("CHAT_CONVERSATION_FORBIDDEN");
                });

        verifyNoInteractions(supplyInfoMapper);
        verifyNoInteractions(chatMessageMapper);
    }

    @Test
    void adminCannotSendCardIntoSupportConversation() {
        when(sysUserMapper.selectCurrentUserById(ADMIN_ID)).thenReturn(user(ADMIN_ID, 3));

        assertThatThrownBy(() -> service.sendProductCard(
                ADMIN_ID, CONVERSATION_ID, new ChatProductCardSendRequest(SUPPLY_ID)))
                .isInstanceOfSatisfying(ChatBusinessException.class, error -> {
                    assertThat(error.getStatus().value()).isEqualTo(403);
                    assertThat(error.getCode()).isEqualTo("CHAT_ROLE_NOT_ALLOWED");
                    assertThat(error.getMessage()).isEqualTo("仅农户和采购商可以发送商品卡片");
                });

        verifyNoInteractions(chatConversationService);
        verifyNoInteractions(supplyInfoMapper);
        verifyNoInteractions(chatMessageMapper);
    }

    @Test
    void normalUserCannotSendCardIntoSupportConversation() {
        when(sysUserMapper.selectCurrentUserById(BUYER_ID)).thenReturn(user(BUYER_ID, 2));
        when(chatConversationService.getAccessibleConversation(BUYER_ID, CONVERSATION_ID))
                .thenReturn(supportConversation());

        assertThatThrownBy(() -> service.sendProductCard(
                BUYER_ID, CONVERSATION_ID, new ChatProductCardSendRequest(SUPPLY_ID)))
                .isInstanceOfSatisfying(ChatBusinessException.class, error -> {
                    assertThat(error.getStatus().value()).isEqualTo(403);
                    assertThat(error.getCode()).isEqualTo("CHAT_ROLE_NOT_ALLOWED");
                    assertThat(error.getMessage()).isEqualTo("仅普通聊天会话可以发送商品卡片");
                });

        verifyNoInteractions(supplyInfoMapper);
        verifyNoInteractions(chatMessageMapper);
    }

    @Test
    void historyReturnsStoredSnapshotWithoutRequeryingSupplyOrInsertingAgain() {
        when(sysUserMapper.selectCurrentUserById(BUYER_ID)).thenReturn(user(BUYER_ID, 2));
        when(chatConversationService.getAccessibleConversation(BUYER_ID, CONVERSATION_ID))
                .thenReturn(normalConversation());
        when(chatMessageMapper.countMessagesByConversation(CONVERSATION_ID)).thenReturn(1L);
        ChatMessage stored = storedCardMessage();
        when(chatMessageMapper.selectMessagesByConversation(CONVERSATION_ID, 0L, 20))
                .thenReturn(Collections.singletonList(stored));

        ChatMessagePageResponse page = service.getConversationMessages(
                BUYER_ID, CONVERSATION_ID, 1, 20);

        assertThat(page.getTotal()).isEqualTo(1L);
        ChatMessageResponse item = page.getRecords().get(0);
        assertThat(item.getMessageType()).isEqualTo("PRODUCT_CARD");
        assertThat(item.getSupplyInfoId()).isEqualTo(SUPPLY_ID);
        assertThat(item.getSupplyName()).isEqualTo("历史名称");
        assertThat(item.getSupplyPrice()).isEqualByComparingTo("3.20");
        assertThat(item.getSupplyImageUrl()).isEqualTo("/uploads/supply/history.jpg");
        assertThat(item.getSupplyUnit()).isEqualTo("斤");
        assertThat(item.getSupplyOrigin()).isEqualTo("历史产地");
        assertThat(item.getSupplyCategoryName()).isEqualTo("根茎类");
        assertThat(item.getSupplyDescription()).isEqualTo("历史商品详情");
        assertThat(item.isMine()).isTrue();
        verifyNoInteractions(supplyInfoMapper);
        verify(chatMessageMapper, never()).insertProductCardMessage(any(ChatMessage.class));
    }

    @Test
    void laterSupplyChangesDoNotAlterTheStoredSnapshot() {
        when(sysUserMapper.selectCurrentUserById(BUYER_ID)).thenReturn(user(BUYER_ID, 2));
        when(chatConversationService.getAccessibleConversation(BUYER_ID, CONVERSATION_ID))
                .thenReturn(normalConversation());
        SupplyInfoResponse original = supply(FARMER_ID);
        arrangeSuccessfulSend(original);

        service.sendProductCard(BUYER_ID, CONVERSATION_ID, new ChatProductCardSendRequest(SUPPLY_ID));
        ArgumentCaptor<ChatMessage> captor = ArgumentCaptor.forClass(ChatMessage.class);
        verify(chatMessageMapper).insertProductCardMessage(captor.capture());
        original.setProductName("改名后的商品");
        original.setPrice(new BigDecimal("99.99"));
        original.setImageUrl("/uploads/supply/new.jpg");

        assertThat(captor.getValue().getSupplyName()).isEqualTo("高山土豆");
        assertThat(captor.getValue().getSupplyPrice()).isEqualByComparingTo("4.50");
        assertThat(captor.getValue().getSupplyImageUrl()).isEqualTo("/uploads/supply/test.jpg");
    }

    @Test
    void textMessagePathRemainsUnchangedAndDoesNotQuerySupply() {
        when(sysUserMapper.selectCurrentUserById(BUYER_ID)).thenReturn(user(BUYER_ID, 2));
        when(chatConversationService.getAccessibleConversation(BUYER_ID, CONVERSATION_ID))
                .thenReturn(normalConversation());
        when(chatMessageMapper.insertTextMessage(any(ChatMessage.class))).thenAnswer(invocation -> {
            ChatMessage message = invocation.getArgument(0);
            message.setId(91L);
            message.setCreateTime(TIME);
            return 1;
        });
        ChatMessage saved = new ChatMessage();
        saved.setId(91L);
        saved.setConversationId(CONVERSATION_ID);
        saved.setSenderId(BUYER_ID);
        saved.setSenderRole(2);
        saved.setMessageType("TEXT");
        saved.setContent("普通消息仍可用");
        saved.setCreateTime(TIME);
        when(chatMessageMapper.selectMessageById(91L)).thenReturn(saved);
        when(chatMessageMapper.updateConversationLastMessage(CONVERSATION_ID, TIME)).thenReturn(1);
        ChatMessageSendRequest request = new ChatMessageSendRequest();
        request.setContent("普通消息仍可用");

        ChatMessageResponse result = service.sendTextMessage(BUYER_ID, CONVERSATION_ID, request);

        assertThat(result.getMessageType()).isEqualTo("TEXT");
        assertThat(result.getContent()).isEqualTo("普通消息仍可用");
        verifyNoInteractions(supplyInfoMapper);
        verify(chatMessageMapper, never()).insertProductCardMessage(any(ChatMessage.class));
    }

    @Test
    void failedCardInsertNeverUpdatesConversationTime() {
        when(sysUserMapper.selectCurrentUserById(BUYER_ID)).thenReturn(user(BUYER_ID, 2));
        when(chatConversationService.getAccessibleConversation(BUYER_ID, CONVERSATION_ID))
                .thenReturn(normalConversation());
        when(supplyInfoMapper.selectBuyerSupplyById(SUPPLY_ID)).thenReturn(supply(FARMER_ID));
        when(chatMessageMapper.insertProductCardMessage(any(ChatMessage.class))).thenReturn(0);

        assertThatThrownBy(() -> service.sendProductCard(
                BUYER_ID, CONVERSATION_ID, new ChatProductCardSendRequest(SUPPLY_ID)))
                .isInstanceOf(IllegalStateException.class)
                .hasMessage("商品卡片消息新增失败");

        verify(chatMessageMapper, never()).updateConversationLastMessage(anyLong(), any());
    }

    @Test
    void failedConversationTimeUpdateThrowsAndIsCoveredByWritableTransaction()
            throws Exception {
        when(sysUserMapper.selectCurrentUserById(BUYER_ID)).thenReturn(user(BUYER_ID, 2));
        when(chatConversationService.getAccessibleConversation(BUYER_ID, CONVERSATION_ID))
                .thenReturn(normalConversation());
        arrangeSuccessfulSend(supply(FARMER_ID));
        when(chatMessageMapper.updateConversationLastMessage(CONVERSATION_ID, TIME)).thenReturn(0);

        assertThatThrownBy(() -> service.sendProductCard(
                BUYER_ID, CONVERSATION_ID, new ChatProductCardSendRequest(SUPPLY_ID)))
                .isInstanceOf(IllegalStateException.class)
                .hasMessage("会话最新消息时间更新失败");

        Method method = ChatMessageServiceImpl.class.getMethod(
                "sendProductCard", Long.class, Long.class, ChatProductCardSendRequest.class);
        Transactional transaction = method.getAnnotation(Transactional.class);
        assertThat(transaction).isNotNull();
        assertThat(transaction.readOnly()).isFalse();
    }

    private void arrangeSuccessfulSend(SupplyInfoResponse supply) {
        when(supplyInfoMapper.selectBuyerSupplyById(SUPPLY_ID)).thenReturn(supply);
        final ChatMessage[] savedMessage = new ChatMessage[1];
        when(chatMessageMapper.insertProductCardMessage(any(ChatMessage.class)))
                .thenAnswer(invocation -> {
                    ChatMessage message = invocation.getArgument(0);
                    message.setId(88L);
                    message.setCreateTime(TIME);
                    savedMessage[0] = message;
                    return 1;
                });
        when(chatMessageMapper.selectMessageById(88L))
                .thenAnswer(invocation -> savedMessage[0]);
        when(chatMessageMapper.updateConversationLastMessage(CONVERSATION_ID, TIME)).thenReturn(1);
    }

    private SupplyInfoResponse supply(Long farmerId) {
        SupplyInfoResponse supply = new SupplyInfoResponse();
        supply.setId(SUPPLY_ID);
        supply.setFarmerId(farmerId);
        supply.setCategoryId(3L);
        supply.setCategoryName("蔬菜");
        supply.setProductName("高山土豆");
        supply.setDescription("农户当日采收");
        supply.setPrice(new BigDecimal("4.50"));
        supply.setStock(new BigDecimal("100.00"));
        supply.setUnit("斤");
        supply.setOrigin("云南昭通");
        supply.setImageUrl("/uploads/supply/test.jpg");
        supply.setAuditStatus(1);
        supply.setShelfStatus(1);
        return supply;
    }

    private ChatConversationResponse normalConversation() {
        return new ChatConversationResponse(
                CONVERSATION_ID, ChatConversation.TYPE_NORMAL, "普通会话",
                FARMER_ID, BUYER_ID, null, null, null, null);
    }

    private ChatConversationResponse supportConversation() {
        return new ChatConversationResponse(
                CONVERSATION_ID, ChatConversation.TYPE_SUPPORT, "平台客服",
                null, null, BUYER_ID, null, null, null);
    }

    private ChatMessage storedCardMessage() {
        ChatMessage message = new ChatMessage();
        message.setId(88L);
        message.setConversationId(CONVERSATION_ID);
        message.setSenderId(BUYER_ID);
        message.setSenderRole(2);
        message.setMessageType("PRODUCT_CARD");
        message.setContent(null);
        message.setSupplyInfoId(SUPPLY_ID);
        message.setSupplyName("历史名称");
        message.setSupplyImageUrl("/uploads/supply/history.jpg");
        message.setSupplyPrice(new BigDecimal("3.20"));
        message.setSupplyUnit("斤");
        message.setSupplyOrigin("历史产地");
        message.setSupplyCategoryName("根茎类");
        message.setSupplyDescription("历史商品详情");
        message.setCreateTime(TIME);
        return message;
    }

    private SysUser user(Long id, int role) {
        SysUser user = new SysUser();
        user.setId(id);
        user.setUsername("user" + id);
        user.setRealName("用户" + id);
        user.setRole(role);
        user.setStatus(1);
        return user;
    }
}
