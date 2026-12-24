package com.yxnp.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.model;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.view;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.yxnp.controller.BuyerPageController;
import com.yxnp.entity.SysUser;
import com.yxnp.mapper.SysUserMapper;
import com.yxnp.security.AuthInterceptor;
import com.yxnp.security.AuthSessionConstants;
import com.yxnp.security.CsrfInterceptor;
import com.yxnp.security.CsrfTokenManager;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.ClassPathResource;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.util.StreamUtils;
import org.springframework.web.servlet.View;
import org.springframework.web.servlet.ViewResolver;

/**
 * 第十阶段采购商页面路由、角色权限、模板资源和前端调用的纯 MockMvc 测试。
 * 不加载 Spring Boot，也不连接数据库。
 */
class BuyerPageControllerSecurityTest {

    private static final String[][] PAGES = {
            {"/buyer", "buyer/home"},
            {"/buyer/supplies", "buyer/supplies"},
            {"/buyer/supplies/15", "buyer/supply-detail"},
            {"/buyer/cart", "buyer/cart"},
            {"/buyer/orders", "buyer/orders"},
            {"/buyer/orders/27", "buyer/order-detail"},
            {"/buyer/messages", "buyer/messages"},
            {"/buyer/demands", "buyer/demands"},
            {"/buyer/profile", "buyer/profile"}
    };

    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        SysUserMapper sysUserMapper = mock(SysUserMapper.class);
        when(sysUserMapper.selectCurrentUserById(1L))
                .thenReturn(user(1L, "admin", "系统管理员", 3, 1));
        when(sysUserMapper.selectCurrentUserById(4L))
                .thenReturn(user(4L, "buyer01", "林海", 2, 1));
        when(sysUserMapper.selectCurrentUserById(2L))
                .thenReturn(user(2L, "farmer01", "陈志强", 1, 1));

