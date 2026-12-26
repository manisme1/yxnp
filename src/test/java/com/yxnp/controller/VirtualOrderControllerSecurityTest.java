package com.yxnp.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.yxnp.common.ApiResponse;
import com.yxnp.dto.AdminOrderPageResponse;
import com.yxnp.dto.AdminOrderResponse;
import com.yxnp.dto.OrderCreateRequest;
import com.yxnp.dto.OrderCreateResult;
import com.yxnp.dto.OrderDetailResponse;
import com.yxnp.dto.OrderItemResponse;
import com.yxnp.dto.OrderPageResponse;
import com.yxnp.entity.SysUser;
import com.yxnp.entity.VirtualOrder;
import com.yxnp.entity.VirtualOrderItem;
import com.yxnp.exception.GlobalExceptionHandler;
import com.yxnp.exception.OrderBusinessException;
import com.yxnp.mapper.SysUserMapper;
import com.yxnp.security.AuthInterceptor;
import com.yxnp.security.AuthSessionConstants;
import com.yxnp.security.CsrfInterceptor;
import com.yxnp.security.CsrfTokenManager;
import com.yxnp.service.VirtualOrderService;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.Collections;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

class VirtualOrderControllerSecurityTest {

    private static final String KEY = "a1b2c3d4-e5f6-4a7b-8c9d-0e1f2a3b4c5d";

    private static final String VALID_BODY =
            "{\"supplyInfoId\":1,\"quantity\":20.00,\"contactName\":\"林海\","
                    + "\"contactPhone\":\"13800000004\","
                    + "\"shippingAddress\":\"广东省湛江市赤坎区海田路 88 号\"}";

    private static final String BODY_WITH_CLIENT_IDENTITY_FIELDS =
            "{\"supplyInfoId\":1,\"quantity\":20.00,\"contactName\":\"林海\","
                    + "\"contactPhone\":\"13800000004\","
                    + "\"shippingAddress\":\"广东省湛江市赤坎区海田路 88 号\","
                    + "\"buyerId\":999,\"farmerId\":2,\"orderAmount\":0.01,"
                    + "\"orderStatus\":4,\"payStatus\":1,\"productPrice\":0.01}";

    private VirtualOrderService orderService;

    private SysUserMapper sysUserMapper;

    private CsrfTokenManager csrfTokenManager;

    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        orderService = mock(VirtualOrderService.class);
        sysUserMapper = mock(SysUserMapper.class);
        csrfTokenManager = new CsrfTokenManager();
        ObjectMapper objectMapper = new ObjectMapper();
        CsrfInterceptor csrfInterceptor = new CsrfInterceptor(csrfTokenManager, objectMapper);
        AuthInterceptor authInterceptor = new AuthInterceptor(sysUserMapper, objectMapper);

        when(sysUserMapper.selectCurrentUserById(4L))
                .thenReturn(user(4L, "buyer01", "林海", 2, 1));
        when(sysUserMapper.selectCurrentUserById(2L))
                .thenReturn(user(2L, "farmer01", "陈志强", 1, 1));
        when(sysUserMapper.selectCurrentUserById(1L))
                .thenReturn(user(1L, "admin", "系统管理员", 3, 1));
        when(sysUserMapper.selectCurrentUserById(5L))
                .thenReturn(user(5L, "buyer02", "吴芳", 2, 1));

