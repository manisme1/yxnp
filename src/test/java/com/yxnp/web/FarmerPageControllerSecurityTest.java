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
            {"/farmer/demands", "farmer/demands"},
            {"/farmer/demands/31", "farmer/demand-detail"},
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
        mockMvc.perform(get("/farmer/demands/31").session(sessionWithUser(2L)))
                .andExpect(model().attribute("demandId", 31L));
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
    void templatesUsePortalLayoutFarmerNavigationAndTheirOwnScripts() throws Exception {
        String[][] templates = {
                {"farmer/home", "/js/farmer-home.js"},
                {"farmer/supplies", "/js/farmer-supplies.js"},
                {"farmer/supply-form", "/js/farmer-supply-form.js"},
                {"farmer/orders", "/js/farmer-orders.js"},
                {"farmer/order-detail", "/js/farmer-order-detail.js"},
                {"farmer/demands", "/js/farmer-demands.js"},
                {"farmer/demand-detail", "/js/farmer-demand-detail.js"},
                {"farmer/messages", "/js/chat.js"},
                {"farmer/profile", "/js/farmer-profile.js"}
        };
        for (String[] template : templates) {
            String html = readResource("templates/" + template[0] + ".html");
            assertThat(html).as(template[0]).contains(
                    "~{/fragments/farmer-layout :: sidebar(",
                    "~{/fragments/farmer-layout :: topbar(",
                    "class=\"portal-layout\"", "class=\"portal-main\"",
                    "/css/app.css", "/css/buyer.css", "/css/farmer.css",
                    "/css/portal-layout.css", "/js/common.js", "/js/buyer-common.js",
                    template[1]);
            assertThat(html).as(template[0]).doesNotContain("innerHTML", "th:utext", "onclick=",
                    "fragments/common :: siteHeader", "fragments/common :: farmerNav",
                    "fragments/common :: siteFooter");
        }

        String home = readResource("templates/farmer/home.html");
        assertThat(home).contains(
                "portal-dashboard-page", "/css/portal-dashboard.css",
                "th:href=\"@{/farmer/supplies}\"", "th:href=\"@{/farmer/orders}\"",
                "th:href=\"@{/farmer/messages}\"", "th:href=\"@{/farmer/profile}\"",
                "overview-supply-total", "overview-supply-pending", "overview-supply-approved",
                "overview-order-pending", "overview-order-shipping", "overview-unread-message");

        String[][] activeNavigation = {
                {"farmer/home", "dashboard", "工作台"},
                {"farmer/supplies", "supplies", "供应管理"},
                {"farmer/supply-form", "supplies", "供应管理"},
                {"farmer/orders", "orders", "订单管理"},
                {"farmer/order-detail", "orders", "订单管理"},
                {"farmer/demands", "demands", "采购需求"},
                {"farmer/demand-detail", "demands", "采购需求详情"},
                {"farmer/messages", "messages", "咨询消息"},
                {"farmer/profile", "profile", "个人中心"}
        };
        for (String[] page : activeNavigation) {
            assertThat(readResource("templates/" + page[0] + ".html")).as(page[0])
                    .contains("sidebar('" + page[1] + "')", "topbar('" + page[2] + "')");
        }

        String layout = readResource("templates/fragments/farmer-layout.html");
        assertThat(layout).contains(
                "th:fragment=\"sidebar(activeNav)\"", "th:fragment=\"topbar(pageTitle)\"",
                "class=\"portal-sidebar\"", "class=\"portal-side-nav\"",
                "class=\"portal-nav-link\"", "th:classappend", "aria-current",
                "th:href=\"@{/farmer}\"", "th:href=\"@{/farmer/supplies}\"",
                "th:href=\"@{/farmer/orders}\"", "th:href=\"@{/farmer/demands}\"",
                "th:href=\"@{/farmer/messages}\"",
                "th:href=\"@{/farmer/profile}\"", "th:href=\"@{/}\"",
                "工作台", "供应管理", "订单管理", "采购需求", "咨询消息", "个人中心", "返回首页",
                "portal-nav-badge", "data-unread-badge", "hidden></span></a>",
                "class=\"portal-topbar\"", "data-auth-area", "data-current-user",
                "data-logout", "id=\"current-farmer-name\"");
        assertThat(layout).doesNotContain("innerHTML", "th:utext", "onclick=");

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

        String demands = readResource("templates/farmer/demands.html");
        assertThat(demands).contains("demand-filter-form", "demand-list", "demands-pagination",
                "demand-keyword", "demand-category-filter", "demand-region");

        String demandDetail = readResource("templates/farmer/demand-detail.html");
        assertThat(demandDetail).contains("th:attr=\"data-demand-id=${demandId}\"",
                "demand-detail-content", "demand-contact-button",
                "demand-detail-title", "demand-detail-description");

        String messages = readResource("templates/farmer/messages.html");
        assertThat(messages).contains(
                "th:replace=\"~{/fragments/chat-panel :: chatPanel('farmer')}\"",
                "/css/chat.css", "/js/chat.js");

        String profile = readResource("templates/farmer/profile.html");
        assertThat(profile).contains("profile-form", "profile-real-name", "profile-phone",
                "profile-email", "password-form", "password-old", "password-new",
                "password-confirm");
    }

    @Test
    void portalStylesProvideSidebarTopbarAndNarrowScreenNavigation() throws Exception {
        String layoutCss = readResource("static/css/portal-layout.css");
        assertThat(layoutCss).contains(
                ".portal-layout", ".portal-sidebar", "flex: 0 0 220px", "width: 220px",
                "height: 100vh", "position: sticky", ".portal-topbar", ".portal-main",
                ".portal-content", ".portal-nav-link.is-active",
                "@media (max-width: 960px)", "@media (max-width: 640px)",
                "overflow-x: auto", "display: block");

        String dashboardCss = readResource("static/css/portal-dashboard.css");
        assertThat(dashboardCss).contains(
                ".portal-dashboard-page .buyer-hero", ".farmer-overview-grid", ".overview-value");
    }

    @Test
    void farmerPagesUseFullPortalContentAndTheirOwnResponsiveLayouts() throws Exception {
        String[] templates = {
                "farmer/home", "farmer/supplies", "farmer/supply-form", "farmer/orders",
                "farmer/order-detail", "farmer/demands", "farmer/demand-detail",
                "farmer/messages", "farmer/profile"
        };
        for (String template : templates) {
            assertThat(readResource("templates/" + template + ".html")).as(template)
                    .contains("class=\"portal-layout\"", "class=\"portal-main\"",
                            "class=\"buyer-shell portal-content\"");
        }

        String supplies = readResource("templates/farmer/supplies.html");
        String orders = readResource("templates/farmer/orders.html");
        String demands = readResource("templates/farmer/demands.html");
        String demandDetail = readResource("templates/farmer/demand-detail.html");
        String messages = readResource("templates/farmer/messages.html");
        String profile = readResource("templates/farmer/profile.html");
        assertThat(supplies).contains("<div id=\"supply-list\" class=\"supply-grid farmer-supply-grid\">");
        assertThat(orders).contains("<div id=\"order-list\" class=\"order-list farmer-order-list\">");
        assertThat(demands).contains("<div id=\"demand-list\" class=\"demand-list farmer-demand-list\">");
        assertThat(demandDetail).contains("<div id=\"demand-detail-content\"");
        assertThat(messages).contains("fragments/chat-panel", "chatPanel('farmer')",
                "/css/chat.css", "/js/chat.js");
        assertThat(profile).contains("farmer-profile-forms", "farmer-profile-edit",
                "farmer-profile-password");

        String css = readResource("static/css/farmer.css").replace("\r\n", "\n");
        assertThat(css).contains(
                ".farmer-supply-grid {\n    display: grid;\n"
                        + "    grid-template-columns: repeat(3, minmax(0, 1fr));",
                ".farmer-profile-forms {\n    display: grid;\n"
                        + "    grid-template-columns: repeat(2, minmax(0, 1fr));",
                ".farmer-order-table-wrap {\n    width: 100%;",
                "overflow-x: auto;",
                ".farmer-order-table {\n    width: 100%;\n    min-width: 1060px;",
                ".farmer-order-cards {\n    display: none;",
                ".farmer-inbox {\n    display: grid;\n"
                        + "    grid-template-columns: minmax(270px, 340px) minmax(0, 1fr);",
                ".farmer-inbox-item.is-active {",
                ".farmer-inbox.is-detail-open .farmer-inbox-list-pane {\n        display: none;",
                ".farmer-inbox.is-detail-open .farmer-inbox-detail {\n        display: block;",
                "@media (max-width: 960px) {\n    .farmer-supply-grid {\n"
                        + "        grid-template-columns: repeat(2, minmax(0, 1fr));",
                "@media (max-width: 640px) {\n    .farmer-supply-grid {\n"
                        + "        grid-template-columns: 1fr;",
                "@media (max-width: 900px) {\n"
                        + "    .farmer-order-table-wrap {\n        display: none;\n    }\n\n"
                        + "    .farmer-order-cards {\n        display: grid;\n    }");
        assertThat(css).contains(".farmer-inbox[hidden] {\n    display: none;",
                ".farmer-inbox-back {\n    display: none;");
        assertThat(readResource("static/js/farmer-supplies.js"))
                .contains("pageSize: 9")
                .doesNotContain("pageSize: 8");
    }

    @Test
    void farmerScriptsRenderOrderTableAndInboxStatesWithoutLosingBusinessActions() throws Exception {
        String orders = readResource("static/js/farmer-orders.js");
        assertThat(orders).contains(
                "farmer-order-table-wrap", "farmer-order-table", "farmer-order-cards",
                "farmer-order-card", "window.confirm(", "/confirm", "/ship",
                "order.orderId", "farmer-order-actions",
                "Number(order.orderStatus) === 2 && Number(order.payStatus) === 1");
        assertThat(orders).doesNotContain("innerHTML", "eval(", "document.write");

        String messages = readResource("static/js/farmer-messages.js");
        assertThat(messages).contains(
                "state = {page: 1, pageSize: 10, records: [], selectedId: null}",
                "farmer-inbox-item", "farmer-inbox-back", "is-detail-open",
                "openMessage(message)", "showMessageList()", "findMessage(state.selectedId)",
                "Number(message.isRead) === 1", "needsReply(message)",
                "is-replied", "is-pending", "每条咨询只能回复一次",
                "markRead(readButton, message)", "sendReply(replyButton, message, textarea)",
                "每条咨询只能回复一次，回复后不能再次修改。");
        assertThat(messages).doesNotContain("innerHTML", "eval(", "document.write");
    }

    @Test
    void farmerTemplatesKeepAllBusinessDomIdsAfterLayoutRefactor() throws Exception {
        assertIds("farmer/home",
                "page-message", "overview-title", "overview-refresh", "overview-loading",
                "overview-supply-total", "overview-supply-pending", "overview-supply-approved",
                "overview-order-pending", "overview-order-shipping", "overview-unread-message");
        assertIds("farmer/supplies",
                "page-message", "supply-filter-title", "supply-filter-form",
                "supply-audit-filter", "supply-shelf-filter", "supply-filter-submit",
                "supply-filter-reset", "supply-list-title", "supplies-total",
                "supplies-loading", "supplies-empty", "supply-list", "supplies-pagination");
        assertIds("farmer/supply-form",
                "page-message", "supply-form-title", "supply-form-subtitle",
                "supply-form-section-title", "supply-form-loading", "supply-form",
                "supply-category", "supply-product-name", "supply-price",
                "supply-stock-field", "supply-stock", "supply-unit", "supply-origin",
                "supply-image-file", "supply-image-hint", "supply-image-url",
                "supply-image-preview-box", "supply-image-preview",
                "supply-image-placeholder", "supply-image-preview-note",
                "supply-image-clear", "supply-description", "supply-edit-stock-hint",
                "supply-submit", "supply-cancel");
        assertIds("farmer/orders",
                "page-message", "order-filter-title", "order-filter-form",
                "order-status-filter", "order-sort", "order-filter-submit",
                "order-filter-reset", "order-list-title", "orders-total",
                "orders-loading", "orders-empty", "order-list", "orders-pagination");
        assertIds("farmer/order-detail",
                "page-message", "order-detail-loading", "order-detail-unavailable",
                "order-detail-content", "order-detail-status", "order-detail-no",
                "order-detail-amount", "order-detail-status-text", "order-detail-pay-status",
                "order-detail-pay-method", "order-detail-create-time",
                "order-detail-pay-time", "order-detail-ship-time",
                "order-detail-receive-time", "order-detail-contact-name",
                "order-detail-contact-phone", "order-detail-address",
                "order-detail-farmer-id", "order-detail-buyer-id", "order-item-title",
                "order-item-name", "order-item-price", "order-item-quantity",
                "order-item-subtotal", "order-detail-actions",
                "order-detail-confirm-button", "order-detail-ship-button");
        assertIds("farmer/demands",
                "page-message", "demand-filter-title", "demand-filter-form",
                "demand-keyword", "demand-category-filter", "demand-region",
                "demand-filter-submit", "demand-filter-reset", "demand-list-title",
                "demands-total", "demands-loading", "demands-empty",
                "demand-list", "demands-pagination");
        assertIds("farmer/demand-detail",
                "page-message", "demand-detail-loading", "demand-detail-empty",
                "demand-detail-content", "demand-detail-title",
                "demand-detail-category", "demand-detail-quantity",
                "demand-detail-expected-price", "demand-detail-deadline",
                "demand-detail-address", "demand-detail-description",
                "demand-detail-times", "demand-contact-button");
        assertIds("farmer/profile",
                "page-message", "account-info-title", "profile-user-id",
                "profile-username", "profile-role", "profile-status",
                "profile-edit-title", "profile-form", "profile-real-name",
                "profile-phone", "profile-email", "profile-submit",
                "password-edit-title", "password-message", "password-form",
                "password-old", "password-new", "password-confirm", "password-submit");
    }

    @Test
    void scriptsReuseSharedRequestHelperAndExpectedFarmerEndpoints() throws Exception {
        String common = readResource("static/js/buyer-common.js");
        assertThat(common).contains("window.BuyerUi", "var api = window.Yxnp;",
                "api.requestJson", "/api/categories/enabled", "newIdempotencyKey",
                "renderPagination", "401", "/login", "textContent");

        assertScript("farmer-home.js", "/api/farmer/supplies", "/api/orders/farmer",
                "/api/chat/unread-count", "overview-supply-total", "unreadOf",
                "data.unreadCount", "name === 'unreadMessage'",
                "Promise.allSettled", "result.status !== 'fulfilled'",
                "typeof total !== 'number'", "Number.isFinite(total)", "total < 0",
                "return '—'", "showUnavailable", "部分业务概览加载失败");
        assertThat(readResource("static/js/farmer-home.js"))
                .doesNotContain("Promise.all(")
                .doesNotContain("/api/farmer/consult-messages");
        assertScript("farmer-supplies.js", "/api/farmer/supplies", "/stock",
                "/shelf-status", "method: 'DELETE'", "auditStatus", "shelfStatus",
                "function shelfLabel(status, auditStatus)", "删除供应", "删除后无法恢复");
        assertScript("farmer-supply-form.js", "/api/farmer/supplies", "loadEnabledCategories",
                "categoryId", "productName", "stock");
        assertScript("farmer-orders.js", "/api/orders/farmer", "/confirm", "/ship",
                "order.orderId");
        assertScript("farmer-order-detail.js", "/api/orders/", "/confirm", "/ship",
                "order-detail-confirm-button");
        assertScript("farmer-demands.js", "/api/farmer/demands", "keyword", "categoryId",
                "region", "pageSize: 10", "loadEnabledCategories", "renderPagination");
        assertScript("farmer-demand-detail.js", "/api/farmer/demands/",
                "/api/chat/conversations/direct", "targetUserId: buyerId",
                "/farmer/messages?conversationId=", "demand-contact-button");
        assertScript("chat.js", "openFarmerConversationFromQuery", "conversationId");
        assertScript("farmer-messages.js", "/api/farmer/consult-messages", "/reply",
                "/read", "replyContent");
        assertScript("farmer-profile.js", "/api/auth/profile", "/api/auth/password", "/login");
    }

    private void assertScript(String name, String... snippets) throws Exception {
        String script = readResource("static/js/" + name);
        assertThat(script).as(name).contains(snippets);
        assertThat(script).as(name).doesNotContain("innerHTML", "eval(", "document.write");
    }

    @Test
    void farmerSupplyPageExplainsOffShelfStatesAndProvidesGuardedDeleteAction() throws Exception {
        String script = readResource("static/js/farmer-supplies.js");
        String css = readResource("static/css/farmer.css");

        assertThat(script).contains(
                "Number(auditStatus) === 1 ? '已下架' : '未上架'",
                "if (!window.confirm('确认删除供应“'",
                "method: 'DELETE'",
                "await loadSupplies(state.page)",
                "ui.showMessage('供应信息已删除。', 'success')",
                "审核已通过，当前未上架，可按需修改库存、上架或删除无引用的供应。");
        assertThat(css).contains(".farmer-supply-delete {", "color: #a33a2a;");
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