        ObjectMapper objectMapper = new ObjectMapper();
        ViewResolver stubResolver = (viewName, locale) -> new View() {
            @Override
            public String getContentType() {
                return "text/html;charset=UTF-8";
            }

            @Override
            public void render(Map<String, ?> model, HttpServletRequest request,
                               HttpServletResponse response) {
                // 仅验证路由和视图名，实际模板渲染由 BuyerTemplateRenderingTest 负责。
            }
        };
        mockMvc = MockMvcBuilders.standaloneSetup(new BuyerPageController())
                .setViewResolvers(stubResolver)
                .addMappedInterceptors(new String[]{"/api/**", "/buyer/**"},
                        new CsrfInterceptor(new CsrfTokenManager(), objectMapper),
                        new AuthInterceptor(sysUserMapper, objectMapper))
                .build();
    }

    @Test
    void buyerCanOpenEveryBuyerPageAndDetailRoutesExposeIds() throws Exception {
        for (String[] page : PAGES) {
            mockMvc.perform(get(page[0]).session(sessionWithUser(4L)))
                    .andExpect(status().isOk())
                    .andExpect(view().name(page[1]));
        }
        mockMvc.perform(get("/buyer/supplies/15").session(sessionWithUser(4L)))
                .andExpect(model().attribute("supplyId", 15L));
        mockMvc.perform(get("/buyer/orders/27").session(sessionWithUser(4L)))
                .andExpect(model().attribute("orderId", 27L));
    }

    @Test
    void anonymousVisitorsAreRedirectedToLoginForEveryBuyerPage() throws Exception {
        for (String[] page : PAGES) {
            mockMvc.perform(get(page[0]))
                    .andExpect(status().is3xxRedirection())
                    .andExpect(redirectedUrl("/login"));
        }
    }

    @Test
    void farmerAndAdministratorAreRedirectedToForbiddenPage() throws Exception {
        for (String[] page : PAGES) {
            mockMvc.perform(get(page[0]).session(sessionWithUser(2L)))
                    .andExpect(status().is3xxRedirection())
                    .andExpect(redirectedUrl("/forbidden"));
            mockMvc.perform(get(page[0]).session(sessionWithUser(1L)))
                    .andExpect(status().is3xxRedirection())
                    .andExpect(redirectedUrl("/forbidden"));
        }
    }

    @Test
    void templatesUseCommonLayoutBuyerNavigationAndTheirOwnScripts() throws Exception {
        String[][] templates = {
                {"buyer/home", "/js/common.js"},
                {"buyer/supplies", "/js/buyer-supplies.js"},
                {"buyer/supply-detail", "/js/buyer-supply-detail.js"},
                {"buyer/cart", "/js/buyer-cart.js"},
                {"buyer/orders", "/js/buyer-orders.js"},
                {"buyer/order-detail", "/js/buyer-order-detail.js"},
                {"buyer/messages", "/js/buyer-messages.js"},
                {"buyer/demands", "/js/buyer-demands.js"},
                {"buyer/profile", "/js/buyer-profile.js"}
        };
        for (String[] template : templates) {
            String html = readResource("templates/" + template[0] + ".html");
            assertThat(html).as(template[0]).contains(
                    "th:replace=\"~{/fragments/common :: siteHeader}\"",
                    "th:replace=\"~{/fragments/common :: buyerNav}\"",
                    "th:replace=\"~{/fragments/common :: siteFooter}\"",
                    "/css/app.css", "/css/buyer.css", "/js/common.js", template[1]);
            assertThat(html).as(template[0]).doesNotContain("innerHTML", "th:utext", "onclick=");
            if (!"buyer/home".equals(template[0])) {
                assertThat(html).as(template[0]).contains("/js/buyer-common.js");
            }
        }

        String home = readResource("templates/buyer/home.html");
        assertThat(home).contains(
                "th:href=\"@{/buyer/supplies}\"", "th:href=\"@{/buyer/cart}\"",
                "th:href=\"@{/buyer/orders}\"", "th:href=\"@{/buyer/messages}\"",
                "th:href=\"@{/buyer/demands}\"", "th:href=\"@{/buyer/profile}\"");
        String supplies = readResource("templates/buyer/supplies.html");
        assertThat(supplies).contains("supply-filter-form", "supply-list", "supply-pagination");
        String details = readResource("templates/buyer/supply-detail.html");
        assertThat(details).contains("th:attr=\"data-supply-id=${supplyId}\"", "add-cart-form");
        String orderDetail = readResource("templates/buyer/order-detail.html");
        assertThat(orderDetail).contains("th:attr=\"data-order-id=${orderId}\"", "order-detail-pay-button");
        String messages = readResource("templates/buyer/messages.html");
        assertThat(messages).contains("message-create-form", "message-supply-id", "message-content");
        String demands = readResource("templates/buyer/demands.html");
        assertThat(demands).contains("demand-form", "demand-category", "demand-list");
        String profile = readResource("templates/buyer/profile.html");
        assertThat(profile).contains("profile-form", "profile-real-name", "password-form",
                "password-old", "password-new", "password-confirm");
    }

    @Test
    void scriptsReuseSharedRequestHelperAndExpectedEndpoints() throws Exception {
        String common = readResource("static/js/buyer-common.js");
        assertThat(common).contains("window.BuyerUi", "var api = window.Yxnp;",
                "api.requestJson",
                "/api/categories/enabled", "newIdempotencyKey", "renderPagination",
                "401", "/login", "textContent");
        assertThat(common).doesNotContain("innerHTML", "eval(");

        assertScript("buyer-supplies.js", "/api/buyer/supplies", "/api/buyer/cart/items",
                "/buyer/supplies/", "/buyer/messages?supplyId=");
        assertScript("buyer-supply-detail.js", "/api/buyer/supplies/", "/api/buyer/cart/items");
        assertScript("buyer-cart.js", "/api/buyer/cart", "/api/buyer/cart/checkout",
                "Idempotency-Key", "/api/buyer/cart/items/");
        assertScript("buyer-orders.js", "/api/orders/my", "/pay", "/receive", "order.orderId");
        assertScript("buyer-order-detail.js", "/api/orders/", "/pay", "/receive");
        assertScript("buyer-messages.js", "/api/buyer/consult-messages", "isRead", "replyContent");
        assertScript("buyer-demands.js", "/api/buyer/demands", "loadEnabledCategories");
        assertScript("buyer-profile.js", "/api/auth/profile", "/api/auth/password", "/login");
    }

    private void assertScript(String name, String... snippets) throws Exception {
        String script = readResource("static/js/" + name);
        assertThat(script).as(name).contains(snippets);
        assertThat(script).as(name).doesNotContain("innerHTML", "eval(", "document.write");
    }

    private MockHttpSession sessionWithUser(Long userId) {
        MockHttpSession session = new MockHttpSession();
        session.setAttribute(AuthSessionConstants.AUTH_USER_ID, userId);
        return session;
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

    private String readResource(String path) throws Exception {
        try (InputStream input = new ClassPathResource(path).getInputStream()) {
            return StreamUtils.copyToString(input, StandardCharsets.UTF_8);
        }
    }
}
