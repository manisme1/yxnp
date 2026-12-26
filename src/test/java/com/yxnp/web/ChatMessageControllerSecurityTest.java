package com.yxnp.web;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.yxnp.controller.ChatMessageController;
import com.yxnp.dto.ChatConversationPageResponse;
import com.yxnp.dto.ChatConversationSummaryResponse;
import com.yxnp.dto.ChatMessagePageResponse;
import com.yxnp.dto.ChatMessageResponse;
import com.yxnp.dto.ChatMessageSendRequest;
import com.yxnp.dto.ChatReadStateResponse;
import com.yxnp.dto.ChatReadUpdateRequest;
import com.yxnp.dto.ChatUnreadCountResponse;
import com.yxnp.entity.SysUser;
import com.yxnp.exception.ChatBusinessException;
import com.yxnp.exception.GlobalExceptionHandler;
import com.yxnp.mapper.SysUserMapper;
import com.yxnp.security.AuthInterceptor;
import com.yxnp.security.AuthSessionConstants;
import com.yxnp.security.CsrfInterceptor;
import com.yxnp.security.CsrfTokenManager;
import com.yxnp.service.ChatMessageService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.time.LocalDateTime;
import java.util.Collections;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 普通文字聊天接口的纯 MockMvc 安全测试。不加载 Spring 容器，不连接数据库。
 */
class ChatMessageControllerSecurityTest {

    private static final String CONVERSATIONS_URL = "/api/chat/conversations";
    private static final String MESSAGES_URL = CONVERSATIONS_URL + "/31/messages";
    private static final String READ_URL = CONVERSATIONS_URL + "/31/read";
    private static final String UNREAD_COUNT_URL = "/api/chat/unread-count";
    private static final LocalDateTime TIME =
            LocalDateTime.of(2026, 12, 25, 18, 30, 0);

    private ChatMessageService chatMessageService;
    private SysUserMapper sysUserMapper;
    private CsrfTokenManager csrfTokenManager;
    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        chatMessageService = mock(ChatMessageService.class);
        sysUserMapper = mock(SysUserMapper.class);
        csrfTokenManager = new CsrfTokenManager();
        when(sysUserMapper.selectCurrentUserById(1L)).thenReturn(user(1L, "admin01", 3));
        when(sysUserMapper.selectCurrentUserById(2L)).thenReturn(user(2L, "farmer01", 1));
        when(sysUserMapper.selectCurrentUserById(4L)).thenReturn(user(4L, "buyer01", 2));
        when(sysUserMapper.selectCurrentUserById(9L)).thenReturn(user(9L, "guest01", 9));

