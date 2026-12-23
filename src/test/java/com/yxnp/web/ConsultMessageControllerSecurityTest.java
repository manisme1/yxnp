package com.yxnp.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.yxnp.controller.BuyerConsultMessageController;
import com.yxnp.controller.FarmerConsultMessageController;
import com.yxnp.dto.ConsultMessageCreateRequest;
import com.yxnp.dto.ConsultMessagePageResponse;
import com.yxnp.dto.ConsultMessageReplyRequest;
import com.yxnp.dto.ConsultMessageResponse;
import com.yxnp.entity.SysUser;
import com.yxnp.exception.ConsultMessageBusinessException;
import com.yxnp.exception.GlobalExceptionHandler;
import com.yxnp.mapper.SysUserMapper;
import com.yxnp.security.AuthInterceptor;
import com.yxnp.security.AuthSessionConstants;
import com.yxnp.security.CsrfInterceptor;
import com.yxnp.security.CsrfTokenManager;
import com.yxnp.security.RequireRole;
import com.yxnp.service.ConsultMessageService;
import java.lang.reflect.Field;
import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.stream.Collectors;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

/**
 * 咨询消息 Web 层验收：真实登录/角色/CSRF 拦截器与统一异常，Mock Service。
 */
class ConsultMessageControllerSecurityTest {

    private static final String BUYER_URL = "/api/buyer/consult-messages";

    private static final String FARMER_URL = "/api/farmer/consult-messages";

    private ConsultMessageService consultMessageService;

    private SysUserMapper sysUserMapper;

    private CsrfTokenManager csrfTokenManager;

    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        consultMessageService = mock(ConsultMessageService.class);
        sysUserMapper = mock(SysUserMapper.class);
        csrfTokenManager = new CsrfTokenManager();
        when(sysUserMapper.selectCurrentUserById(1L))
                .thenReturn(user(1L, "admin01", "管理员", 3, 1));
        when(sysUserMapper.selectCurrentUserById(4L))
                .thenReturn(user(4L, "buyer01", "采购商", 2, 1));
        when(sysUserMapper.selectCurrentUserById(2L))
                .thenReturn(user(2L, "farmer01", "农户", 1, 1));

