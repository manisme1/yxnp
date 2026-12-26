package com.yxnp.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.yxnp.controller.AdminDemandController;
import com.yxnp.controller.BuyerDemandController;
import com.yxnp.dto.DemandAuditRequest;
import com.yxnp.dto.DemandCreateRequest;
import com.yxnp.dto.DemandPageResponse;
import com.yxnp.dto.DemandResponse;
import com.yxnp.dto.DemandUpdateRequest;
import com.yxnp.entity.SysUser;
import com.yxnp.exception.DemandBusinessException;
import com.yxnp.exception.GlobalExceptionHandler;
import com.yxnp.mapper.SysUserMapper;
import com.yxnp.security.AuthInterceptor;
import com.yxnp.security.AuthSessionConstants;
import com.yxnp.security.CsrfInterceptor;
import com.yxnp.security.CsrfTokenManager;
import com.yxnp.security.RequireRole;
import com.yxnp.service.PurchaseDemandService;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Collections;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

/**
 * 采购需求 Web 层验收：真实登录/角色/CSRF 拦截器与统一异常，Mock Service。
 */
class DemandControllerSecurityTest {

    private static final String BUYER_URL = "/api/buyer/demands";

    private static final String ADMIN_URL = "/api/admin/demands";

    private PurchaseDemandService purchaseDemandService;

    private SysUserMapper sysUserMapper;

