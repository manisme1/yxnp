package com.yxnp.web;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.yxnp.controller.AdminChatSupportController;
import com.yxnp.controller.ChatConversationController;
import com.yxnp.dto.ChatConversationResponse;
import com.yxnp.entity.SysUser;
import com.yxnp.exception.ChatBusinessException;
import com.yxnp.exception.GlobalExceptionHandler;
import com.yxnp.mapper.SysUserMapper;
import com.yxnp.security.AuthInterceptor;
import com.yxnp.security.AuthSessionConstants;
import com.yxnp.security.CsrfInterceptor;
import com.yxnp.security.CsrfTokenManager;
import com.yxnp.service.ChatConversationService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.time.LocalDateTime;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 聊天会话基础接口的纯 MockMvc 安全测试。
 *
 * 不加载 Spring Boot、不连接数据库；使用真实的 CSRF 与登录拦截器。
 */
class ChatConversationControllerSecurityTest {

    private static final String BASE_URL = "/api/chat/conversations";
    private static final String DIRECT_URL = BASE_URL + "/direct";
    private static final String SUPPORT_URL = BASE_URL + "/support";
    private static final String CONVERSATION_URL = BASE_URL + "/31";
    private static final String ADMIN_SUPPORT_URL =
            "/api/admin/chat/support-conversations/users/4";

    private ChatConversationService chatConversationService;

    private SysUserMapper sysUserMapper;

    private CsrfTokenManager csrfTokenManager;

    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        chatConversationService = mock(ChatConversationService.class);
        sysUserMapper = mock(SysUserMapper.class);
        csrfTokenManager = new CsrfTokenManager();
        when(sysUserMapper.selectCurrentUserById(1L))
                .thenReturn(user(1L, "admin01", 3));
        when(sysUserMapper.selectCurrentUserById(2L))
                .thenReturn(user(2L, "farmer01", 1));
        when(sysUserMapper.selectCurrentUserById(4L))
                .thenReturn(user(4L, "buyer01", 2));

