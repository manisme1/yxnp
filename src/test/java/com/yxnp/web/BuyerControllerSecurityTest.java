package com.yxnp.web;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.yxnp.common.ApiResponse;
import com.yxnp.controller.BuyerCartController;
import com.yxnp.controller.BuyerSupplyController;
import com.yxnp.dto.BuyerCartResponse;
import com.yxnp.dto.CartCheckoutRequest;
import com.yxnp.dto.CartCheckoutResponse;
import com.yxnp.entity.SysUser;
import com.yxnp.exception.GlobalExceptionHandler;
import com.yxnp.mapper.SysUserMapper;
import com.yxnp.security.AuthInterceptor;
import com.yxnp.security.AuthSessionConstants;
import com.yxnp.security.CsrfInterceptor;
import com.yxnp.security.CsrfTokenManager;
import com.yxnp.service.BuyerCartService;
import com.yxnp.service.BuyerSupplyService;
import java.math.BigDecimal;
import java.util.Collections;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

/**
 * 采购商新接口的纯 MockMvc 权限、Session 身份和 CSRF 测试，不加载 Spring/MySQL。
 */
class BuyerControllerSecurityTest {

    private static final String SUPPLIES_URL = "/api/buyer/supplies";
    private static final String SUPPLIES_DETAIL_URL = "/api/buyer/supplies/5";
    private static final String CART_URL = "/api/buyer/cart";
    private static final String CART_ITEMS_URL = "/api/buyer/cart/items";
    private static final String CHECKOUT_URL = "/api/buyer/cart/checkout";
    private static final String UUID = "11111111-1111-4111-8111-111111111111";

    private BuyerSupplyService supplyService;

    private BuyerCartService cartService;

    private SysUserMapper sysUserMapper;