    private CsrfTokenManager csrfTokenManager;

    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        purchaseDemandService = mock(PurchaseDemandService.class);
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
                        new BuyerDemandController(purchaseDemandService),
                        new AdminDemandController(purchaseDemandService))
                .setControllerAdvice(new GlobalExceptionHandler())
                .addMappedInterceptors(new String[]{"/api/**"},
                        new CsrfInterceptor(csrfTokenManager, objectMapper),
                        new AuthInterceptor(sysUserMapper, objectMapper))
                .build();
    }

    @Test
    void buyerCreatesDemandWithLoginUserIdAndServerControlledStatus() throws Exception {
        when(purchaseDemandService.createDemand(eq(4L), any(DemandCreateRequest.class)))
                .thenReturn(response(101L, 4L, 0));
        MockHttpSession session = sessionWithCsrf(4L);
        String body = "{\"categoryId\":1,\"title\":\"采购水果\",\"description\":\"说明\","
                + "\"quantity\":5.00,\"expectedPrice\":2.80,"
                + "\"deliveryAddress\":\"广州市天河区\",\"deadline\":\"2027-01-10\","
                + "\"buyerId\":999,\"auditStatus\":1,\"auditRemark\":\"伪造\"}";

        mockMvc.perform(withCsrf(post(BUYER_URL), session, body))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.message").value("采购需求发布成功"))
                .andExpect(jsonPath("$.data.id").value(101))
                .andExpect(jsonPath("$.data.buyerId").value(4))
                .andExpect(jsonPath("$.data.auditStatus").value(0))
                .andExpect(jsonPath("$.data.auditRemark").doesNotExist());

        ArgumentCaptor<DemandCreateRequest> captor =
                ArgumentCaptor.forClass(DemandCreateRequest.class);
        verify(purchaseDemandService).createDemand(eq(4L), captor.capture());
        assertThat(captor.getValue().getTitle()).isEqualTo("采购水果");
        assertThat(captor.getValue().getQuantity()).isEqualByComparingTo("5.00");
    }

    @Test
    void buyerListsAndReadsOnlyOwnDemandsWithPaginationParameters() throws Exception {
        when(purchaseDemandService.getBuyerDemands(4L, 0, 2, 10))
                .thenReturn(new DemandPageResponse(
                        Collections.singletonList(response(8L, 4L, 0)), 1L, 2, 10));
        when(purchaseDemandService.getBuyerDemandDetail(4L, 8L))
                .thenReturn(response(8L, 4L, 0));
        MockHttpSession session = sessionWithUser(4L);

        mockMvc.perform(get(BUYER_URL).session(session)
                        .param("auditStatus", "0").param("page", "2").param("pageSize", "10"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.message").value("采购需求列表查询成功"))
                .andExpect(jsonPath("$.data.page").value(2))
                .andExpect(jsonPath("$.data.pageSize").value(10))
                .andExpect(jsonPath("$.data.total").value(1))
                .andExpect(jsonPath("$.data.totalPages").value(1))
                .andExpect(jsonPath("$.data.records[0].id").value(8))
                .andExpect(jsonPath("$.data.records[0].buyerId").value(4));
        mockMvc.perform(get(BUYER_URL + "/8").session(session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.message").value("采购需求详情查询成功"))
                .andExpect(jsonPath("$.data.id").value(8))
                .andExpect(jsonPath("$.data.buyerId").value(4));
        verify(purchaseDemandService).getBuyerDemands(4L, 0, 2, 10);
        verify(purchaseDemandService).getBuyerDemandDetail(4L, 8L);
    }

    @Test
    void buyerUpdatesAndDeletesOwnDemandUsingPathAndLoginUser() throws Exception {
        when(purchaseDemandService.updateDemand(eq(4L), eq(8L),
                any(DemandUpdateRequest.class))).thenReturn(response(8L, 4L, 0));
        MockHttpSession session = sessionWithCsrf(4L);
        String body = "{\"categoryId\":1,\"title\":\"更新后的采购需求\",\"quantity\":8.50,"
                + "\"expectedPrice\":3.00,\"deliveryAddress\":\"广州市海珠区\","
                + "\"deadline\":\"2027-02-01\"}";

        mockMvc.perform(withCsrf(put(BUYER_URL + "/8"), session, body))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.message").value("采购需求修改成功"))
                .andExpect(jsonPath("$.data.id").value(8));
        ArgumentCaptor<DemandUpdateRequest> captor =
                ArgumentCaptor.forClass(DemandUpdateRequest.class);
        verify(purchaseDemandService).updateDemand(eq(4L), eq(8L), captor.capture());
        assertThat(captor.getValue().getTitle()).isEqualTo("更新后的采购需求");
        assertThat(captor.getValue().getQuantity()).isEqualByComparingTo("8.50");

        mockMvc.perform(withCsrf(delete(BUYER_URL + "/8"), session, ""))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.message").value("采购需求删除成功"))
                .andExpect(jsonPath("$.data").doesNotExist());
        verify(purchaseDemandService).deleteDemand(4L, 8L);
    }

    @Test
    void buyerReadsAndClearsApprovedDemandNotificationUsingLoginUser() throws Exception {
        when(purchaseDemandService.getBuyerApprovedUnreadCount(4L)).thenReturn(3L);
        MockHttpSession session = sessionWithCsrf(4L);

        mockMvc.perform(get(BUYER_URL + "/approved-unread-count").session(session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.message").value("采购需求审核通过未读数量查询成功"))
                .andExpect(jsonPath("$.data.unreadCount").value(3));
        mockMvc.perform(withCsrf(post(BUYER_URL + "/approved-read"), session, ""))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.message").value("采购需求审核通过提示已读"))
                .andExpect(jsonPath("$.data").doesNotExist());
        verify(purchaseDemandService).getBuyerApprovedUnreadCount(4L);
        verify(purchaseDemandService).markBuyerApprovedUnreadAsRead(4L);
    }

    @Test
    void adminListsAndReadsDemandsWithAuditAndCategoryFilters() throws Exception {
        when(purchaseDemandService.getAdminDemands(0, 1L, 1, 10))
                .thenReturn(new DemandPageResponse(
                        Collections.singletonList(response(8L, 4L, 0)), 1L, 1, 10));
        when(purchaseDemandService.getAdminDemandDetail(8L))
                .thenReturn(response(8L, 4L, 0));
        MockHttpSession session = sessionWithUser(1L);

        mockMvc.perform(get(ADMIN_URL).session(session)
                        .param("auditStatus", "0").param("categoryId", "1")
                        .param("page", "1").param("pageSize", "10"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.message").value("管理员采购需求列表查询成功"))
                .andExpect(jsonPath("$.data.records[0].id").value(8))
                .andExpect(jsonPath("$.data.records[0].buyerId").value(4));
        mockMvc.perform(get(ADMIN_URL + "/8").session(session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.message").value("管理员采购需求详情查询成功"))
                .andExpect(jsonPath("$.data.id").value(8));
        verify(purchaseDemandService).getAdminDemands(0, 1L, 1, 10);
        verify(purchaseDemandService).getAdminDemandDetail(8L);
    }

    @Test
    void adminAuditsDemandAndClientCannotSubmitAuditResultOnCreate() throws Exception {
        when(purchaseDemandService.auditDemand(eq(8L), any(DemandAuditRequest.class)))
                .thenReturn(response(8L, 4L, 2));
        MockHttpSession session = sessionWithCsrf(1L);
        String body = "{\"auditStatus\":2,\"auditRemark\":\"信息不完整\"}";

        mockMvc.perform(withCsrf(patch(ADMIN_URL + "/8/audit"), session, body))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.message").value("采购需求审核完成"))
                .andExpect(jsonPath("$.data.id").value(8))
                .andExpect(jsonPath("$.data.auditStatus").value(2));
        ArgumentCaptor<DemandAuditRequest> captor =
                ArgumentCaptor.forClass(DemandAuditRequest.class);
        verify(purchaseDemandService).auditDemand(eq(8L), captor.capture());
        assertThat(captor.getValue().getAuditStatus()).isEqualTo(2);
        assertThat(captor.getValue().getAuditRemark()).isEqualTo("信息不完整");
    }

    @Test
    void anonymousCannotUseAnyDemandEndpoint() throws Exception {
        mockMvc.perform(get(BUYER_URL))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHENTICATED"));
        mockMvc.perform(get(ADMIN_URL))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHENTICATED"));
        mockMvc.perform(withCsrf(post(BUYER_URL), sessionWithCsrf(null), "{}"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHENTICATED"));
        mockMvc.perform(withCsrf(put(BUYER_URL + "/8"), sessionWithCsrf(null), "{}"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHENTICATED"));
        mockMvc.perform(withCsrf(delete(BUYER_URL + "/8"), sessionWithCsrf(null), ""))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHENTICATED"));
        mockMvc.perform(get(BUYER_URL + "/approved-unread-count"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHENTICATED"));
        mockMvc.perform(withCsrf(post(BUYER_URL + "/approved-read"),
                        sessionWithCsrf(null), ""))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHENTICATED"));
        mockMvc.perform(withCsrf(patch(ADMIN_URL + "/8/audit"),
                        sessionWithCsrf(null), "{}"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHENTICATED"));
        verifyNoInteractions(purchaseDemandService);
    }

    @Test
    void farmerCannotUseBuyerOrAdminDemandEndpoints() throws Exception {
        MockHttpSession session = sessionWithCsrf(2L);

        expectForbidden(get(BUYER_URL).session(session));
        expectForbidden(withCsrf(post(BUYER_URL), session, "{}"));
        expectForbidden(get(BUYER_URL + "/8").session(session));
        expectForbidden(withCsrf(put(BUYER_URL + "/8"), session, "{}"));
        expectForbidden(withCsrf(delete(BUYER_URL + "/8"), session, ""));
        expectForbidden(get(BUYER_URL + "/approved-unread-count").session(session));
        expectForbidden(withCsrf(post(BUYER_URL + "/approved-read"), session, ""));
        expectForbidden(get(ADMIN_URL).session(session));
        expectForbidden(get(ADMIN_URL + "/8").session(session));
        expectForbidden(withCsrf(patch(ADMIN_URL + "/8/audit"), session, "{}"));

        verifyNoInteractions(purchaseDemandService);
    }

    @Test
    void buyerAndAdminCannotCrossRoleBoundaries() throws Exception {
        MockHttpSession buyer = sessionWithCsrf(4L);
        expectForbidden(get(ADMIN_URL).session(buyer));
        expectForbidden(get(ADMIN_URL + "/8").session(buyer));
        expectForbidden(withCsrf(patch(ADMIN_URL + "/8/audit"), buyer, "{}"));

        MockHttpSession admin = sessionWithCsrf(1L);
        expectForbidden(get(BUYER_URL).session(admin));
        expectForbidden(withCsrf(post(BUYER_URL), admin, "{}"));
        expectForbidden(get(BUYER_URL + "/8").session(admin));
        expectForbidden(withCsrf(put(BUYER_URL + "/8"), admin, "{}"));
        expectForbidden(withCsrf(delete(BUYER_URL + "/8"), admin, ""));
        expectForbidden(get(BUYER_URL + "/approved-unread-count").session(admin));
        expectForbidden(withCsrf(post(BUYER_URL + "/approved-read"), admin, ""));

        verifyNoInteractions(purchaseDemandService);
    }

    @Test
    void everyNonGetDemandEndpointRequiresMatchingCsrfToken() throws Exception {
        MockHttpSession buyerMissing = sessionWithUser(4L);
        expectCsrfInvalid(post(BUYER_URL).session(buyerMissing)
                .contentType(MediaType.APPLICATION_JSON).content("{}"));
        expectCsrfInvalid(put(BUYER_URL + "/8").session(buyerMissing)
                .contentType(MediaType.APPLICATION_JSON).content("{}"));
        expectCsrfInvalid(delete(BUYER_URL + "/8").session(buyerMissing));
        expectCsrfInvalid(post(BUYER_URL + "/approved-read").session(buyerMissing));
        MockHttpSession adminMissing = sessionWithUser(1L);
        expectCsrfInvalid(patch(ADMIN_URL + "/8/audit").session(adminMissing)
                .contentType(MediaType.APPLICATION_JSON).content("{}"));

        MockHttpSession buyerWrong = sessionWithCsrf(4L);
        expectCsrfInvalid(post(BUYER_URL).session(buyerWrong)
                .header(CsrfTokenManager.CSRF_HEADER, "wrong-token")
                .contentType(MediaType.APPLICATION_JSON).content("{}"));
        expectCsrfInvalid(put(BUYER_URL + "/8").session(buyerWrong)
                .header(CsrfTokenManager.CSRF_HEADER, "wrong-token")
                .contentType(MediaType.APPLICATION_JSON).content("{}"));
        expectCsrfInvalid(delete(BUYER_URL + "/8").session(buyerWrong)
                .header(CsrfTokenManager.CSRF_HEADER, "wrong-token"));
        expectCsrfInvalid(post(BUYER_URL + "/approved-read").session(buyerWrong)
                .header(CsrfTokenManager.CSRF_HEADER, "wrong-token"));
        MockHttpSession adminWrong = sessionWithCsrf(1L);
        expectCsrfInvalid(patch(ADMIN_URL + "/8/audit").session(adminWrong)
                .header(CsrfTokenManager.CSRF_HEADER, "wrong-token")
                .contentType(MediaType.APPLICATION_JSON).content("{}"));

        verifyNoInteractions(purchaseDemandService);
    }

    @Test
    void malformedJsonMalformedIdAndMissingBodyAreRejectedBeforeService() throws Exception {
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
        MockHttpSession admin = sessionWithCsrf(1L);
        mockMvc.perform(withCsrf(patch(ADMIN_URL + "/not-a-number/audit"), admin, "{}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_REQUEST"));

        verifyNoInteractions(purchaseDemandService);
    }

    @Test
    void demandBusinessErrorsUseUnifiedResponseWithoutLeakingDetails() throws Exception {
        when(purchaseDemandService.createDemand(eq(4L), any(DemandCreateRequest.class)))
                .thenThrow(DemandBusinessException.invalidCategory("采购分类不存在或已停用"));
        when(purchaseDemandService.getBuyerDemandDetail(4L, 999L))
                .thenThrow(DemandBusinessException.demandNotFound());
        when(purchaseDemandService.auditDemand(eq(8L), any(DemandAuditRequest.class)))
                .thenThrow(DemandBusinessException.demandAlreadyAudited());
        MockHttpSession buyer = sessionWithCsrf(4L);
        MockHttpSession admin = sessionWithCsrf(1L);

        mockMvc.perform(withCsrf(post(BUYER_URL), buyer, "{}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.code").value("INVALID_DEMAND_CATEGORY"))
                .andExpect(jsonPath("$.message").value("采购分类不存在或已停用"))
                .andExpect(jsonPath("$.data").doesNotExist());
        mockMvc.perform(get(BUYER_URL + "/999").session(buyer))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("DEMAND_NOT_FOUND"));
        mockMvc.perform(withCsrf(patch(ADMIN_URL + "/8/audit"), admin,
                        "{\"auditStatus\":1}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("DEMAND_ALREADY_AUDITED"));
    }

    @Test
    void controllersDeclareBuyerAndAdminRolesAtClassLevel() {
        RequireRole buyer = BuyerDemandController.class.getAnnotation(RequireRole.class);
        RequireRole admin = AdminDemandController.class.getAnnotation(RequireRole.class);

        assertThat(buyer).isNotNull();
        assertThat(buyer.value()).containsExactly(2);
        assertThat(admin).isNotNull();
        assertThat(admin.value()).containsExactly(3);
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

    private DemandResponse response(Long id, Long buyerId, int auditStatus) {
        LocalDateTime createTime = LocalDateTime.of(2026, 12, 23, 20, 0, 0);
        return new DemandResponse(id, buyerId, 1L, "采购水果", "采购说明",
                new BigDecimal("5.00"), new BigDecimal("2.80"), "广州市天河区",
                LocalDate.of(2027, 1, 10), auditStatus,
                auditStatus == 2 ? "信息不完整" : null,
                createTime, createTime);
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