        mockMvc = MockMvcBuilders.standaloneSetup(new VirtualOrderController(orderService))
                .setControllerAdvice(new GlobalExceptionHandler())
                .addMappedInterceptors(new String[]{"/api/**"}, csrfInterceptor, authInterceptor)
                .build();
        mockMvc.getDispatcherServlet().setDispatchOptionsRequest(true);
    }

    @Test
    void buyerWithSessionAndCsrfCreatesOrderUsingTrustedIdentity() throws Exception {
        when(orderService.createOrder(eq(4L), eq(KEY), any(OrderCreateRequest.class)))
                .thenReturn(OrderCreateResult.created(sampleResponse()));
        MockHttpSession session = buyerSession(4L);

        MvcResult result = mockMvc.perform(post("/api/orders")
                        .session(session)
                        .header(CsrfTokenManager.CSRF_HEADER, csrfOf(session))
                        .header("Idempotency-Key", KEY)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(BODY_WITH_CLIENT_IDENTITY_FIELDS))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.code").value("OK"))
                .andExpect(jsonPath("$.data.orderId").value(88))
                .andExpect(jsonPath("$.data.buyerId").value(4))
                .andExpect(jsonPath("$.data.farmerId").value(2))
                .andExpect(jsonPath("$.data.item.productName").value("徐闻菠萝"))
                .andReturn();

        assertThat(result.getResponse().getContentType()).startsWith("application/json");
        ArgumentCaptor<OrderCreateRequest> requestCaptor =
                ArgumentCaptor.forClass(OrderCreateRequest.class);
        verify(orderService).createOrder(eq(4L), eq(KEY), requestCaptor.capture());
        OrderCreateRequest captured = requestCaptor.getValue();
        assertThat(captured.getSupplyInfoId()).isEqualTo(1L);
        assertThat(captured.getQuantity()).isEqualByComparingTo("20.00");
        assertThat(captured.getContactName()).isEqualTo("林海");
        assertThat(captured.getContactPhone()).isEqualTo("13800000004");
        assertThat(captured.getShippingAddress()).isEqualTo("广东省湛江市赤坎区海田路 88 号");
    }

    @Test
    void replayUsesHttp200InsteadOf201() throws Exception {
        when(orderService.createOrder(eq(4L), eq(KEY), any(OrderCreateRequest.class)))
                .thenReturn(OrderCreateResult.created(sampleResponse()))
                .thenReturn(OrderCreateResult.replayed(sampleResponse()));
        MockHttpSession session = buyerSession(4L);

        mockMvc.perform(post("/api/orders")
                        .session(session)
                        .header(CsrfTokenManager.CSRF_HEADER, csrfOf(session))
                        .header("Idempotency-Key", KEY)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(VALID_BODY))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.message").value("订单创建成功"))
                .andExpect(jsonPath("$.data.orderId").value(88));

        mockMvc.perform(post("/api/orders")
                        .session(session)
                        .header(CsrfTokenManager.CSRF_HEADER, csrfOf(session))
                        .header("Idempotency-Key", KEY)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(VALID_BODY))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.message").value("订单已创建，返回原订单"))
                .andExpect(jsonPath("$.data.orderId").value(88));
    }

    @Test
    void anonymousRequestWithoutCsrfIsRejectedBeforeAuthAndController() throws Exception {
        mockMvc.perform(post("/api/orders")
                        .header("Idempotency-Key", KEY)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(VALID_BODY))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.code").value("CSRF_INVALID"));

        verify(orderService, never()).createOrder(any(), anyString(), any());
        verify(sysUserMapper, never()).selectCurrentUserById(anyLong());
    }

    @Test
    void anonymousRequestWithCsrfTokenIsRejectedByAuthInterceptor() throws Exception {
        MockHttpSession session = csrfOnlySession();

        mockMvc.perform(post("/api/orders")
                        .session(session)
                        .header(CsrfTokenManager.CSRF_HEADER, csrfOf(session))
                        .header("Idempotency-Key", KEY)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(VALID_BODY))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.code").value("UNAUTHENTICATED"));

        verify(orderService, never()).createOrder(any(), anyString(), any());
    }

    @Test
    void authenticatedBuyerWithoutCsrfIsRejectedBeforeController() throws Exception {
        MockHttpSession session = new MockHttpSession();
        session.setAttribute(AuthSessionConstants.AUTH_USER_ID, 4L);

        mockMvc.perform(post("/api/orders")
                        .session(session)
                        .header("Idempotency-Key", KEY)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(VALID_BODY))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("CSRF_INVALID"));

        verify(orderService, never()).createOrder(any(), anyString(), any());
    }

    @Test
    void farmerIsRejectedByRequireRoleBeforeController() throws Exception {
        MockHttpSession session = buyerSession(2L);

        mockMvc.perform(post("/api/orders")
                        .session(session)
                        .header(CsrfTokenManager.CSRF_HEADER, csrfOf(session))
                        .header("Idempotency-Key", KEY)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(VALID_BODY))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"));

        verify(orderService, never()).createOrder(any(), anyString(), any());
    }

    @Test
    void administratorIsRejectedByRequireRoleBeforeController() throws Exception {
        MockHttpSession session = buyerSession(1L);

        mockMvc.perform(post("/api/orders")
                        .session(session)
                        .header(CsrfTokenManager.CSRF_HEADER, csrfOf(session))
                        .header("Idempotency-Key", KEY)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(VALID_BODY))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"));

        verify(orderService, never()).createOrder(any(), anyString(), any());
    }

    @Test
    void disabledBuyerIsRejectedBeforeController() throws Exception {
        SysUser disabled = user(4L, "buyer01", "林海", 2, 0);
        when(sysUserMapper.selectCurrentUserById(4L)).thenReturn(disabled);
        MockHttpSession session = buyerSession(4L);

        mockMvc.perform(post("/api/orders")
                        .session(session)
                        .header(CsrfTokenManager.CSRF_HEADER, csrfOf(session))
                        .header("Idempotency-Key", KEY)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(VALID_BODY))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("ACCOUNT_DISABLED"));

        verify(orderService, never()).createOrder(any(), anyString(), any());
    }

    @Test
    void missingOrInvalidIdempotencyKeyReturnsJson400WithoutInsert() throws Exception {
        MockHttpSession session = buyerSession(4L);
        when(orderService.createOrder(eq(4L), eq(null), any(OrderCreateRequest.class)))
                .thenThrow(OrderBusinessException.badRequest(
                        OrderBusinessException.CODE_IDEMPOTENCY_KEY_REQUIRED,
                        "缺少请求头 Idempotency-Key，需为 UUID"));

        mockMvc.perform(post("/api/orders")
                        .session(session)
                        .header(CsrfTokenManager.CSRF_HEADER, csrfOf(session))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(VALID_BODY))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.code").value("IDEMPOTENCY_KEY_REQUIRED"));
    }

    @Test
    void orderBusinessErrorStatusAndCodeArePreservedByGlobalHandler() throws Exception {
        MockHttpSession session = buyerSession(4L);
        when(orderService.createOrder(eq(4L), eq(KEY), any(OrderCreateRequest.class)))
                .thenThrow(OrderBusinessException.conflict(
                        OrderBusinessException.CODE_IDEMPOTENCY_CONFLICT,
                        "相同 Idempotency-Key 对应的请求内容不一致"));

        mockMvc.perform(post("/api/orders")
                        .session(session)
                        .header(CsrfTokenManager.CSRF_HEADER, csrfOf(session))
                        .header("Idempotency-Key", KEY)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(VALID_BODY))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.code").value("IDEMPOTENCY_CONFLICT"))
                .andExpect(jsonPath("$.data").doesNotExist());
    }

    @Test
    void requestDtoDoesNotExposeServerControlledIdentityOrAmountFields() {
        assertThat(OrderCreateRequest.class.getDeclaredFields())
                .extracting("name")
                .containsExactlyInAnyOrder("supplyInfoId", "quantity", "contactName",
                        "contactPhone", "shippingAddress");
    }

    @Test
    void controllerMethodRequiresBuyerRoleAnnotation() throws Exception {
        com.yxnp.security.RequireRole role = VirtualOrderController.class
                .getMethod("createOrder", com.yxnp.security.LoginUser.class, String.class,
                        OrderCreateRequest.class)
                .getAnnotation(com.yxnp.security.RequireRole.class);
        assertThat(role).isNotNull();
        assertThat(role.value()).containsExactly(2);
    }

    @Test
    void anonymousCannotQueryAnyOrderEndpoint() throws Exception {
        mockMvc.perform(get("/api/orders/my"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHENTICATED"));
        mockMvc.perform(get("/api/orders/farmer"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHENTICATED"));
        mockMvc.perform(get("/api/orders/admin"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/orders/admin/88"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/orders/88"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/orders/farmer/completed-unread-count"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHENTICATED"));
        verifyNoInteractions(orderService);
    }

    @Test
    void buyerListsOwnOrdersUsingSessionIdentityAndGetNeedsNoCsrfHeader() throws Exception {
        when(orderService.getMyOrders(4L, 0, 2, 5, "oldest"))
                .thenReturn(pageResponse());

        mockMvc.perform(get("/api/orders/my")
                        .session(buyerSession(4L))
                        .param("status", "0")
                        .param("page", "2")
                        .param("pageSize", "5")
                        .param("sort", "oldest")
                        .param("buyerId", "999"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.message").value("订单列表查询成功"))
                .andExpect(jsonPath("$.data.total").value(1))
                .andExpect(jsonPath("$.data.page").value(1))
                .andExpect(jsonPath("$.data.pageSize").value(10))
                .andExpect(jsonPath("$.data.records[0].orderId").value(88));

        verify(orderService).getMyOrders(4L, 0, 2, 5, "oldest");
    }

    @Test
    void farmerAndAdminListQueriesUseSessionIdentity() throws Exception {
        when(orderService.getFarmerOrders(2L, null, 1, 10, null)).thenReturn(pageResponse());
        when(orderService.getAdminOrders(1L, 2, "YXNP", 7L, 9L, 1,
                "2026-12-01", "2026-12-21", 1, 10, "newest"))
                .thenReturn(adminPageResponse());

        mockMvc.perform(get("/api/orders/farmer").session(buyerSession(2L)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.message").value("农户订单列表查询成功"));
        mockMvc.perform(get("/api/orders/admin").session(buyerSession(1L))
                        .param("status", "2")
                        .param("orderNo", "YXNP")
                        .param("buyerId", "7")
                        .param("farmerId", "9")
                        .param("payStatus", "1")
                        .param("startTime", "2026-12-01")
                        .param("endTime", "2026-12-21")
                        .param("page", "1")
                        .param("pageSize", "10")
                        .param("sort", "newest"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.message").value("管理员订单列表查询成功"))
                .andExpect(jsonPath("$.data.records[0].buyerName").value("林海"))
                .andExpect(jsonPath("$.data.records[0].farmerName").value("陈志强"));

        verify(orderService).getFarmerOrders(2L, null, 1, 10, null);
        verify(orderService).getAdminOrders(1L, 2, "YXNP", 7L, 9L, 1,
                "2026-12-01", "2026-12-21", 1, 10, "newest");
    }

    @Test
    void farmerReadsCompletedUnreadAndMarksItReadUsingSessionIdentity() throws Exception {
        when(orderService.getFarmerCompletedUnreadCount(2L)).thenReturn(3L);
        MockHttpSession farmer = buyerSession(2L);

        mockMvc.perform(get("/api/orders/farmer/completed-unread-count").session(farmer)
                        .param("farmerId", "999"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.message").value("农户已完成订单未读数量查询成功"))
                .andExpect(jsonPath("$.data.unreadCount").value(3));

        mockMvc.perform(post("/api/orders/farmer/completed-read").session(farmer))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("CSRF_INVALID"));
        verify(orderService, never()).markFarmerCompletedUnreadAsRead(anyLong());

        mockMvc.perform(post("/api/orders/farmer/completed-read").session(farmer)
                        .header(CsrfTokenManager.CSRF_HEADER, csrfOf(farmer)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.message").value("农户已完成订单提示已读"))
                .andExpect(jsonPath("$.data").doesNotExist());
        verify(orderService).getFarmerCompletedUnreadCount(2L);
        verify(orderService).markFarmerCompletedUnreadAsRead(2L);
        verify(orderService, never()).getFarmerCompletedUnreadCount(999L);
    }

    @Test
    void queryEndpointsRejectWrongRolesBeforeCallingService() throws Exception {
        mockMvc.perform(get("/api/orders/my").session(buyerSession(2L)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"));
        mockMvc.perform(get("/api/orders/farmer").session(buyerSession(4L)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"));
        mockMvc.perform(get("/api/orders/admin").session(buyerSession(4L)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"));
        mockMvc.perform(get("/api/orders/admin/88").session(buyerSession(4L)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"));
        mockMvc.perform(get("/api/orders/farmer/completed-unread-count")
                        .session(buyerSession(4L)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"));
        verifyNoInteractions(orderService);
    }

    @Test
    void detailEndpointUsesVerbatimOrderIdAndTrustedSessionUser() throws Exception {
        when(orderService.getOrderDetail(4L, 88L)).thenReturn(sampleResponse());

        mockMvc.perform(get("/api/orders/88")
                        .session(buyerSession(4L))
                        .param("buyerId", "999"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.message").value("订单详情查询成功"))
                .andExpect(jsonPath("$.data.orderId").value(88))
                .andExpect(jsonPath("$.data.buyerId").value(4));

        verify(orderService).getOrderDetail(4L, 88L);
        verify(orderService, never()).getOrderDetail(999L, 88L);
    }

    @Test
    void adminAndFarmerCanReachDetailEndpointButBuyerCannotConfirm() throws Exception {
        when(orderService.getOrderDetail(1L, 88L)).thenReturn(sampleResponse());
        when(orderService.getOrderDetail(2L, 88L)).thenReturn(sampleResponse());
        mockMvc.perform(get("/api/orders/88").session(buyerSession(1L)))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/orders/88").session(buyerSession(2L)))
                .andExpect(status().isOk());

        MockHttpSession buyer = buyerSession(4L);
        mockMvc.perform(post("/api/orders/88/confirm")
                        .session(buyer)
                        .header(CsrfTokenManager.CSRF_HEADER, csrfOf(buyer)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"));
        verify(orderService, never()).confirmOrder(anyLong(), anyLong());
    }

    @Test
    void farmerConfirmRequiresCsrfBeforeController() throws Exception {
        MockHttpSession farmer = buyerSession(2L);
        mockMvc.perform(post("/api/orders/88/confirm").session(farmer))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("CSRF_INVALID"));
        verifyNoInteractions(orderService);
    }

    @Test
    void farmerConfirmsOwnOrderUsingSessionUserAndCsrf() throws Exception {
        when(orderService.confirmOrder(2L, 88L)).thenReturn(sampleResponse());
        MockHttpSession farmer = buyerSession(2L);

        mockMvc.perform(post("/api/orders/88/confirm")
                        .session(farmer)
                        .header(CsrfTokenManager.CSRF_HEADER, csrfOf(farmer))
                        .param("farmerId", "1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.message").value("订单确认成功"))
                .andExpect(jsonPath("$.data.orderId").value(88));

        verify(orderService).confirmOrder(2L, 88L);
        verify(orderService, never()).confirmOrder(1L, 88L);
    }

    @Test
    void queryBusinessErrorsRemainJsonAndDoNotBecomeHttp200() throws Exception {
        when(orderService.getMyOrders(4L, null, 0, 10, null))
                .thenThrow(OrderBusinessException.badRequest(
                        "INVALID_REQUEST", "页码必须大于等于 1"));

        mockMvc.perform(get("/api/orders/my")
                        .session(buyerSession(4L))
                        .param("page", "0"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.code").value("INVALID_REQUEST"));
    }

    @Test
    void adminListRejectsMalformedDateAndQueryConversionAsJson400() throws Exception {
        when(orderService.getAdminOrders(1L, null, null, null, null, null,
                "2026-02-30", null, 1, 10, null))
                .thenThrow(OrderBusinessException.badRequest("INVALID_REQUEST",
                        "开始日期格式必须为 yyyy-MM-dd"));

        mockMvc.perform(get("/api/orders/admin")
                        .session(buyerSession(1L))
                        .param("startTime", "2026-02-30"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.code").value("INVALID_REQUEST"));

        mockMvc.perform(get("/api/orders/admin")
                        .session(buyerSession(1L))
                        .param("buyerId", "abc"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.code").value("INVALID_REQUEST"));
        // 日期错误请求确实调用了 Service 并由业务异常转为 400；buyerId=abc 在
        // Spring 参数转换阶段就被拒绝，不应产生第二次 Service 调用。
        verify(orderService, times(1)).getAdminOrders(anyLong(), any(), any(), any(), any(),
                any(), any(), any(), anyInt(), anyInt(), any());
    }

    @Test
    void adminDetailRequiresAdminAndSerializesDisplayNames() throws Exception {
        when(orderService.getAdminOrderDetail(1L, 88L)).thenReturn(adminResponse());

        mockMvc.perform(get("/api/orders/admin/88").session(buyerSession(1L)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.message").value("管理员订单详情查询成功"))
                .andExpect(jsonPath("$.data.orderId").value(88))
                .andExpect(jsonPath("$.data.buyerName").value("林海"))
                .andExpect(jsonPath("$.data.farmerName").value("陈志强"))
                .andExpect(jsonPath("$.data.item.productName").value("徐闻菠萝"));

        mockMvc.perform(get("/api/orders/admin/88").session(buyerSession(4L)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"));
        verify(orderService).getAdminOrderDetail(1L, 88L);
        verify(orderService, never()).getAdminOrderDetail(eq(4L), anyLong());
    }

    @Test
    void securityErrorBodiesDoNotExposeSessionIdOrServerDetails() throws Exception {
        MockHttpSession session = csrfOnlySession();
        MvcResult result = mockMvc.perform(post("/api/orders")
                        .session(session)
                        .header(CsrfTokenManager.CSRF_HEADER, csrfOf(session))
                        .header("Idempotency-Key", KEY)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(VALID_BODY))
                .andExpect(status().isUnauthorized())
                .andReturn();
        String body = result.getResponse().getContentAsString(StandardCharsets.UTF_8);
        assertThat(body).doesNotContain(session.getId(), "password", "SQL", "jdbc:", "Exception");
        assertThat(new ObjectMapper().readTree(body).get("data").isNull()).isTrue();
    }

    @Test
    void farmerShippingListRequiresFarmerRoleAndUsesSessionIdentity() throws Exception {
        when(orderService.getFarmerShippingOrders(2L, 1, 10, null))
                .thenReturn(pageResponse());

        mockMvc.perform(get("/api/orders/farmer/shipping")
                        .session(buyerSession(2L)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.message").value("农户待发货订单查询成功"))
                .andExpect(jsonPath("$.data.total").value(1));

        mockMvc.perform(get("/api/orders/farmer/shipping")
                        .session(buyerSession(4L)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"));

        verify(orderService).getFarmerShippingOrders(2L, 1, 10, null);
        verify(orderService, never()).getFarmerShippingOrders(eq(4L), anyInt(), anyInt(), any());
    }

    @Test
    void buyerShippedListRequiresBuyerRoleAndUsesSessionIdentity() throws Exception {
        when(orderService.getBuyerShippedOrders(4L, 1, 10, null))
                .thenReturn(pageResponse());

        mockMvc.perform(get("/api/orders/my/shipped")
                        .session(buyerSession(4L)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.message").value("采购商已发货订单查询成功"))
                .andExpect(jsonPath("$.data.total").value(1));

        mockMvc.perform(get("/api/orders/my/shipped")
                        .session(buyerSession(2L)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"));

        verify(orderService).getBuyerShippedOrders(4L, 1, 10, null);
        verify(orderService, never()).getBuyerShippedOrders(eq(2L), anyInt(), anyInt(), any());
    }

    @Test
    void farmerShipsWithSessionAndCsrfAndBuyerIsRejected() throws Exception {
        when(orderService.shipOrder(2L, 88L)).thenReturn(sampleResponse());
        MockHttpSession farmer = buyerSession(2L);
        MockHttpSession buyer = buyerSession(4L);

        mockMvc.perform(post("/api/orders/88/ship")
                        .session(farmer)
                        .header(CsrfTokenManager.CSRF_HEADER, csrfOf(farmer)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.message").value("订单发货成功"))
                .andExpect(jsonPath("$.data.orderId").value(88));

        mockMvc.perform(post("/api/orders/88/ship")
                        .session(buyer)
                        .header(CsrfTokenManager.CSRF_HEADER, csrfOf(buyer)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"));

        verify(orderService).shipOrder(2L, 88L);
        verify(orderService, never()).shipOrder(4L, 88L);
    }

    @Test
    void buyerReceivesWithSessionAndCsrfAndFarmerIsRejected() throws Exception {
        when(orderService.receiveOrder(4L, 88L)).thenReturn(sampleResponse());
        MockHttpSession buyer = buyerSession(4L);
        MockHttpSession farmer = buyerSession(2L);

        mockMvc.perform(post("/api/orders/88/receive")
                        .session(buyer)
                        .header(CsrfTokenManager.CSRF_HEADER, csrfOf(buyer)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.message").value("订单收货成功"))
                .andExpect(jsonPath("$.data.orderId").value(88));

        mockMvc.perform(post("/api/orders/88/receive")
                        .session(farmer)
                        .header(CsrfTokenManager.CSRF_HEADER, csrfOf(farmer)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"));

        verify(orderService).receiveOrder(4L, 88L);
        verify(orderService, never()).receiveOrder(2L, 88L);
    }

    @Test
    void buyerPaysConfirmedOrderUsingSessionIdentityAndCsrf() throws Exception {
        when(orderService.payOrder(4L, 88L)).thenReturn(paidResponse());
        MockHttpSession buyer = buyerSession(4L);

        mockMvc.perform(post("/api/orders/88/pay")
                        .session(buyer)
                        .header(CsrfTokenManager.CSRF_HEADER, csrfOf(buyer))
                        .param("buyerId", "999"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.message").value("订单支付成功"))
                .andExpect(jsonPath("$.data.orderId").value(88))
                .andExpect(jsonPath("$.data.orderStatus").value(2))
                .andExpect(jsonPath("$.data.payStatus").value(1))
                .andExpect(jsonPath("$.data.payMethod").value("SIMULATED"))
                .andExpect(jsonPath("$.data.payTime").isNotEmpty());

        verify(orderService).payOrder(4L, 88L);
        verify(orderService, never()).payOrder(eq(999L), anyLong());
    }

    @Test
    void paymentEndpointRejectsAnonymousFarmerAndAdministrator() throws Exception {
        MockHttpSession anonymous = csrfOnlySession();
        mockMvc.perform(post("/api/orders/88/pay")
                        .session(anonymous)
                        .header(CsrfTokenManager.CSRF_HEADER, csrfOf(anonymous)))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHENTICATED"));

        MockHttpSession farmer = buyerSession(2L);
        mockMvc.perform(post("/api/orders/88/pay")
                        .session(farmer)
                        .header(CsrfTokenManager.CSRF_HEADER, csrfOf(farmer)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"));

        MockHttpSession admin = buyerSession(1L);
        mockMvc.perform(post("/api/orders/88/pay")
                        .session(admin)
                        .header(CsrfTokenManager.CSRF_HEADER, csrfOf(admin)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"));

        verifyNoInteractions(orderService);
    }

    @Test
    void buyerPaymentWithoutCsrfIsRejectedBeforeController() throws Exception {
        mockMvc.perform(post("/api/orders/88/pay").session(buyerSession(4L)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("CSRF_INVALID"));

        verifyNoInteractions(orderService);
    }

    @Test
    void paymentEndpointIsPostOnlyAndRequiresBuyerRole() throws Exception {
        java.lang.reflect.Method method = VirtualOrderController.class.getMethod(
                "payOrder", com.yxnp.security.LoginUser.class, Long.class);
        com.yxnp.security.RequireRole role = method.getAnnotation(
                com.yxnp.security.RequireRole.class);

        assertThat(method.getAnnotation(org.springframework.web.bind.annotation.PostMapping.class)
                .value()).containsExactly("/{orderId}/pay");
        assertThat(role).isNotNull();
        assertThat(role.value()).containsExactly(2);
        assertThat(method.getParameterCount()).isEqualTo(2);
    }

    @Test
    void paymentConflictPreservesHttp409Json() throws Exception {
        when(orderService.payOrder(4L, 88L))
                .thenThrow(OrderBusinessException.orderAlreadyPaid());
        MockHttpSession buyer = buyerSession(4L);

        mockMvc.perform(post("/api/orders/88/pay")
                        .session(buyer)
                        .header(CsrfTokenManager.CSRF_HEADER, csrfOf(buyer)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.code").value("ORDER_ALREADY_PAID"));
    }

    @Test
    void shipAndReceiveAreRejectedWithoutCsrfBeforeController() throws Exception {
        mockMvc.perform(post("/api/orders/88/ship")
                        .session(buyerSession(2L)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("CSRF_INVALID"));
        mockMvc.perform(post("/api/orders/88/receive")
                        .session(buyerSession(4L)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("CSRF_INVALID"));
        verifyNoInteractions(orderService);
    }

    @Test
    void shipmentConflictBusinessErrorKeepsHttp409Json() throws Exception {
        when(orderService.shipOrder(2L, 88L)).thenThrow(
                OrderBusinessException.conflict("ORDER_ALREADY_SHIPPED",
                        "订单已发货，请勿重复发货"));
        MockHttpSession farmer = buyerSession(2L);

        mockMvc.perform(post("/api/orders/88/ship")
                        .session(farmer)
                        .header(CsrfTokenManager.CSRF_HEADER, csrfOf(farmer)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.code").value("ORDER_ALREADY_SHIPPED"));
    }

    private MockHttpSession buyerSession(Long userId) {
        MockHttpSession session = new MockHttpSession();
        session.setAttribute(AuthSessionConstants.AUTH_USER_ID, userId);
        csrfTokenManager.getOrCreateToken(session);
        return session;
    }

    private MockHttpSession csrfOnlySession() {
        MockHttpSession session = new MockHttpSession();
        csrfTokenManager.getOrCreateToken(session);
        return session;
    }

    private String csrfOf(MockHttpSession session) {
        return (String) session.getAttribute(AuthSessionConstants.AUTH_CSRF_TOKEN);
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

    private OrderDetailResponse sampleResponse() {
        LocalDateTime now = LocalDateTime.of(2026, 12, 22, 14, 0, 0);
        VirtualOrder order = new VirtualOrder();
        order.setId(88L);
        order.setOrderNo("YXNPFF072D2A9CE5130BCC9741B1C129");
        order.setSupplyInfoId(1L);
        order.setBuyerId(4L);
        order.setFarmerId(2L);
        order.setOrderAmount(new BigDecimal("76.00"));
        order.setOrderStatus(0);
        order.setPayStatus(0);
        order.setPayMethod("SIMULATED");
        order.setContactName("林海");
        order.setContactPhone("13800000004");
        order.setShippingAddress("广东省湛江市赤坎区海田路 88 号");
        order.setCreateTime(now);
        order.setUpdateTime(now);
        VirtualOrderItem item = new VirtualOrderItem();
        item.setId(99L);
        item.setOrderId(88L);
        item.setSupplyInfoId(1L);
        item.setProductName("徐闻菠萝");
        item.setProductPrice(new BigDecimal("3.80"));
        item.setQuantity(new BigDecimal("20.00"));
        item.setUnit("斤");
        item.setSubtotal(new BigDecimal("76.00"));
        item.setCreateTime(now);
        OrderItemResponse itemResponse = OrderItemResponse.from(item);
        return new OrderDetailResponse(88L, order.getOrderNo(), 1L, 4L, 2L,
                new BigDecimal("76.00"), 0, 0, "SIMULATED", null, "林海",
                "13800000004", "广东省湛江市赤坎区海田路 88 号", null, null,
                now, now, itemResponse);
    }

    private OrderDetailResponse paidResponse() {
        OrderDetailResponse base = sampleResponse();
        LocalDateTime paidAt = LocalDateTime.of(2026, 12, 22, 14, 5, 0);
        return new OrderDetailResponse(base.getOrderId(), base.getOrderNo(),
                base.getSupplyInfoId(), base.getBuyerId(), base.getFarmerId(),
                base.getOrderAmount(), 2, 1, "SIMULATED", paidAt,
                base.getContactName(), base.getContactPhone(), base.getShippingAddress(),
                null, null, base.getCreateTime(), base.getUpdateTime(), base.getItem());
    }

    private OrderPageResponse pageResponse() {
        return new OrderPageResponse(Collections.singletonList(sampleResponse()), 1L, 1, 10);
    }

    private AdminOrderResponse adminResponse() {
        return new AdminOrderResponse(sampleResponse(), "林海", "陈志强");
    }

    private AdminOrderPageResponse adminPageResponse() {
        return new AdminOrderPageResponse(Collections.singletonList(adminResponse()), 1L, 1, 10);
    }
}
