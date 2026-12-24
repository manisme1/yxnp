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
import com.yxnp.controller.FarmerPageController;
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
 * 第十阶段农户页面路由、角色权限、模板资源和前端调用的纯 MockMvc 测试。
 * 不加载 Spring Boot，也不连接数据库。
 */
class FarmerPageControllerSecurityTest {

    private static final String[][] PAGES = {
            {"/farmer", "farmer/home"},
            {"/farmer/supplies", "farmer/supplies"},
            {"/farmer/supplies/new", "farmer/supply-form"},
            {"/farmer/supplies/15/edit", "farmer/supply-form"},
            {"/farmer/orders", "farmer/orders"},
            {"/farmer/orders/27", "farmer/order-detail"},
            {"/farmer/messages", "farmer/messages"},
            {"/farmer/profile", "farmer/profile"}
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
                // 仅验证路由和视图名，实际模板渲染由 FarmerTemplateRenderingTest 负责。
            }
        };
        mockMvc = MockMvcBuilders.standaloneSetup(new FarmerPageController())
                .setViewResolvers(stubResolver)
                .addMappedInterceptors(new String[]{"/api/**", "/farmer/**"},
                        new CsrfInterceptor(new CsrfTokenManager(), objectMapper),
                        new AuthInterceptor(sysUserMapper, objectMapper))
                .build();
    }

    @Test
    void farmerCanOpenEveryFarmerPageAndDetailRoutesExposeIds() throws Exception {
        for (String[] page : PAGES) {
            mockMvc.perform(get(page[0]).session(sessionWithUser(2L)))
                    .andExpect(status().isOk())
                    .andExpect(view().name(page[1]));
        }
        mockMvc.perform(get("/farmer/supplies/15/edit").session(sessionWithUser(2L)))
                .andExpect(model().attribute("supplyId", 15L));
        mockMvc.perform(get("/farmer/orders/27").session(sessionWithUser(2L)))
                .andExpect(model().attribute("orderId", 27L));
    }

    @Test
    void anonymousVisitorsAreRedirectedToLoginForEveryFarmerPage() throws Exception {
        for (String[] page : PAGES) {
            mockMvc.perform(get(page[0]))
                    .andExpect(status().is3xxRedirection())
                    .andExpect(redirectedUrl("/login"));
        }
    }

    @Test
    void buyerAndAdministratorAreRedirectedToForbiddenPage() throws Exception {
        for (String[] page : PAGES) {
            mockMvc.perform(get(page[0]).session(sessionWithUser(4L)))
                    .andExpect(status().is3xxRedirection())
                    .andExpect(redirectedUrl("/forbidden"));
            mockMvc.perform(get(page[0]).session(sessionWithUser(1L)))
                    .andExpect(status().is3xxRedirection())
                    .andExpect(redirectedUrl("/forbidden"));
        }
    }

    @Test
    void templatesUseCommonLayoutFarmerNavigationAndTheirOwnScripts() throws Exception {
        String[][] templates = {
                {"farmer/home", "/js/farmer-home.js"},
                {"farmer/supplies", "/js/farmer-supplies.js"},
                {"farmer/supply-form", "/js/farmer-supply-form.js"},
                {"farmer/orders", "/js/farmer-orders.js"},
                {"farmer/order-detail", "/js/farmer-order-detail.js"},
                {"farmer/messages", "/js/farmer-messages.js"},
                {"farmer/profile", "/js/farmer-profile.js"}
        };
        for (String[] template : templates) {
            String html = readResource("templates/" + template[0] + ".html");
            assertThat(html).as(template[0]).contains(
                    "th:replace=\"~{/fragments/common :: siteHeader}\"",
                    "th:replace=\"~{/fragments/common :: farmerNav}\"",
                    "th:replace=\"~{/fragments/common :: siteFooter}\"",
                    "/css/app.css", "/css/buyer.css", "/css/farmer.css",
                    "/js/common.js", "/js/buyer-common.js", template[1]);
            assertThat(html).as(template[0]).doesNotContain("innerHTML", "th:utext", "onclick=");
        }

        String home = readResource("templates/farmer/home.html");
        assertThat(home).contains(
                "th:href=\"@{/farmer/supplies}\"", "th:href=\"@{/farmer/orders}\"",
                "th:href=\"@{/farmer/messages}\"", "th:href=\"@{/farmer/profile}\"",
                "overview-supply-total", "overview-supply-pending", "overview-supply-approved",
                "overview-order-pending", "overview-order-shipping", "overview-unread-message");

        String supplies = readResource("templates/farmer/supplies.html");
        assertThat(supplies).contains("supply-filter-form", "supply-list", "supplies-pagination");

        String form = readResource("templates/farmer/supply-form.html");
        assertThat(form).contains("th:attr=\"data-supply-id=${supplyId}\"", "supply-form",
                "supply-category", "supply-stock");

        String orders = readResource("templates/farmer/orders.html");
        assertThat(orders).contains("order-filter-form", "order-list", "orders-pagination");

        String orderDetail = readResource("templates/farmer/order-detail.html");
        assertThat(orderDetail).contains("th:attr=\"data-order-id=${orderId}\"",
                "order-detail-confirm-button", "order-detail-ship-button");

        String messages = readResource("templates/farmer/messages.html");
        assertThat(messages).contains("message-filter-form", "messages-list");

        String profile = readResource("templates/farmer/profile.html");
        assertThat(profile).contains("profile-form", "profile-real-name", "profile-phone",
                "profile-email", "password-form", "password-old", "password-new",
                "password-confirm");
    }

    @Test
    void scriptsReuseSharedRequestHelperAndExpectedFarmerEndpoints() throws Exception {
        String common = readResource("static/js/buyer-common.js");
        assertThat(common).contains("window.BuyerUi", "var api = window.Yxnp;",
                "api.requestJson", "/api/categories/enabled", "newIdempotencyKey",
                "renderPagination", "401", "/login", "textContent");

        assertScript("farmer-home.js", "/api/farmer/supplies", "/api/orders/farmer",
                "/api/farmer/consult-messages", "overview-supply-total");
        assertScript("farmer-supplies.js", "/api/farmer/supplies", "/stock",
                "/shelf-status", "auditStatus", "shelfStatus");
        assertScript("farmer-supply-form.js", "/api/farmer/supplies", "loadEnabledCategories",
                "categoryId", "productName", "stock");
        assertScript("farmer-orders.js", "/api/orders/farmer", "/confirm", "/ship",
                "order.orderId");
        assertScript("farmer-order-detail.js", "/api/orders/", "/confirm", "/ship",
                "order-detail-confirm-button");
        assertScript("farmer-messages.js", "/api/farmer/consult-messages", "/reply",
                "/read", "replyContent");
        assertScript("farmer-profile.js", "/api/auth/profile", "/api/auth/password", "/login");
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