        ObjectMapper objectMapper = new ObjectMapper();
        mockMvc = MockMvcBuilders.standaloneSetup(
                        new ChatMessageController(chatMessageService))
                .setControllerAdvice(new GlobalExceptionHandler())
                .addMappedInterceptors(new String[]{"/api/**"},
                        new CsrfInterceptor(csrfTokenManager, objectMapper),
                        new AuthInterceptor(sysUserMapper, objectMapper))
                .build();
    }

    @Test
    void buyerSendUsesSessionUserAndIgnoresTrustedFieldsFromClient() throws Exception {
        ChatMessageResponse response = response(88L, 4L, 2, "TEXT", "你好");
        when(chatMessageService.sendTextMessage(
                eq(4L), eq(31L), any(ChatMessageSendRequest.class))).thenReturn(response);
        MockHttpSession session = sessionWithCsrf(4L);

        mockMvc.perform(post(MESSAGES_URL)
                        .session(session)
                        .header(CsrfTokenManager.CSRF_HEADER, csrfOf(session))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"content\":\"你好\",\"senderId\":1,\"senderRole\":3,"
                                + "\"messageType\":\"SUPPLY_CARD\",\"supplyName\":\"伪造商品\","
                                + "\"conversationId\":99}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.id").value(88))
                .andExpect(jsonPath("$.data.senderId").value(4))
                .andExpect(jsonPath("$.data.senderRole").value(2))
                .andExpect(jsonPath("$.data.messageType").value("TEXT"));

        ArgumentCaptor<ChatMessageSendRequest> captor =
                ArgumentCaptor.forClass(ChatMessageSendRequest.class);
        verify(chatMessageService).sendTextMessage(eq(4L), eq(31L), captor.capture());
        assertThat(captor.getValue().getContent()).isEqualTo("你好");
    }

    @Test
    void farmerAndAdminCanSendAndSessionRoleIsNeverReadFromClient() throws Exception {
        when(chatMessageService.sendTextMessage(
                eq(2L), eq(31L), any(ChatMessageSendRequest.class)))
                .thenReturn(response(88L, 2L, 1, "TEXT", "农户消息"));
        when(chatMessageService.sendTextMessage(
                eq(1L), eq(31L), any(ChatMessageSendRequest.class)))
                .thenReturn(response(89L, 1L, 3, "TEXT", "管理员回复"));

        MockHttpSession farmer = sessionWithCsrf(2L);
        mockMvc.perform(post(MESSAGES_URL)
                        .session(farmer)
                        .header(CsrfTokenManager.CSRF_HEADER, csrfOf(farmer))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"content\":\"农户消息\",\"senderRole\":3}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.senderId").value(2));

        MockHttpSession admin = sessionWithCsrf(1L);
        mockMvc.perform(post(MESSAGES_URL)
                        .session(admin)
                        .header(CsrfTokenManager.CSRF_HEADER, csrfOf(admin))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"content\":\"管理员回复\",\"senderId\":2}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.senderRole").value(3));

        verify(chatMessageService).sendTextMessage(eq(2L), eq(31L), any());
        verify(chatMessageService).sendTextMessage(eq(1L), eq(31L), any());
    }

    @Test
    void sendRejectsAnonymousUnsupportedRoleAndMissingCsrfBeforeService() throws Exception {
        MockHttpSession anonymous = new MockHttpSession();
        csrfTokenManager.getOrCreateToken(anonymous);
        mockMvc.perform(post(MESSAGES_URL)
                        .session(anonymous)
                        .header(CsrfTokenManager.CSRF_HEADER, csrfOf(anonymous))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"content\":\"匿名\"}"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHENTICATED"));

        MockHttpSession buyerWithoutCsrf = sessionWithUser(4L);
        mockMvc.perform(post(MESSAGES_URL)
                        .session(buyerWithoutCsrf)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"content\":\"缺少令牌\"}"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("CSRF_INVALID"));

        MockHttpSession unsupported = sessionWithCsrf(9L);
        mockMvc.perform(post(MESSAGES_URL)
                        .session(unsupported)
                        .header(CsrfTokenManager.CSRF_HEADER, csrfOf(unsupported))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"content\":\"角色不支持\"}"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"));

        verifyNoInteractions(chatMessageService);
    }

    @Test
    void messageHistoryUsesQueryParamsAndRequiresLogin() throws Exception {
        ChatMessageResponse first = response(88L, 4L, 2, "TEXT", "你好");
        ChatMessagePageResponse page = new ChatMessagePageResponse(
                Collections.singletonList(first), 5L, 3, 15, 1);
        when(chatMessageService.getConversationMessages(2L, 31L, 3, 15)).thenReturn(page);

        mockMvc.perform(get(MESSAGES_URL)
                        .param("page", "3")
                        .param("pageSize", "15")
                        .session(sessionWithUser(2L)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(5))
                .andExpect(jsonPath("$.data.page").value(3))
                .andExpect(jsonPath("$.data.pageSize").value(15))
                .andExpect(jsonPath("$.data.records[0].id").value(88));
        verify(chatMessageService).getConversationMessages(2L, 31L, 3, 15);

        mockMvc.perform(get(MESSAGES_URL))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHENTICATED"));
    }

    @Test
    void conversationListPassesUnreadFilterPaginationAndSessionUser() throws Exception {
        ChatConversationSummaryResponse row = new ChatConversationSummaryResponse();
        row.setConversationId(31L);
        row.setConversationType(1);
        row.setConversationTypeName("普通会话");
        row.setPeerUserId(2L);
        row.setPeerDisplayName("李农户");
        row.setLatestMessageSummary("有货吗");
        row.setUnreadCount(2L);
        ChatConversationPageResponse page = new ChatConversationPageResponse(
                Collections.singletonList(row), 1L, 2, 5, 1);
        when(chatMessageService.getCurrentUserConversations(4L, Boolean.TRUE, 2, 5))
                .thenReturn(page);

        mockMvc.perform(get(CONVERSATIONS_URL)
                        .param("unread", "true")
                        .param("page", "2")
                        .param("pageSize", "5")
                        .session(sessionWithUser(4L)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(1))
                .andExpect(jsonPath("$.data.records[0].conversationId").value(31))
                .andExpect(jsonPath("$.data.records[0].conversationTypeName").value("普通会话"))
                .andExpect(jsonPath("$.data.records[0].latestMessageSummary").value("有货吗"))
                .andExpect(jsonPath("$.data.records[0].unread").value(true));

        verify(chatMessageService).getCurrentUserConversations(4L, Boolean.TRUE, 2, 5);
    }

    @Test
    void readUpdateUsesPutWithCsrfAndSessionUser() throws Exception {
        when(chatMessageService.markConversationRead(
                eq(4L), eq(31L), any(ChatReadUpdateRequest.class)))
                .thenReturn(new ChatReadStateResponse(31L, 88L, TIME, 0L));
        MockHttpSession session = sessionWithCsrf(4L);

        mockMvc.perform(put(READ_URL)
                        .session(session)
                        .header(CsrfTokenManager.CSRF_HEADER, csrfOf(session))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"lastReadMessageId\":88,\"userId\":1}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.conversationId").value(31))
                .andExpect(jsonPath("$.data.lastReadMessageId").value(88))
                .andExpect(jsonPath("$.data.unreadCount").value(0));

        ArgumentCaptor<ChatReadUpdateRequest> captor =
                ArgumentCaptor.forClass(ChatReadUpdateRequest.class);
        verify(chatMessageService).markConversationRead(eq(4L), eq(31L), captor.capture());
        assertThat(captor.getValue().getLastReadMessageId()).isEqualTo(88L);
    }

    @Test
    void readUpdateWithoutCsrfIsRejectedBeforeService() throws Exception {
        mockMvc.perform(put(READ_URL)
                        .session(sessionWithUser(4L))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"lastReadMessageId\":88}"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("CSRF_INVALID"));
        verify(chatMessageService, never()).markConversationRead(any(), any(), any());
    }

    @Test
    void unreadCountUsesSessionUserForAllChatRolesAndIgnoresQueryUserId() throws Exception {
        when(chatMessageService.getUnreadMessageCount(4L))
                .thenReturn(new ChatUnreadCountResponse(5L));
        when(chatMessageService.getUnreadMessageCount(2L))
                .thenReturn(new ChatUnreadCountResponse(0L));
        when(chatMessageService.getUnreadMessageCount(1L))
                .thenReturn(new ChatUnreadCountResponse(7L));

        mockMvc.perform(get(UNREAD_COUNT_URL)
                        .param("userId", "2")
                        .session(sessionWithUser(4L)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.message").value("未读消息数量查询成功"))
                .andExpect(jsonPath("$.data.unreadCount").value(5));

        mockMvc.perform(get(UNREAD_COUNT_URL)
                        .param("userId", "4")
                        .session(sessionWithUser(2L)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.unreadCount").value(0));

        mockMvc.perform(get(UNREAD_COUNT_URL)
                        .param("userId", "2")
                        .session(sessionWithUser(1L)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.unreadCount").value(7));

        verify(chatMessageService).getUnreadMessageCount(4L);
        verify(chatMessageService).getUnreadMessageCount(2L);
        verify(chatMessageService).getUnreadMessageCount(1L);
    }

    @Test
    void unreadCountRejectsAnonymousAndUnsupportedRoleBeforeService() throws Exception {
        mockMvc.perform(get(UNREAD_COUNT_URL))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHENTICATED"));
        mockMvc.perform(get(UNREAD_COUNT_URL).session(sessionWithUser(9L)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"));

        verifyNoInteractions(chatMessageService);
    }

    @Test
    void chatBusinessExceptionKeepsStatusAndPublicCode() throws Exception {
        when(chatMessageService.sendTextMessage(
                eq(4L), eq(31L), any(ChatMessageSendRequest.class)))
                .thenThrow(ChatBusinessException.conversationForbidden());
        MockHttpSession session = sessionWithCsrf(4L);

        mockMvc.perform(post(MESSAGES_URL)
                        .session(session)
                        .header(CsrfTokenManager.CSRF_HEADER, csrfOf(session))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"content\":\"越权消息\"}"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.code").value("CHAT_CONVERSATION_FORBIDDEN"))
                .andExpect(jsonPath("$.message").value("无权访问该聊天会话"));
    }

    private MockHttpSession sessionWithUser(Long userId) {
        MockHttpSession session = new MockHttpSession();
        session.setAttribute(AuthSessionConstants.AUTH_USER_ID, userId);
        return session;
    }

    private MockHttpSession sessionWithCsrf(Long userId) {
        MockHttpSession session = sessionWithUser(userId);
        csrfTokenManager.getOrCreateToken(session);
        return session;
    }

    private String csrfOf(MockHttpSession session) {
        return (String) session.getAttribute(AuthSessionConstants.AUTH_CSRF_TOKEN);
    }

    private SysUser user(Long id, String username, int role) {
        SysUser user = new SysUser();
        user.setId(id);
        user.setUsername(username);
        user.setRealName(username);
        user.setRole(role);
        user.setStatus(1);
        return user;
    }

    private ChatMessageResponse response(Long id, Long senderId, int senderRole,
                                         String messageType, String content) {
        ChatMessageResponse response = new ChatMessageResponse();
        response.setId(id);
        response.setConversationId(31L);
        response.setSenderId(senderId);
        response.setSenderRole(senderRole);
        response.setMessageType(messageType);
        response.setContent(content);
        response.setCreateTime(TIME);
        return response;
    }
}
