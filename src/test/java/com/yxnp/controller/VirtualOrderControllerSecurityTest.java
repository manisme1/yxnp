package com.yxnp.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.yxnp.common.ApiResponse;
import com.yxnp.dto.OrderCreateRequest;
import com.yxnp.dto.OrderCreateResult;
import com.yxnp.dto.OrderDetailResponse;
import com.yxnp.dto.OrderItemResponse;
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
}
