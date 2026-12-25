package com.yxnp.web;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.yxnp.controller.ChatMessageController;
import com.yxnp.dto.ChatMessageResponse;
import com.yxnp.dto.ChatProductCardSendRequest;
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

import java.math.BigDecimal;
import java.time.LocalDateTime;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 商品卡片发送接口的纯 MockMvc 安全测试。不加载 Spring 容器，不连接数据库。
 */
class ChatProductCardControllerSecurityTest {

    private static final String CARDS_URL = "/api/chat/conversations/31/product-cards";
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
    void buyerCanSendCardAndClientCannotProvideSnapshotOrSender() throws Exception {
        when(chatMessageService.sendProductCard(
                eq(4L), eq(31L), any(ChatProductCardSendRequest.class)))
                .thenReturn(cardResponse());
        MockHttpSession session = sessionWithCsrf(4L);

        mockMvc.perform(post(CARDS_URL)
                        .session(session)
                        .header(CsrfTokenManager.CSRF_HEADER, csrfOf(session))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"supplyInfoId\":15,\"supplyName\":\"伪造商品\","
                                + "\"supplyPrice\":0.01,\"supplyImageUrl\":\"/fake.jpg\","
                                + "\"senderId\":1,\"senderRole\":3,\"messageType\":\"TEXT\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.message").value("商品卡片发送成功"))
                .andExpect(jsonPath("$.data.id").value(88))
                .andExpect(jsonPath("$.data.senderId").value(4))
                .andExpect(jsonPath("$.data.senderRole").value(2))
                .andExpect(jsonPath("$.data.messageType").value("PRODUCT_CARD"))
                .andExpect(jsonPath("$.data.supplyInfoId").value(15))
                .andExpect(jsonPath("$.data.supplyName").value("高山土豆"))
                .andExpect(jsonPath("$.data.supplyPrice").value(4.5));

        ArgumentCaptor<ChatProductCardSendRequest> captor =
                ArgumentCaptor.forClass(ChatProductCardSendRequest.class);
        verify(chatMessageService).sendProductCard(eq(4L), eq(31L), captor.capture());
        assertThat(captor.getValue().getSupplyInfoId()).isEqualTo(15L);
    }

    @Test
    void farmerCanSendCardThroughSameSessionBoundEndpoint() throws Exception {
        ChatMessageResponse response = cardResponse();
        response.setSenderId(2L);
        response.setSenderRole(1);
        when(chatMessageService.sendProductCard(
                eq(2L), eq(31L), any(ChatProductCardSendRequest.class)))
                .thenReturn(response);
        MockHttpSession session = sessionWithCsrf(2L);

        mockMvc.perform(post(CARDS_URL)
                        .session(session)
                        .header(CsrfTokenManager.CSRF_HEADER, csrfOf(session))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"supplyInfoId\":15}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.senderId").value(2))
                .andExpect(jsonPath("$.data.senderRole").value(1));

        verify(chatMessageService).sendProductCard(
                eq(2L), eq(31L), any(ChatProductCardSendRequest.class));
    }

    @Test
    void anonymousUnsupportedRoleAndMissingCsrfAreRejectedBeforeService() throws Exception {
        MockHttpSession anonymous = new MockHttpSession();
        csrfTokenManager.getOrCreateToken(anonymous);
        mockMvc.perform(post(CARDS_URL)
                        .session(anonymous)
                        .header(CsrfTokenManager.CSRF_HEADER, csrfOf(anonymous))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"supplyInfoId\":15}"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHENTICATED"));

        mockMvc.perform(post(CARDS_URL)
                        .session(sessionWithUser(4L))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"supplyInfoId\":15}"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("CSRF_INVALID"));

        MockHttpSession admin = sessionWithCsrf(1L);
        mockMvc.perform(post(CARDS_URL)
                        .session(admin)
                        .header(CsrfTokenManager.CSRF_HEADER, csrfOf(admin))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"supplyInfoId\":15}"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"));

        MockHttpSession unsupported = sessionWithCsrf(9L);
        mockMvc.perform(post(CARDS_URL)
                        .session(unsupported)
                        .header(CsrfTokenManager.CSRF_HEADER, csrfOf(unsupported))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"supplyInfoId\":15}"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"));

        verifyNoInteractions(chatMessageService);
    }

    @Test
    void unavailableSupplyKeepsPublicBusinessCode() throws Exception {
        when(chatMessageService.sendProductCard(
                eq(4L), eq(31L), any(ChatProductCardSendRequest.class)))
                .thenThrow(ChatBusinessException.supplyNotAvailable());
        MockHttpSession session = sessionWithCsrf(4L);

        mockMvc.perform(post(CARDS_URL)
                        .session(session)
                        .header(CsrfTokenManager.CSRF_HEADER, csrfOf(session))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"supplyInfoId\":15}"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.code").value("CHAT_SUPPLY_NOT_AVAILABLE"))
                .andExpect(jsonPath("$.message").value("商品不存在或暂不可发送"));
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

    private ChatMessageResponse cardResponse() {
        ChatMessageResponse response = new ChatMessageResponse();
        response.setId(88L);
        response.setConversationId(31L);
        response.setSenderId(4L);
        response.setSenderRole(2);
        response.setMessageType("PRODUCT_CARD");
        response.setContent(null);
        response.setSupplyInfoId(15L);
        response.setSupplyName("高山土豆");
        response.setSupplyImageUrl("/uploads/supply/test.jpg");
        response.setSupplyPrice(new BigDecimal("4.50"));
        response.setSupplyUnit("斤");
        response.setSupplyOrigin("云南昭通");
        response.setSupplyCategoryName("蔬菜");
        response.setSupplyDescription("农户当日采收");
        response.setCreateTime(TIME);
        response.setMine(true);
        return response;
    }
}