    private CsrfTokenManager csrfTokenManager;

    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        supplyService = mock(BuyerSupplyService.class);
        cartService = mock(BuyerCartService.class);
        sysUserMapper = mock(SysUserMapper.class);
        csrfTokenManager = new CsrfTokenManager();
        when(sysUserMapper.selectCurrentUserById(1L)).thenReturn(user(1L, 3, 1));
        when(sysUserMapper.selectCurrentUserById(2L)).thenReturn(user(2L, 1, 1));
        when(sysUserMapper.selectCurrentUserById(4L)).thenReturn(user(4L, 2, 1));
        ObjectMapper objectMapper = new ObjectMapper();
        mockMvc = MockMvcBuilders.standaloneSetup(
                        new BuyerSupplyController(supplyService),
                        new BuyerCartController(cartService))
                .setControllerAdvice(new GlobalExceptionHandler())
                .addMappedInterceptors(new String[]{"/api/**"},
                        new CsrfInterceptor(csrfTokenManager, objectMapper),
                        new AuthInterceptor(sysUserMapper, objectMapper))
                .build();
    }

    @Test
    void buyerListUsesSessionUserAndPassesFilters() throws Exception {
        when(supplyService.getBuyerSupplies(4L, " 菠萝 ", 2L, "desc", 2, 20)).thenReturn(null);
        mockMvc.perform(get(SUPPLIES_URL).session(sessionWithUser(4L))
                        .param("keyword", " 菠萝 ").param("categoryId", "2")
                        .param("sortPrice", "desc").param("page", "2").param("pageSize", "20"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true));
        verify(supplyService).getBuyerSupplies(4L, " 菠萝 ", 2L, "desc", 2, 20);
    }

    @Test
    void anonymousAndNonBuyerCannotUseBuyerBrowse() throws Exception {
        mockMvc.perform(get(SUPPLIES_URL)).andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHENTICATED"));
        mockMvc.perform(get(SUPPLIES_URL).session(sessionWithUser(2L)))
                .andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("FORBIDDEN"));
        mockMvc.perform(get(SUPPLIES_DETAIL_URL).session(sessionWithUser(1L)))
                .andExpect(status().isForbidden());
        verifyNoInteractions(supplyService);
    }

    @Test
    void buyerDetailUsesSessionUserNotClientId() throws Exception {
        when(supplyService.getBuyerSupplyDetail(4L, 5L)).thenReturn(null);
        mockMvc.perform(get(SUPPLIES_DETAIL_URL).session(sessionWithUser(4L)).param("userId", "1"))
                .andExpect(status().isOk());
        verify(supplyService).getBuyerSupplyDetail(4L, 5L);
        verify(supplyService, never()).getBuyerSupplyDetail(eq(1L), any());
    }

    @Test
    void cartReadAndMutationUseSessionUser() throws Exception {
        BuyerCartResponse empty = new BuyerCartResponse(Collections.emptyList(),
                BigDecimal.ZERO.setScale(2));
        when(cartService.getCart(eq(4L), any(MockHttpSession.class))).thenReturn(empty);
        when(cartService.addItem(eq(4L), any(MockHttpSession.class), any())).thenReturn(empty);

        MockHttpSession session = sessionWithCsrf(4L);
        mockMvc.perform(get(CART_URL).session(session)).andExpect(status().isOk());
        mockMvc.perform(post(CART_ITEMS_URL).session(session)
                        .header(CsrfTokenManager.CSRF_HEADER, csrfOf(session))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"supplyInfoId\":5,\"quantity\":2}"))
                .andExpect(status().isOk());
        verify(cartService).addItem(eq(4L), any(MockHttpSession.class), any());
    }

    @Test
    void cartMutationsWithoutCsrfAreRejectedBeforeService() throws Exception {
        MockHttpSession session = sessionWithUser(4L);
        mockMvc.perform(post(CART_ITEMS_URL).session(session)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"supplyInfoId\":5,\"quantity\":2}"))
                .andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("CSRF_INVALID"));
        mockMvc.perform(put(CART_ITEMS_URL + "/5").session(session)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"quantity\":3}"))
                .andExpect(status().isForbidden());
        mockMvc.perform(delete(CART_ITEMS_URL + "/5").session(session))
                .andExpect(status().isForbidden());
        mockMvc.perform(delete(CART_URL).session(session)).andExpect(status().isForbidden());
        mockMvc.perform(post(CHECKOUT_URL).session(session).header("Idempotency-Key", UUID)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"contactName\":\"张三\",\"contactPhone\":\"13800000004\","
                                + "\"shippingAddress\":\"徐闻\"}"))
                .andExpect(status().isForbidden());
        verifyNoInteractions(cartService);
    }

    @Test
    void farmerAdminAndAnonymousCannotAccessCart() throws Exception {
        mockMvc.perform(get(CART_URL)).andExpect(status().isUnauthorized());
        mockMvc.perform(get(CART_URL).session(sessionWithUser(2L)))
                .andExpect(status().isForbidden());
        mockMvc.perform(get(CART_URL).session(sessionWithUser(1L)))
                .andExpect(status().isForbidden());
        verifyNoInteractions(cartService);
    }

    @Test
    void disabledBuyerIsRejectedByAuthInterceptor() throws Exception {
        when(sysUserMapper.selectCurrentUserById(5L)).thenReturn(user(5L, 2, 0));
        mockMvc.perform(get(CART_URL).session(sessionWithUser(5L)))
                .andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("ACCOUNT_DISABLED"));
        verifyNoInteractions(cartService);
    }

    @Test
    void checkoutPassesHeaderBodyAndSessionUser() throws Exception {
        CartCheckoutResponse response = new CartCheckoutResponse(Collections.emptyList(), 0, 0,
                new BuyerCartResponse(Collections.emptyList(), BigDecimal.ZERO.setScale(2)));
        when(cartService.checkout(eq(4L), any(MockHttpSession.class), eq(UUID), any()))
                .thenReturn(response);
        MockHttpSession session = sessionWithCsrf(4L);
        mockMvc.perform(post(CHECKOUT_URL).session(session)
                        .header(CsrfTokenManager.CSRF_HEADER, csrfOf(session))
                        .header("Idempotency-Key", UUID)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"contactName\":\"张三\",\"contactPhone\":\"13800000004\","
                                + "\"shippingAddress\":\"广东省徐闻县\"}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.success").value(true));
        verify(cartService).checkout(eq(4L), any(MockHttpSession.class), eq(UUID),
                any(CartCheckoutRequest.class));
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

    private SysUser user(Long id, int role, int status) {
        SysUser user = new SysUser();
        user.setId(id);
        user.setUsername("user" + id);
        user.setRealName("测试用户");
        user.setRole(role);
        user.setStatus(status);
        return user;
    }
}
