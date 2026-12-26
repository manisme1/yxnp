package com.yxnp.service;

import com.yxnp.dto.ChatConversationPageResponse;
import com.yxnp.dto.ChatConversationSummaryResponse;
import com.yxnp.dto.ChatMessagePageResponse;
import com.yxnp.dto.ChatMessageResponse;
import com.yxnp.dto.ChatMessageSendRequest;
import com.yxnp.dto.ChatProductCardSendRequest;
import com.yxnp.dto.ChatReadStateResponse;
import com.yxnp.dto.ChatReadUpdateRequest;
import com.yxnp.dto.ChatUnreadCountResponse;
import com.yxnp.entity.ChatConversationMember;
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
import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.Collections;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ChatMessageServiceImplTest {

    private static final Long BUYER_ID = 4L;
    private static final Long FARMER_ID = 2L;
    private static final Long ADMIN_ID = 1L;
    private static final Long CONVERSATION_ID = 31L;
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
    void sendTextMessageUsesSessionSenderServerTypeAndReturnsSavedMessage() {
        when(sysUserMapper.selectCurrentUserById(BUYER_ID)).thenReturn(user(BUYER_ID, 2));
        when(chatMessageMapper.insertTextMessage(any(ChatMessage.class))).thenAnswer(invocation -> {
            ChatMessage message = invocation.getArgument(0);
            message.setId(88L);
            return 1;
        });
        ChatMessage saved = message(88L, CONVERSATION_ID, BUYER_ID, 2, "TEXT", "你好\n在吗");
        saved.setCreateTime(TIME);
        when(chatMessageMapper.selectMessageById(88L)).thenReturn(saved);
        when(chatMessageMapper.updateConversationLastMessage(CONVERSATION_ID, TIME)).thenReturn(1);
        ChatMessageSendRequest request = new ChatMessageSendRequest();
        request.setContent("  你好\n在吗  ");

        ChatMessageResponse result =
                service.sendTextMessage(BUYER_ID, CONVERSATION_ID, request);

        assertThat(result.getId()).isEqualTo(88L);
        assertThat(result.getConversationId()).isEqualTo(CONVERSATION_ID);
        assertThat(result.getSenderId()).isEqualTo(BUYER_ID);
        assertThat(result.getSenderRole()).isEqualTo(2);
        assertThat(result.getMessageType()).isEqualTo("TEXT");
        assertThat(result.getContent()).isEqualTo("你好\n在吗");
        assertThat(result.isMine()).isTrue();
        assertThat(result.getSupplyInfoId()).isNull();
        assertThat(result.getSupplyName()).isNull();

        ArgumentCaptor<ChatMessage> inserted = ArgumentCaptor.forClass(ChatMessage.class);
        verify(chatMessageMapper).insertTextMessage(inserted.capture());
        assertThat(inserted.getValue().getSenderId()).isEqualTo(BUYER_ID);
        assertThat(inserted.getValue().getSenderRole()).isEqualTo(2);
        assertThat(inserted.getValue().getMessageType()).isEqualTo("TEXT");
        assertThat(inserted.getValue().getSupplyInfoId()).isNull();
        verify(chatConversationService).getAccessibleConversation(BUYER_ID, CONVERSATION_ID);
        verify(chatMessageMapper).updateConversationLastMessage(CONVERSATION_ID, TIME);
    }

    @Test
    void sameConversationAllowsMultipleConsecutiveTextMessages() {
        when(sysUserMapper.selectCurrentUserById(BUYER_ID)).thenReturn(user(BUYER_ID, 2));
        Long[] nextId = {90L};
        when(chatMessageMapper.insertTextMessage(any(ChatMessage.class))).thenAnswer(invocation -> {
            ChatMessage message = invocation.getArgument(0);
            message.setId(nextId[0]++);
            return 1;
        });
        when(chatMessageMapper.selectMessageById(anyLong())).thenAnswer(invocation -> {
            Long id = invocation.getArgument(0);
            return message(id, CONVERSATION_ID, BUYER_ID, 2, "TEXT", id == 90L ? "第一条" : "第二条");
        });
        when(chatMessageMapper.updateConversationLastMessage(anyLong(), any())).thenReturn(1);

        ChatMessageResponse first =
                service.sendTextMessage(BUYER_ID, CONVERSATION_ID, request("第一条"));
        ChatMessageResponse second =
                service.sendTextMessage(BUYER_ID, CONVERSATION_ID, request("第二条"));

        assertThat(first.getContent()).isEqualTo("第一条");
        assertThat(second.getContent()).isEqualTo("第二条");
        verify(chatMessageMapper, times(2)).insertTextMessage(any(ChatMessage.class));
        verify(chatMessageMapper, times(2)).updateConversationLastMessage(anyLong(), any());
    }

    @Test
    void forbiddenConversationStopsSendAndHistoryBeforeMessageQueries() {
        when(sysUserMapper.selectCurrentUserById(BUYER_ID)).thenReturn(user(BUYER_ID, 2));
        when(chatConversationService.getAccessibleConversation(BUYER_ID, CONVERSATION_ID))
                .thenThrow(ChatBusinessException.conversationForbidden());

        assertThatThrownBy(() -> service.sendTextMessage(
                BUYER_ID, CONVERSATION_ID, request("越权消息")))
                .isInstanceOfSatisfying(ChatBusinessException.class, error -> {
                    assertThat(error.getStatus().value()).isEqualTo(403);
                    assertThat(error.getCode()).isEqualTo(ChatBusinessException.CODE_CONVERSATION_FORBIDDEN);
                });
        assertThatThrownBy(() -> service.getConversationMessages(
                BUYER_ID, CONVERSATION_ID, 1, 20))
                .isInstanceOfSatisfying(ChatBusinessException.class, error ->
                        assertThat(error.getCode())
                                .isEqualTo(ChatBusinessException.CODE_CONVERSATION_FORBIDDEN));

        verifyNoInteractions(chatMessageMapper);
    }

    @Test
    void sendTextMessageRejectsBlankOverlongAndMissingRequestWithoutInsert() {
        when(sysUserMapper.selectCurrentUserById(BUYER_ID)).thenReturn(user(BUYER_ID, 2));

        assertInvalidRequest(() -> service.sendTextMessage(
                BUYER_ID, CONVERSATION_ID, request(" \n\t ")), "消息内容不能为空");
        assertInvalidRequest(() -> service.sendTextMessage(
                BUYER_ID, CONVERSATION_ID, request(repeat('a', 1001))),
                "消息内容长度不能超过1000个字符");
        assertInvalidRequest(() -> service.sendTextMessage(
                BUYER_ID, CONVERSATION_ID, null), "聊天消息请求不能为空");

        verifyNoInteractions(chatMessageMapper);
    }

    @Test
    void sendTextMessageStopsWhenMessageInsertOrConversationUpdateFails() {
        when(sysUserMapper.selectCurrentUserById(BUYER_ID)).thenReturn(user(BUYER_ID, 2));
        when(chatMessageMapper.insertTextMessage(any(ChatMessage.class))).thenReturn(0);

        assertThatThrownBy(() -> service.sendTextMessage(
                BUYER_ID, CONVERSATION_ID, request("正常内容")))
                .isInstanceOf(IllegalStateException.class)
                .hasMessage("聊天消息新增失败");
        verify(chatMessageMapper, never()).selectMessageById(anyLong());

        when(chatMessageMapper.insertTextMessage(any(ChatMessage.class))).thenAnswer(invocation -> {
            ChatMessage message = invocation.getArgument(0);
            message.setId(89L);
            return 1;
        });
        when(chatMessageMapper.selectMessageById(89L))
                .thenReturn(message(89L, CONVERSATION_ID, BUYER_ID, 2, "TEXT", "正常内容"));
        when(chatMessageMapper.updateConversationLastMessage(CONVERSATION_ID, TIME)).thenReturn(0);

        assertThatThrownBy(() -> service.sendTextMessage(
                BUYER_ID, CONVERSATION_ID, request("正常内容")))
                .isInstanceOf(IllegalStateException.class)
                .hasMessage("会话最新消息时间更新失败");
    }

    @Test
    void getConversationMessagesUsesDescendingPageAndMineFlag() {
        when(sysUserMapper.selectCurrentUserById(BUYER_ID)).thenReturn(user(BUYER_ID, 2));
        when(chatMessageMapper.countMessagesByConversation(CONVERSATION_ID)).thenReturn(5L);
        ChatMessage first = message(5L, CONVERSATION_ID, FARMER_ID, 1, "TEXT", "第二条");
        ChatMessage second = message(4L, CONVERSATION_ID, BUYER_ID, 2, "TEXT", "第一条");
        when(chatMessageMapper.selectMessagesByConversation(CONVERSATION_ID, 2L, 2))
                .thenReturn(Arrays.asList(first, second));

        ChatMessagePageResponse result = service.getConversationMessages(
                BUYER_ID, CONVERSATION_ID, 2, 2);

        assertThat(result.getTotal()).isEqualTo(5L);
        assertThat(result.getPage()).isEqualTo(2);
        assertThat(result.getPageSize()).isEqualTo(2);
        assertThat(result.getTotalPages()).isEqualTo(3);
        assertThat(result.getRecords()).extracting(ChatMessageResponse::getId)
                .containsExactly(5L, 4L);
        assertThat(result.getRecords().get(0).isMine()).isFalse();
        assertThat(result.getRecords().get(1).isMine()).isTrue();
        verify(chatMessageMapper).selectMessagesByConversation(CONVERSATION_ID, 2L, 2);
        verify(chatConversationService).getAccessibleConversation(BUYER_ID, CONVERSATION_ID);
    }

    @Test
    void messageHistoryRejectsBadPaginationAndSkipsEmptyPages() {
        when(sysUserMapper.selectCurrentUserById(BUYER_ID)).thenReturn(user(BUYER_ID, 2));
        assertInvalidRequest(() -> service.getConversationMessages(
                BUYER_ID, CONVERSATION_ID, 0, 20), "页码必须大于等于1");
        assertInvalidRequest(() -> service.getConversationMessages(
                BUYER_ID, CONVERSATION_ID, 1, 101), "每页数量必须在1到100之间");

        when(chatMessageMapper.countMessagesByConversation(CONVERSATION_ID)).thenReturn(3L);
        ChatMessagePageResponse result = service.getConversationMessages(
                BUYER_ID, CONVERSATION_ID, 3, 2);
        assertThat(result.getRecords()).isEmpty();
        assertThat(result.getTotal()).isEqualTo(3L);
        assertThat(result.getTotalPages()).isEqualTo(2);
        verify(chatMessageMapper, never()).selectMessagesByConversation(
                anyLong(), anyLong(), anyInt());
    }

    @Test
    void normalUserConversationListQueriesOwnRowsAndHidesConcreteAdminIdentity() {
        when(sysUserMapper.selectCurrentUserById(BUYER_ID)).thenReturn(user(BUYER_ID, 2));
        when(chatMessageMapper.countUserConversations(BUYER_ID, Boolean.TRUE)).thenReturn(2L);
        ChatConversationSummaryResponse normal = summary(
                31L, 1, "farmer01", "李农户", "a\nb", 0L);
        normal.setPeerUserId(FARMER_ID);
        ChatConversationSummaryResponse support = summary(
                32L, 2, "admin01", "管理员", "客服回复", 1L);
        support.setPeerUserId(ADMIN_ID);
        when(chatMessageMapper.selectUserConversationSummaries(
                BUYER_ID, Boolean.TRUE, 0L, 20)).thenReturn(Arrays.asList(normal, support));

        ChatConversationPageResponse result =
                service.getCurrentUserConversations(BUYER_ID, Boolean.TRUE, 1, 20);

        assertThat(result.getTotal()).isEqualTo(2L);
        assertThat(result.getTotalPages()).isEqualTo(1);
        assertThat(result.getRecords().get(0).getConversationTypeName()).isEqualTo("普通会话");
        assertThat(result.getRecords().get(0).getLatestMessageSummary()).isEqualTo("a b");
        assertThat(result.getRecords().get(0).isUnread()).isFalse();
        assertThat(result.getRecords().get(1).getConversationTypeName()).isEqualTo("平台客服");
        assertThat(result.getRecords().get(1).getPeerUserId()).isNull();
        assertThat(result.getRecords().get(1).getPeerUsername()).isNull();
        assertThat(result.getRecords().get(1).getPeerDisplayName()).isEqualTo("平台客服");
        assertThat(result.getRecords().get(1).isUnread()).isTrue();
        verify(chatMessageMapper, never()).countAdminSupportConversations(any());
        verify(chatMessageMapper, never()).selectAdminSupportConversationSummaries(
                any(), anyLong(), anyInt());
    }

    @Test
    void adminConversationListUsesSharedSupportRowsAndShowsCustomerIdentity() {
        when(sysUserMapper.selectCurrentUserById(ADMIN_ID)).thenReturn(user(ADMIN_ID, 3));
        when(chatMessageMapper.countAdminSupportConversations(null)).thenReturn(1L);
        ChatConversationSummaryResponse support = summary(
                32L, 2, "buyer01", "王采购", "有货吗", 1L);
        support.setPeerUserId(BUYER_ID);
        when(chatMessageMapper.selectAdminSupportConversationSummaries(null, 0L, 20))
                .thenReturn(Collections.singletonList(support));

        ChatConversationPageResponse result =
                service.getCurrentUserConversations(ADMIN_ID, null, 1, 20);

        assertThat(result.getTotal()).isEqualTo(1L);
        assertThat(result.getRecords().get(0).getPeerUserId()).isEqualTo(BUYER_ID);
        assertThat(result.getRecords().get(0).getPeerUsername()).isEqualTo("buyer01");
        assertThat(result.getRecords().get(0).getPeerDisplayName()).isEqualTo("王采购");
        assertThat(result.getRecords().get(0).getConversationTypeName()).isEqualTo("平台客服");
        verify(chatMessageMapper).countAdminSupportConversations(null);
        verify(chatMessageMapper, never()).countUserConversations(anyLong(), any());
    }

    @Test
    void conversationListRejectsUnsupportedRoleWithoutQuery() {
        when(sysUserMapper.selectCurrentUserById(9L)).thenReturn(user(9L, 9));

        assertThatThrownBy(() -> service.getCurrentUserConversations(9L, null, 1, 20))
                .isInstanceOfSatisfying(ChatBusinessException.class, error ->
                        assertThat(error.getCode()).isEqualTo("CHAT_ROLE_NOT_ALLOWED"));
        verifyNoInteractions(chatMessageMapper);
    }

    @Test
    void markReadAdvancesOnlyForwardAndReturnsUnreadCount() {
        when(sysUserMapper.selectCurrentUserById(BUYER_ID)).thenReturn(user(BUYER_ID, 2));
        ChatMessage message = message(88L, CONVERSATION_ID, FARMER_ID, 1, "TEXT", "新消息");
        when(chatMessageMapper.selectMessageById(88L)).thenReturn(message);
        ChatConversationMember before = member(5L, null);
        ChatConversationMember after = member(5L, 88L);
        after.setLastReadTime(TIME);
        when(chatMessageMapper.selectUserConversationMember(CONVERSATION_ID, BUYER_ID))
                .thenReturn(before);
        when(chatMessageMapper.advanceLastReadMessage(5L, 88L)).thenReturn(1);
        when(chatMessageMapper.selectConversationMemberById(5L)).thenReturn(after);
        when(chatMessageMapper.countUnreadForUser(CONVERSATION_ID, BUYER_ID, 88L)).thenReturn(0L);

        ChatReadStateResponse result = service.markConversationRead(
                BUYER_ID, CONVERSATION_ID, read(88L));

        assertThat(result.getConversationId()).isEqualTo(CONVERSATION_ID);
        assertThat(result.getLastReadMessageId()).isEqualTo(88L);
        assertThat(result.getLastReadTime()).isEqualTo(TIME);
        assertThat(result.getUnreadCount()).isZero();
        assertThat(result.isUnread()).isFalse();
        verify(chatMessageMapper).advanceLastReadMessage(5L, 88L);
    }

    @Test
    void markReadNeverMovesLastReadIdBackwards() {
        when(sysUserMapper.selectCurrentUserById(BUYER_ID)).thenReturn(user(BUYER_ID, 2));
        when(chatMessageMapper.selectMessageById(80L))
                .thenReturn(message(80L, CONVERSATION_ID, FARMER_ID, 1, "TEXT", "旧消息"));
        ChatConversationMember alreadyRead = member(5L, 88L);
        when(chatMessageMapper.selectUserConversationMember(CONVERSATION_ID, BUYER_ID))
                .thenReturn(alreadyRead);
        when(chatMessageMapper.countUnreadForUser(CONVERSATION_ID, BUYER_ID, 88L)).thenReturn(2L);

        ChatReadStateResponse result = service.markConversationRead(
                BUYER_ID, CONVERSATION_ID, read(80L));

        assertThat(result.getLastReadMessageId()).isEqualTo(88L);
        assertThat(result.getUnreadCount()).isEqualTo(2L);
        verify(chatMessageMapper, never()).advanceLastReadMessage(anyLong(), anyLong());
    }

    @Test
    void markReadRejectsMessageFromAnotherConversation() {
        when(sysUserMapper.selectCurrentUserById(BUYER_ID)).thenReturn(user(BUYER_ID, 2));
        when(chatMessageMapper.selectMessageById(88L))
                .thenReturn(message(88L, 99L, FARMER_ID, 1, "TEXT", "别的会话"));

        assertInvalidRequest(() -> service.markConversationRead(
                BUYER_ID, CONVERSATION_ID, read(88L)), "已读消息不属于当前会话");

        verify(chatMessageMapper, never()).selectUserConversationMember(anyLong(), anyLong());
        verify(chatMessageMapper, never()).advanceLastReadMessage(anyLong(), anyLong());
    }

    @Test
    void adminReadUsesOneSharedSupportMemberAndDoesNotCountAdminMessages() {
        when(sysUserMapper.selectCurrentUserById(ADMIN_ID)).thenReturn(user(ADMIN_ID, 3));
        when(chatMessageMapper.selectMessageById(90L))
                .thenReturn(message(90L, CONVERSATION_ID, ADMIN_ID, 3, "TEXT", "管理员回复"));
        ChatConversationMember before = member(7L, 89L);
        ChatConversationMember after = member(7L, 90L);
        when(chatMessageMapper.selectAdminSupportMember(CONVERSATION_ID)).thenReturn(before);
        when(chatMessageMapper.advanceLastReadMessage(7L, 90L)).thenReturn(1);
        when(chatMessageMapper.selectConversationMemberById(7L)).thenReturn(after);
        when(chatMessageMapper.countUnreadForAdmin(CONVERSATION_ID, 90L)).thenReturn(0L);

        ChatReadStateResponse result = service.markConversationRead(
                ADMIN_ID, CONVERSATION_ID, read(90L));

        assertThat(result.getLastReadMessageId()).isEqualTo(90L);
        assertThat(result.getUnreadCount()).isZero();
        verify(chatMessageMapper).selectAdminSupportMember(CONVERSATION_ID);
        verify(chatMessageMapper, never()).selectUserConversationMember(anyLong(), anyLong());
    }

    @Test
    void unreadCountReturnsAggregateForActiveBuyerFarmerAndAdmin() {
        when(sysUserMapper.selectCurrentUserById(BUYER_ID)).thenReturn(user(BUYER_ID, 2));
        when(sysUserMapper.selectCurrentUserById(FARMER_ID)).thenReturn(user(FARMER_ID, 1));
        when(sysUserMapper.selectCurrentUserById(ADMIN_ID)).thenReturn(user(ADMIN_ID, 3));
        when(chatMessageMapper.countUnreadMessagesForUser(BUYER_ID)).thenReturn(5L);
        when(chatMessageMapper.countUnreadMessagesForUser(FARMER_ID)).thenReturn(2L);
        when(chatMessageMapper.countUnreadMessagesForAdmin()).thenReturn(7L);

        ChatUnreadCountResponse buyer = service.getUnreadMessageCount(BUYER_ID);
        ChatUnreadCountResponse farmer = service.getUnreadMessageCount(FARMER_ID);
        ChatUnreadCountResponse admin = service.getUnreadMessageCount(ADMIN_ID);

        assertThat(buyer.getUnreadCount()).isEqualTo(5L);
        assertThat(farmer.getUnreadCount()).isEqualTo(2L);
        assertThat(admin.getUnreadCount()).isEqualTo(7L);
        verify(chatMessageMapper).countUnreadMessagesForUser(BUYER_ID);
        verify(chatMessageMapper).countUnreadMessagesForUser(FARMER_ID);
        verify(chatMessageMapper).countUnreadMessagesForAdmin();
    }

    @Test
    void unreadCountRejectsUnsupportedRoleOrDisabledUserWithoutQuery() {
        when(sysUserMapper.selectCurrentUserById(9L)).thenReturn(user(9L, 9));
        SysUser disabledBuyer = user(10L, 2);
        disabledBuyer.setStatus(0);
        when(sysUserMapper.selectCurrentUserById(10L)).thenReturn(disabledBuyer);

        assertThatThrownBy(() -> service.getUnreadMessageCount(9L))
                .isInstanceOfSatisfying(ChatBusinessException.class, error -> {
                    assertThat(error.getStatus().value()).isEqualTo(403);
                    assertThat(error.getCode()).isEqualTo("CHAT_ROLE_NOT_ALLOWED");
                });
        assertThatThrownBy(() -> service.getUnreadMessageCount(10L))
                .isInstanceOfSatisfying(ChatBusinessException.class, error -> {
                    assertThat(error.getStatus().value()).isEqualTo(404);
                    assertThat(error.getCode()).isEqualTo("CHAT_USER_NOT_AVAILABLE");
                });

        verifyNoInteractions(chatMessageMapper);
    }

    @Test
    void writeOperationsUseTransactions() throws Exception {
        assertWritableTransaction("sendTextMessage", Long.class, Long.class,
                ChatMessageSendRequest.class);
        assertWritableTransaction("sendProductCard", Long.class, Long.class,
                ChatProductCardSendRequest.class);
        assertWritableTransaction("markConversationRead", Long.class, Long.class,
                ChatReadUpdateRequest.class);
    }

    private void assertWritableTransaction(String methodName, Class<?>... parameterTypes)
            throws Exception {
        Method method = ChatMessageServiceImpl.class
                .getMethod(methodName, parameterTypes);
        Transactional transaction = method.getAnnotation(Transactional.class);
        assertThat(transaction).isNotNull();
        assertThat(transaction.readOnly()).isFalse();
    }

    private void assertInvalidRequest(ThrowingCall call, String message) {
        assertThatThrownBy(call::run)
                .isInstanceOfSatisfying(ChatBusinessException.class, error -> {
                    assertThat(error.getStatus().value()).isEqualTo(400);
                    assertThat(error.getCode()).isEqualTo("INVALID_REQUEST");
                    assertThat(error.getMessage()).isEqualTo(message);
                });
    }

    @FunctionalInterface
    private interface ThrowingCall {
        void run();
    }

    private ChatMessageSendRequest request(String content) {
        ChatMessageSendRequest request = new ChatMessageSendRequest();
        request.setContent(content);
        return request;
    }

    private ChatReadUpdateRequest read(Long lastReadMessageId) {
        ChatReadUpdateRequest request = new ChatReadUpdateRequest();
        request.setLastReadMessageId(lastReadMessageId);
        return request;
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

    private ChatMessage message(Long id, Long conversationId, Long senderId, int senderRole,
                                String messageType, String content) {
        ChatMessage message = new ChatMessage();
        message.setId(id);
        message.setConversationId(conversationId);
        message.setSenderId(senderId);
        message.setSenderRole(senderRole);
        message.setMessageType(messageType);
        message.setContent(content);
        message.setCreateTime(TIME);
        return message;
    }

    private ChatConversationMember member(Long id, Long lastReadMessageId) {
        ChatConversationMember member = new ChatConversationMember();
        member.setId(id);
        member.setConversationId(CONVERSATION_ID);
        member.setLastReadMessageId(lastReadMessageId);
        return member;
    }

    private ChatConversationSummaryResponse summary(Long id, int type, String username,
                                                    String displayName, String summary,
                                                    long unreadCount) {
        ChatConversationSummaryResponse row = new ChatConversationSummaryResponse();
        row.setConversationId(id);
        row.setConversationType(type);
        row.setPeerUsername(username);
        row.setPeerDisplayName(displayName);
        row.setLatestMessageSummary(summary);
        row.setUnreadCount(unreadCount);
        return row;
    }

    private String repeat(char value, int count) {
        char[] chars = new char[count];
        for (int i = 0; i < count; i++) {
            chars[i] = value;
        }
        return new String(chars);
    }
}