        ObjectMapper objectMapper = new ObjectMapper();
        mockMvc = MockMvcBuilders.standaloneSetup(
                        new BuyerConsultMessageController(consultMessageService),
                        new FarmerConsultMessageController(consultMessageService))
                .setControllerAdvice(new GlobalExceptionHandler())
                .addMappedInterceptors(new String[]{"/api/**"},
                        new CsrfInterceptor(csrfTokenManager, objectMapper),
                        new AuthInterceptor(sysUserMapper, objectMapper))
                .build();
    }

    @Test
    void buyerSendsMessageWithLoginUserIdAndClientCannotSetPeopleOrReplyFields()
            throws Exception {
        when(consultMessageService.createMessage(eq(4L),
                any(ConsultMessageCreateRequest.class))).thenReturn(response(101L, 0, null));
        MockHttpSession session = sessionWithCsrf(4L);
        String body = "{\"supplyInfoId\":9,\"content\":\"  想长期采购  \","
                + "\"senderId\":999,\"receiverId\":888,\"isRead\":1,"
                + "\"replyContent\":\"伪造回复\"}";

        mockMvc.perform(withCsrf(post(BUYER_URL), session, body))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.message").value("咨询消息发送成功"))
                .andExpect(jsonPath("$.data.id").value(101))
                .andExpect(jsonPath("$.data.senderId").value(4))
                .andExpect(jsonPath("$.data.receiverId").value(2))
                .andExpect(jsonPath("$.data.isRead").value(0))
                .andExpect(jsonPath("$.data.replyContent").doesNotExist());

        ArgumentCaptor<ConsultMessageCreateRequest> captor =
                ArgumentCaptor.forClass(ConsultMessageCreateRequest.class);
        verify(consultMessageService).createMessage(eq(4L), captor.capture());
        assertThat(captor.getValue().getSupplyInfoId()).isEqualTo(9L);
        assertThat(captor.getValue().getContent()).isEqualTo("  想长期采购  ");
        assertThat(fieldNames(ConsultMessageCreateRequest.class))
                .containsExactly("supplyInfoId", "content");
    }

    @Test
    void buyerListsAndReadsOwnMessagesUsingLoginUserId() throws Exception {
        when(consultMessageService.getBuyerMessages(4L, 2, 10))
                .thenReturn(new ConsultMessagePageResponse(
                        Collections.singletonList(response(101L, 0, null)), 21L, 2, 10));
        when(consultMessageService.getBuyerMessageDetail(4L, 101L))
                .thenReturn(response(101L, 0, null));
        MockHttpSession session = sessionWithUser(4L);

        mockMvc.perform(get(BUYER_URL).session(session)
                        .param("page", "2").param("pageSize", "10"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.message").value("咨询消息列表查询成功"))
                .andExpect(jsonPath("$.data.page").value(2))
                .andExpect(jsonPath("$.data.total").value(21))
                .andExpect(jsonPath("$.data.totalPages").value(3))
                .andExpect(jsonPath("$.data.records[0].id").value(101))
                .andExpect(jsonPath("$.data.records[0].content").value("想长期采购"));
        mockMvc.perform(get(BUYER_URL + "/101").session(session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.message").value("咨询消息详情查询成功"))
                .andExpect(jsonPath("$.data.id").value(101));
        verify(consultMessageService).getBuyerMessages(4L, 2, 10);
        verify(consultMessageService).getBuyerMessageDetail(4L, 101L);
    }

    @Test
    void farmerListsWithReadFilterAndReadsOwnDetail() throws Exception {
        ConsultMessageResponse reply = response(101L, 1, "农户回复");
        when(consultMessageService.getFarmerMessages(2L, 1, 1, 10))
                .thenReturn(new ConsultMessagePageResponse(
                        Collections.singletonList(reply), 1L, 1, 10));
        when(consultMessageService.getFarmerMessageDetail(2L, 101L)).thenReturn(reply);
        MockHttpSession session = sessionWithUser(2L);

        mockMvc.perform(get(FARMER_URL).session(session)
                        .param("isRead", "1").param("page", "1").param("pageSize", "10"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.message").value("农户咨询消息列表查询成功"))
                .andExpect(jsonPath("$.data.records[0].replyContent").value("农户回复"))
                .andExpect(jsonPath("$.data.records[0].isRead").value(1));
        mockMvc.perform(get(FARMER_URL + "/101").session(session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.message").value("农户咨询消息详情查询成功"))
                .andExpect(jsonPath("$.data.id").value(101));
        verify(consultMessageService).getFarmerMessages(2L, 1, 1, 10);
        verify(consultMessageService).getFarmerMessageDetail(2L, 101L);
    }

    @Test
    void farmerRepliesAndMarksReadWithLoginUserId() throws Exception {
        ConsultMessageResponse afterReply = response(101L, 1, "农户回复");
        when(consultMessageService.replyMessage(eq(2L), eq(101L),
                any(ConsultMessageReplyRequest.class))).thenReturn(afterReply);
        when(consultMessageService.markMessageRead(2L, 101L)).thenReturn(afterReply);
        MockHttpSession session = sessionWithCsrf(2L);
        String body = "{\"content\":\"  农户回复  \",\"receiverId\":999,"
                + "\"isRead\":0,\"senderId\":888}";

        mockMvc.perform(withCsrf(put(FARMER_URL + "/101/reply"), session, body))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.message").value("咨询回复成功"))
                .andExpect(jsonPath("$.data.replyContent").value("农户回复"))
                .andExpect(jsonPath("$.data.isRead").value(1));
        ArgumentCaptor<ConsultMessageReplyRequest> captor =
                ArgumentCaptor.forClass(ConsultMessageReplyRequest.class);
        verify(consultMessageService).replyMessage(eq(2L), eq(101L), captor.capture());
        assertThat(captor.getValue().getContent()).isEqualTo("  农户回复  ");
        assertThat(fieldNames(ConsultMessageReplyRequest.class)).containsExactly("content");

        mockMvc.perform(withCsrf(put(FARMER_URL + "/101/read"), session, ""))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.message").value("咨询消息已标记为已读"))
                .andExpect(jsonPath("$.data.id").value(101));
        verify(consultMessageService).markMessageRead(2L, 101L);
    }

    @Test
    void anonymousCannotUseAnyConsultMessageEndpoint() throws Exception {
        expectUnauthorized(get(BUYER_URL).session(sessionWithUser(null)));
        expectUnauthorized(get(BUYER_URL + "/101").session(sessionWithUser(null)));
        expectUnauthorized(withCsrf(post(BUYER_URL), sessionWithCsrf(null), "{}"));
        expectUnauthorized(get(FARMER_URL).session(sessionWithUser(null)));
        expectUnauthorized(get(FARMER_URL + "/101").session(sessionWithUser(null)));
        expectUnauthorized(withCsrf(put(FARMER_URL + "/101/reply"),
                sessionWithCsrf(null), "{}"));
        expectUnauthorized(withCsrf(put(FARMER_URL + "/101/read"),
                sessionWithCsrf(null), ""));
        verifyNoInteractions(consultMessageService);
    }

    @Test
    void wrongRolesAndAdminCannotEnterConsultMessageEndpoints() throws Exception {
        MockHttpSession farmer = sessionWithCsrf(2L);
        expectForbidden(withCsrf(post(BUYER_URL), farmer, "{}"));
        expectForbidden(get(BUYER_URL).session(farmer));
        expectForbidden(get(BUYER_URL + "/101").session(farmer));

        MockHttpSession buyer = sessionWithCsrf(4L);
        expectForbidden(get(FARMER_URL).session(buyer));
        expectForbidden(get(FARMER_URL + "/101").session(buyer));
        expectForbidden(withCsrf(put(FARMER_URL + "/101/reply"), buyer, "{}"));
        expectForbidden(withCsrf(put(FARMER_URL + "/101/read"), buyer, ""));

        MockHttpSession admin = sessionWithCsrf(1L);
        expectForbidden(withCsrf(post(BUYER_URL), admin, "{}"));
        expectForbidden(get(BUYER_URL).session(admin));
        expectForbidden(get(FARMER_URL).session(admin));
        verifyNoInteractions(consultMessageService);
    }

    @Test
    void allNonGetEndpointsRequireMatchingCsrfToken() throws Exception {
        MockHttpSession buyerMissing = sessionWithUser(4L);
        expectCsrfInvalid(post(BUYER_URL).session(buyerMissing)
                .contentType(MediaType.APPLICATION_JSON).content("{}"));
        MockHttpSession farmerMissing = sessionWithUser(2L);
        expectCsrfInvalid(put(FARMER_URL + "/101/reply").session(farmerMissing)
                .contentType(MediaType.APPLICATION_JSON).content("{}"));
        expectCsrfInvalid(put(FARMER_URL + "/101/read").session(farmerMissing));

        MockHttpSession buyerWrong = sessionWithCsrf(4L);
        expectCsrfInvalid(post(BUYER_URL).session(buyerWrong)
                .header(CsrfTokenManager.CSRF_HEADER, "wrong-token")
                .contentType(MediaType.APPLICATION_JSON).content("{}"));
        MockHttpSession farmerWrong = sessionWithCsrf(2L);
        expectCsrfInvalid(put(FARMER_URL + "/101/reply").session(farmerWrong)
                .header(CsrfTokenManager.CSRF_HEADER, "wrong-token")
                .contentType(MediaType.APPLICATION_JSON).content("{}"));
        expectCsrfInvalid(put(FARMER_URL + "/101/read").session(farmerWrong)
                .header(CsrfTokenManager.CSRF_HEADER, "wrong-token"));
        verifyNoInteractions(consultMessageService);
    }

    @Test
    void malformedJsonMalformedIdAndMissingBodyAreRejectedBeforeService()
            throws Exception {
        MockHttpSession buyer = sessionWithCsrf(4L);

        mockMvc.perform(withCsrf(post(BUYER_URL), buyer, "{bad-json"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_REQUEST"));
        mockMvc.perform(post(BUYER_URL).session(buyer)
                        .header(CsrfTokenManager.CSRF_HEADER, csrfOf(buyer))
                        .contentType(MediaType.APPLICATION_JSON))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_REQUEST"));
        mockMvc.perform(get(BUYER_URL + "/not-a-number").session(sessionWithUser(4L)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_REQUEST"));
        MockHttpSession farmer = sessionWithCsrf(2L);
        mockMvc.perform(put(FARMER_URL + "/not-a-number/reply").session(farmer)
                        .header(CsrfTokenManager.CSRF_HEADER, csrfOf(farmer))
                        .contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_REQUEST"));
        verifyNoInteractions(consultMessageService);
    }

    @Test
    void consultMessageBusinessErrorsUseUnifiedResponseWithoutLeakingDetails()
            throws Exception {
        when(consultMessageService.createMessage(eq(4L),
                any(ConsultMessageCreateRequest.class)))
                .thenThrow(ConsultMessageBusinessException.supplyNotAvailable());
        when(consultMessageService.getBuyerMessageDetail(4L, 404L))
                .thenThrow(ConsultMessageBusinessException.messageNotFound());
        when(consultMessageService.replyMessage(eq(2L), eq(101L),
                any(ConsultMessageReplyRequest.class)))
                .thenThrow(ConsultMessageBusinessException.alreadyReplied());
        MockHttpSession buyer = sessionWithCsrf(4L);
        MockHttpSession farmer = sessionWithCsrf(2L);

        mockMvc.perform(withCsrf(post(BUYER_URL), buyer,
                        "{\"supplyInfoId\":9,\"content\":\"咨询\"}"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.code").value("CONSULT_SUPPLY_NOT_AVAILABLE"))
                .andExpect(jsonPath("$.data").doesNotExist());
        mockMvc.perform(get(BUYER_URL + "/404").session(buyer))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("CONSULT_MESSAGE_NOT_FOUND"));
        mockMvc.perform(withCsrf(put(FARMER_URL + "/101/reply"), farmer,
                        "{\"content\":\"再次回复\"}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("CONSULT_MESSAGE_ALREADY_REPLIED"));
    }

    @Test
    void controllersDeclareBuyerAndFarmerRolesAtClassLevel() {
        RequireRole buyer = BuyerConsultMessageController.class
                .getAnnotation(RequireRole.class);
        RequireRole farmer = FarmerConsultMessageController.class
                .getAnnotation(RequireRole.class);

        assertThat(buyer).isNotNull();
        assertThat(buyer.value()).containsExactly(2);
        assertThat(farmer).isNotNull();
        assertThat(farmer.value()).containsExactly(1);
    }

    private void expectUnauthorized(MockHttpServletRequestBuilder builder) throws Exception {
        mockMvc.perform(builder)
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHENTICATED"));
    }

    private void expectForbidden(MockHttpServletRequestBuilder builder) throws Exception {
        mockMvc.perform(builder)
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"))
                .andExpect(jsonPath("$.data").doesNotExist());
    }

    private void expectCsrfInvalid(MockHttpServletRequestBuilder builder) throws Exception {
        mockMvc.perform(builder)
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.code").value("CSRF_INVALID"));
    }

    private MockHttpServletRequestBuilder withCsrf(MockHttpServletRequestBuilder builder,
                                                   MockHttpSession session, String body) {
        return builder.session(session)
                .header(CsrfTokenManager.CSRF_HEADER, csrfOf(session))
                .contentType(MediaType.APPLICATION_JSON)
                .content(body);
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

    private static List<String> fieldNames(Class<?> type) {
        return Arrays.stream(type.getDeclaredFields()).map(Field::getName)
                .collect(Collectors.toList());
    }

    private ConsultMessageResponse response(Long id, int isRead, String replyContent) {
        LocalDateTime createTime = LocalDateTime.of(2026, 12, 23, 20, 0, 0);
        ConsultMessageResponse response = new ConsultMessageResponse();
        response.setId(id);
        response.setSupplyInfoId(9L);
        response.setSupplyTitle("生态柑橘");
        response.setSenderId(4L);
        response.setSenderUsername("buyer01");
        response.setSenderName("采购商");
        response.setReceiverId(2L);
        response.setReceiverUsername("farmer01");
        response.setReceiverName("农户");
        response.setContent("想长期采购");
        response.setReplyContent(replyContent);
        if (replyContent != null) {
            response.setReplyTime(LocalDateTime.of(2026, 12, 23, 21, 0));
        }
        response.setIsRead(isRead);
        response.setCreateTime(createTime);
        response.setUpdateTime(createTime);
        return response;
    }

    private SysUser user(Long id, String username, String realName, int role, int status) {
        SysUser user = new SysUser();
        user.setId(id);
        user.setUsername(username);
        user.setRealName(realName);
        user.setRole(role);
        user.setStatus(status);
        return user;
    }
}