        ObjectMapper objectMapper = new ObjectMapper();
        CsrfInterceptor csrfInterceptor = new CsrfInterceptor(csrfTokenManager, objectMapper);
        AuthInterceptor authInterceptor = new AuthInterceptor(sysUserMapper, objectMapper);
        mockMvc = MockMvcBuilders.standaloneSetup(
                        new ChatConversationController(chatConversationService),
                        new AdminChatSupportController(chatConversationService))
                .setControllerAdvice(new GlobalExceptionHandler())
                .addMappedInterceptors(new String[]{"/api/**"},
                        csrfInterceptor, authInterceptor)
                .build();
    }

    @Test
    void buyerDirectConversationUsesSessionBuyerAndTargetFarmerOnly() throws Exception {
        when(chatConversationService.getOrCreateNormalConversation(4L, 4L, 2L))
                .thenReturn(normalConversation(31L));
        MockHttpSession session = sessionWithCsrf(4L);

        mockMvc.perform(post(DIRECT_URL)
                        .session(session)
                        .header(CsrfTokenManager.CSRF_HEADER, csrfOf(session))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"targetUserId\":2,\"senderId\":1,"
                                + "\"buyerId\":9,\"farmerId\":99}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.message").value("普通会话获取或创建成功"))
                .andExpect(jsonPath("$.data.id").value(31))
                .andExpect(jsonPath("$.data.conversationType").value(1))
                .andExpect(jsonPath("$.data.conversationTypeName").value("普通会话"))
                .andExpect(jsonPath("$.data.userLowId").value(2))
                .andExpect(jsonPath("$.data.userHighId").value(4));

        verify(chatConversationService).getOrCreateNormalConversation(4L, 4L, 2L);
    }

    @Test
    void farmerDirectConversationUsesSessionFarmerAndTargetBuyer() throws Exception {
        when(chatConversationService.getOrCreateNormalConversation(2L, 4L, 2L))
                .thenReturn(normalConversation(31L));
        MockHttpSession session = sessionWithCsrf(2L);

        mockMvc.perform(post(DIRECT_URL)
                        .session(session)
                        .header(CsrfTokenManager.CSRF_HEADER, csrfOf(session))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"targetUserId\":4,\"farmerId\":99,\"buyerId\":99}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true));

        verify(chatConversationService).getOrCreateNormalConversation(2L, 4L, 2L);
    }

    @Test
    void directConversationRejectsAnonymousWrongRoleAndMissingCsrf() throws Exception {
        mockMvc.perform(get(CONVERSATION_URL))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHENTICATED"));

        MockHttpSession noLogin = new MockHttpSession();
        String token = csrfTokenManager.getOrCreateToken(noLogin);
        mockMvc.perform(post(DIRECT_URL)
                        .session(noLogin)
                        .header(CsrfTokenManager.CSRF_HEADER, token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"targetUserId\":2}"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHENTICATED"));

        MockHttpSession buyerWithoutCsrf = sessionWithUser(4L);
        mockMvc.perform(post(DIRECT_URL)
                        .session(buyerWithoutCsrf)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"targetUserId\":2}"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("CSRF_INVALID"));

        MockHttpSession admin = sessionWithCsrf(1L);
        mockMvc.perform(post(DIRECT_URL)
                        .session(admin)
                        .header(CsrfTokenManager.CSRF_HEADER, csrfOf(admin))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"targetUserId\":2}"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"));

        verifyNoInteractions(chatConversationService);
    }

    @Test
    void ownSupportConversationUsesSessionUserAndAllowsOnlyFarmerOrBuyer() throws Exception {
        when(chatConversationService.getOrCreateSupportConversation(2L))
                .thenReturn(supportConversation(21L, 2L));
        MockHttpSession farmer = sessionWithCsrf(2L);
        mockMvc.perform(post(SUPPORT_URL)
                        .session(farmer)
                        .header(CsrfTokenManager.CSRF_HEADER, csrfOf(farmer)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.message").value("平台客服会话获取或创建成功"))
                .andExpect(jsonPath("$.data.id").value(21))
                .andExpect(jsonPath("$.data.conversationType").value(2))
                .andExpect(jsonPath("$.data.conversationTypeName").value("平台客服"))
                .andExpect(jsonPath("$.data.supportUserId").value(2));
        verify(chatConversationService).getOrCreateSupportConversation(2L);

        MockHttpSession admin = sessionWithCsrf(1L);
        mockMvc.perform(post(SUPPORT_URL)
                        .session(admin)
                        .header(CsrfTokenManager.CSRF_HEADER, csrfOf(admin)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"));
    }

    @Test
    void adminSupportEndpointRequiresAdminAndPassesTargetUserId() throws Exception {
        when(chatConversationService.getOrCreateSupportConversationForAdmin(1L, 4L))
                .thenReturn(supportConversation(22L, 4L));
        MockHttpSession admin = sessionWithCsrf(1L);

        mockMvc.perform(post(ADMIN_SUPPORT_URL)
                        .session(admin)
                        .header(CsrfTokenManager.CSRF_HEADER, csrfOf(admin)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.message").value("平台客服会话获取或创建成功"))
                .andExpect(jsonPath("$.data.id").value(22))
                .andExpect(jsonPath("$.data.supportUserId").value(4));

        verify(chatConversationService).getOrCreateSupportConversationForAdmin(1L, 4L);

        MockHttpSession buyer = sessionWithCsrf(4L);
        mockMvc.perform(post(ADMIN_SUPPORT_URL)
                        .session(buyer)
                        .header(CsrfTokenManager.CSRF_HEADER, csrfOf(buyer)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"));
    }

    @Test
    void getConversationUsesSessionUserAndAllowsActiveAdminAndParticipant() throws Exception {
        when(chatConversationService.getAccessibleConversation(4L, 31L))
                .thenReturn(normalConversation(31L));
        when(chatConversationService.getAccessibleConversation(1L, 31L))
                .thenReturn(normalConversation(31L));

        mockMvc.perform(get(CONVERSATION_URL).session(sessionWithUser(4L)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.message").value("会话查询成功"))
                .andExpect(jsonPath("$.data.id").value(31));
        mockMvc.perform(get(CONVERSATION_URL).session(sessionWithUser(1L)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.id").value(31));

        verify(chatConversationService).getAccessibleConversation(4L, 31L);
        verify(chatConversationService).getAccessibleConversation(1L, 31L);
    }

    @Test
    void chatBusinessExceptionKeepsHttpStatusAndPublicCode() throws Exception {
        when(chatConversationService.getAccessibleConversation(4L, 31L))
                .thenThrow(ChatBusinessException.conversationForbidden());

        mockMvc.perform(get(CONVERSATION_URL).session(sessionWithUser(4L)))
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

    private ChatConversationResponse normalConversation(Long id) {
        LocalDateTime time = LocalDateTime.of(2026, 12, 25, 17, 0, 0);
        return new ChatConversationResponse(id, 1, "普通会话", 2L, 4L, null,
                null, time, time);
    }

    private ChatConversationResponse supportConversation(Long id, Long userId) {
        LocalDateTime time = LocalDateTime.of(2026, 12, 25, 17, 0, 0);
        return new ChatConversationResponse(id, 2, "平台客服", null, null, userId,
                null, time, time);
    }
}
