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
    void templatesUseBuyerPortalLayoutAndTheirOwnScripts() throws Exception {
        String[][] templates = {
                {"buyer/home", "/js/buyer-dashboard.js"},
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
                    "~{/fragments/buyer-layout :: sidebar(",
                    "~{/fragments/buyer-layout :: topbar(",
                    "class=\"portal-layout buyer-portal\"", "class=\"portal-main\"",
                    "class=\"buyer-shell portal-content\"",
                    "/css/app.css", "/css/buyer.css", "/css/portal-layout.css",
                    "/css/buyer-layout.css", "/js/common.js", "/js/buyer-common.js",
                    template[1]);
            assertThat(html).as(template[0]).doesNotContain("innerHTML", "th:utext", "onclick=",
                    "fragments/common :: siteHeader", "fragments/common :: buyerNav",
                    "fragments/common :: siteFooter");
            assertThat(html.indexOf("/css/app.css")).as(template[0])
                    .isGreaterThanOrEqualTo(0);
            assertThat(html.indexOf("/css/buyer.css")).as(template[0])
                    .isGreaterThan(html.indexOf("/css/app.css"));
            assertThat(html.indexOf("/css/portal-layout.css")).as(template[0])
                    .isGreaterThan(html.indexOf("/css/buyer.css"));
            assertThat(html.indexOf("/css/buyer-layout.css")).as(template[0])
                    .isGreaterThan(html.indexOf("/css/portal-layout.css"));
        }

        String home = readResource("templates/buyer/home.html");
        assertThat(home).contains(
                "buyer-portal-dashboard",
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

        String[][] activeNavigation = {
                {"buyer/home", "dashboard", "工作台"},
                {"buyer/supplies", "supplies", "商品浏览"},
                {"buyer/supply-detail", "supplies", "供应详情"},
                {"buyer/cart", "cart", "购物车"},
                {"buyer/orders", "orders", "订单管理"},
                {"buyer/order-detail", "orders", "订单详情"},
                {"buyer/demands", "demands", "采购需求"},
                {"buyer/messages", "messages", "咨询消息"},
                {"buyer/profile", "profile", "个人中心"}
        };
        for (String[] page : activeNavigation) {
            assertThat(readResource("templates/" + page[0] + ".html")).as(page[0])
                    .contains("sidebar('" + page[1] + "')", "topbar('" + page[2] + "')");
        }

        String layout = readResource("templates/fragments/buyer-layout.html");
        assertThat(layout).contains(
                "th:fragment=\"sidebar(activeNav)\"", "th:fragment=\"topbar(pageTitle)\"",
                "class=\"portal-sidebar buyer-sidebar\"", "class=\"portal-side-nav\"",
                "class=\"portal-nav-link\"", "th:classappend", "aria-current",
                "th:href=\"@{/buyer}\"", "th:href=\"@{/buyer/supplies}\"",
                "th:href=\"@{/buyer/cart}\"", "th:href=\"@{/buyer/orders}\"",
                "th:href=\"@{/buyer/demands}\"", "th:href=\"@{/buyer/messages}\"",
                "th:href=\"@{/buyer/profile}\"", "th:href=\"@{/}\"",
                "工作台", "商品浏览", "购物车", "订单管理", "采购需求", "咨询消息",
                "个人中心", "返回首页", "class=\"portal-topbar buyer-topbar\"",
                "data-auth-area", "data-current-user", "data-logout",
                "id=\"current-buyer-name\"");
        assertThat(layout).doesNotContain("/farmer", "/admin", "innerHTML", "th:utext", "onclick=");
    }

    @Test
    void buyerPortalStylesProvideResponsiveLayoutsWithoutTouchingSharedCss() throws Exception {
        String css = readResource("static/css/buyer-layout.css");
        assertThat(css).contains(
                ".buyer-portal .buyer-overview-grid", ".buyer-portal .buyer-supply-grid",
                ".buyer-portal .buyer-cart-layout", ".buyer-portal .buyer-order-table-wrap",
                ".buyer-portal .buyer-order-table", ".buyer-portal .buyer-order-cards",
                ".buyer-portal .buyer-demand-list", ".buyer-portal .buyer-inbox",
                ".buyer-portal .buyer-inbox-item.is-active", ".buyer-portal .buyer-inbox-back",
                ".buyer-portal .buyer-profile-layout",
                "grid-template-columns: repeat(3, minmax(0, 1fr))",
                "grid-template-columns: repeat(2, minmax(0, 1fr))",
                "@media (max-width: 960px)", "@media (max-width: 900px)",
                "@media (max-width: 640px)",
                ".buyer-portal .buyer-inbox.is-detail-open .buyer-inbox-list-pane",
                ".buyer-portal .buyer-inbox.is-detail-open .buyer-inbox-detail");
        assertThat(css).doesNotContain("object-fit: cover");

        String shared = readResource("static/css/portal-layout.css");
        assertThat(shared).contains(".portal-layout", ".portal-sidebar",
                "flex: 0 0 220px", ".portal-topbar", ".portal-main", ".portal-content",
                "@media (max-width: 960px)", "@media (max-width: 640px)");
    }

    @Test
    void buyerWorkbenchUsesOnlyVerifiedRealDataSources() throws Exception {
        String home = readResource("templates/buyer/home.html");
        assertThat(home).contains(
                "id=\"buyer-overview-supply-total\"", "id=\"buyer-overview-cart-items\"",
                "id=\"buyer-overview-order-total\"", "id=\"buyer-overview-demand-total\"",
                "id=\"buyer-overview-demand-pending\"", "id=\"buyer-overview-message-total\"",
                "id=\"buyer-overview-refresh\"", "id=\"buyer-overview-loading\"",
                "/js/buyer-dashboard.js");
        String script = readResource("static/js/buyer-dashboard.js");
        assertThat(script).contains(
                "/api/buyer/supplies?page=1&pageSize=1",
                "/api/buyer/cart",
                "/api/orders/my?page=1&pageSize=1",
                "/api/buyer/demands?page=1&pageSize=1",
                "/api/buyer/demands?page=1&pageSize=1&auditStatus=0",
                "/api/buyer/consult-messages?page=1&pageSize=1",
                "Promise.allSettled", "result.status !== 'fulfilled'",
                "item.available === true", "typeof total !== 'number'",
                "Number.isFinite(total)", "total < 0", "return '—'",
                "setAttribute('data-state', 'unavailable')", "showUnavailable",
                "部分业务概览加载失败");
        assertThat(script).doesNotContain("Promise.all(", "/api/admin/statistics",
                "innerHTML", "eval(", "document.write");
    }

    @Test
    void buyerScriptsProvideResponsiveOrdersAndInboxWithoutLosingActions() throws Exception {
        assertThat(readResource("static/js/buyer-supplies.js"))
                .contains("pageSize: 9")
                .doesNotContain("pageSize: 10");

        String orders = readResource("static/js/buyer-orders.js");
        assertThat(orders).contains(
                "buyer-order-table-wrap", "buyer-order-table", "buyer-order-cards",
                "buyer-order-row", "order-card", "buyer-order-no", "buyer-order-actions",
                "window.confirm(", "/pay", "/receive", "order.orderId",
                "Number(order.orderStatus) === 1 && Number(order.payStatus) === 0",
                "Number(order.orderStatus) === 3");
        assertThat(orders).doesNotContain("innerHTML", "eval(", "document.write");

        String messages = readResource("static/js/buyer-messages.js");
        assertThat(messages).contains(
                "state = {page: 1, pageSize: 10, records: [], selectedId: null}",
                "buyer-inbox-item", "buyer-inbox-back", "is-detail-open",
                "openMessage(message)", "showMessageList()", "findMessage(state.selectedId)",
                "Number(message.isRead) === 1", "hasReply(message)", "replyContent",
                "replyTime", "is-replied", "is-pending", "农户回复：",
                "workspace.hidden = records.length === 0", "params.set('page'",
                "state.selectedId = null", "/api/buyer/consult-messages");
        assertThat(messages).doesNotContain("innerHTML", "eval(", "document.write");

        String inboxCss = readResource("static/css/buyer-layout.css");
        assertThat(inboxCss).contains(
                ".buyer-portal .buyer-inbox.is-detail-open .buyer-inbox-list-pane",
                ".buyer-portal .buyer-inbox.is-detail-open .buyer-inbox-detail",
                ".buyer-portal .buyer-inbox-back");
    }

    @Test
    void buyerTemplatesKeepAllBusinessDomIdsAfterLayoutRefactor() throws Exception {
        assertIds("buyer/home",
                "page-message", "overview-title", "buyer-overview-refresh",
                "buyer-overview-loading", "buyer-overview-supply-total",
                "buyer-overview-cart-items", "buyer-overview-order-total",
                "buyer-overview-demand-total", "buyer-overview-demand-pending",
                "buyer-overview-message-total");
        assertIds("buyer/supplies",
                "page-message", "supply-filter-title", "supply-filter-form",
                "supply-keyword", "supply-category", "supply-sort", "supply-filter-submit",
                "supply-filter-reset", "supply-list-title", "supply-total",
                "supply-loading", "supply-empty", "supply-list", "supply-pagination");
        assertIds("buyer/supply-detail",
                "page-message", "supply-detail-loading", "supply-detail-unavailable",
                "supply-detail-content", "supply-detail-image", "supply-detail-name",
                "supply-detail-category", "supply-detail-price", "supply-detail-stock",
                "supply-detail-origin", "supply-detail-farmer", "supply-detail-description",
                "add-cart-form", "add-cart-quantity", "add-cart-submit",
                "supply-message-link");
        assertIds("buyer/cart",
                "page-message", "cart-empty", "cart-loading", "cart-content",
                "cart-list-title", "cart-clear-button", "cart-body", "cart-total",
                "checkout-title", "checkout-form", "checkout-contact-name",
                "checkout-contact-phone", "checkout-shipping-address", "checkout-submit",
                "checkout-result", "checkout-result-title", "checkout-summary",
                "checkout-result-list");
        assertIds("buyer/orders",
                "page-message", "order-filter-title", "order-filter-form",
                "order-status-filter", "order-sort", "order-filter-submit",
                "order-filter-reset", "order-list-title", "orders-total",
                "orders-loading", "orders-empty", "order-list", "orders-pagination");
        assertIds("buyer/order-detail",
                "page-message", "order-detail-loading", "order-detail-unavailable",
                "order-detail-content", "order-detail-status", "order-detail-no",
                "order-detail-amount", "order-detail-status-text",
                "order-detail-pay-status", "order-detail-pay-method",
                "order-detail-create-time", "order-detail-pay-time",
                "order-detail-ship-time", "order-detail-receive-time",
                "order-detail-contact-name", "order-detail-contact-phone",
                "order-detail-address", "order-detail-farmer-id",
                "order-detail-buyer-id", "order-item-title", "order-item-name",
                "order-item-price", "order-item-quantity", "order-item-subtotal",
                "order-detail-actions", "order-detail-pay-button",
                "order-detail-receive-button");
        assertIds("buyer/demands",
                "page-message", "demand-form-title", "demand-form", "demand-category",
                "demand-title", "demand-description", "demand-quantity",
                "demand-expected-price", "demand-delivery-address", "demand-deadline",
                "demand-submit", "demand-cancel-edit", "demand-list-title",
                "demands-total", "demand-filter-form", "demand-status-filter",
                "demand-filter-submit", "demands-loading", "demands-empty",
                "demand-list", "demands-pagination");
        assertIds("buyer/messages",
                "page-message", "message-create-title", "message-create-form",
                "message-supply-id", "message-content", "message-send-submit",
                "message-list-title", "messages-total", "messages-loading",
                "messages-empty", "message-workspace", "messages-list",
                "message-detail", "message-detail-empty", "message-detail-content",
                "messages-pagination");
        assertIds("buyer/profile",
                "page-message", "account-info-title", "profile-user-id",
                "profile-username", "profile-role", "profile-status",
                "profile-edit-title", "profile-form", "profile-real-name",
                "profile-phone", "profile-email", "profile-submit",
                "password-edit-title", "password-message", "password-form",
                "password-old", "password-new", "password-confirm", "password-submit");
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

    private void assertIds(String template, String... ids) throws Exception {
        String html = readResource("templates/" + template + ".html");
        for (String id : ids) {
            assertThat(html).as(template + " 缺少业务节点 #" + id)
                    .contains("id=\"" + id + "\"");
        }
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
