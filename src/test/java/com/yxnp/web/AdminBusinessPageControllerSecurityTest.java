package com.yxnp.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.view;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.yxnp.controller.AdminChatPageController;
import com.yxnp.controller.AdminCategoryPageController;
import com.yxnp.controller.AdminDemandPageController;
import com.yxnp.controller.AdminSupplyPageController;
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
 * 第十阶段管理员业务页面路由、角色权限、模板资源和脚本的纯 MockMvc 测试。
 * 不加载 Spring Boot，也不连接数据库。
 */
class AdminBusinessPageControllerSecurityTest {

    private static final String[][] PAGES = {
            {"/admin/categories", "admin/categories"},
            {"/admin/supplies", "admin/supplies"},
            {"/admin/demands", "admin/demands"},
            {"/admin/messages", "admin/messages"}
    };

    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        SysUserMapper sysUserMapper = mock(SysUserMapper.class);
        when(sysUserMapper.selectCurrentUserById(1L))
                .thenReturn(user(1L, "admin", "系统管理员", 3, 1));
        when(sysUserMapper.selectCurrentUserById(2L))
                .thenReturn(user(2L, "farmer01", "陈志强", 1, 1));
        when(sysUserMapper.selectCurrentUserById(4L))
                .thenReturn(user(4L, "buyer01", "林海", 2, 1));

        ObjectMapper objectMapper = new ObjectMapper();
        ViewResolver stubResolver = (viewName, locale) -> new View() {
            @Override
            public String getContentType() {
                return "text/html;charset=UTF-8";
            }

            @Override
            public void render(Map<String, ?> model, HttpServletRequest request,
                               HttpServletResponse response) {
                // 仅验证路由和视图名，实际模板渲染由 AdminBusinessTemplateRenderingTest 负责。
            }
        };
        mockMvc = MockMvcBuilders.standaloneSetup(
                        new AdminCategoryPageController(),
                        new AdminSupplyPageController(),
                        new AdminDemandPageController(),
                        new AdminChatPageController())
                .setViewResolvers(stubResolver)
                .addMappedInterceptors(new String[]{"/api/**", "/admin/**"},
                        new CsrfInterceptor(new CsrfTokenManager(), objectMapper),
                        new AuthInterceptor(sysUserMapper, objectMapper))
                .build();
    }

    @Test
    void administratorCanOpenEveryNewAdminPage() throws Exception {
        for (String[] page : PAGES) {
            mockMvc.perform(get(page[0]).session(sessionWithUser(1L)))
                    .andExpect(status().isOk())
                    .andExpect(view().name(page[1]));
        }
    }

    @Test
    void anonymousVisitorsAreRedirectedToLoginForEveryNewAdminPage() throws Exception {
        for (String[] page : PAGES) {
            mockMvc.perform(get(page[0]))
                    .andExpect(status().is3xxRedirection())
                    .andExpect(redirectedUrl("/login"));
        }
    }

    @Test
    void farmerAndBuyerAreRedirectedToForbiddenPage() throws Exception {
        for (String[] page : PAGES) {
            mockMvc.perform(get(page[0]).session(sessionWithUser(2L)))
                    .andExpect(status().is3xxRedirection())
                    .andExpect(redirectedUrl("/forbidden"));
            mockMvc.perform(get(page[0]).session(sessionWithUser(4L)))
                    .andExpect(status().is3xxRedirection())
                    .andExpect(redirectedUrl("/forbidden"));
        }
    }

    @Test
    void templatesUseUnifiedAdminLayoutStylesAndPageScripts() throws Exception {
        String[][] templates = {
                {"admin/categories", "/js/admin-categories.js", "categories"},
                {"admin/supplies", "/js/admin-supplies.js", "supplies"},
                {"admin/demands", "/js/admin-demands.js", "demands"},
                {"admin/messages", "/js/chat.js", "messages"}
        };
        for (String[] template : templates) {
            String html = readResource("templates/" + template[0] + ".html");
            assertThat(html).as(template[0]).contains(
                    "th:replace=\"~{/fragments/admin-layout :: sidebar('"
                            + template[2] + "')}\"",
                    "th:replace=\"~{/fragments/admin-layout :: topbar(",
                    "/css/app.css", "/css/admin-users.css",
                    "/css/admin-business.css", "/css/admin-layout.css", "/js/common.js",
                    "/js/admin-business-common.js", template[1]);
            assertThat(html).as(template[0]).doesNotContain(
                    "innerHTML", "th:utext", "onclick=", "eval(", "document.write",
                    "fragments/common :: adminNav");
        }

        String nav = readResource("templates/fragments/admin-layout.html");
        assertThat(nav).contains("/admin/categories", "/admin/supplies", "/admin/demands",
                "/admin/messages", "分类管理", "供应审核", "需求管理", "客服消息",
                "id=\"current-admin-name\"",
                "data-logout", "退出登录");

        String category = readResource("templates/admin/categories.html");
        assertThat(category).contains("category-filter-form", "category-table-body",
                "category-dialog", "category-name", "category-sort-order",
                "category-description", "category-status-filter");
        String supply = readResource("templates/admin/supplies.html");
        assertThat(supply).contains("supply-table-body", "supply-detail-dialog",
                "audit-dialog", "audit-remark", "last-audit-card",
                "当前接口提供待审核供应分页列表", "移出此列表", "显示本次审核结果");
        String demand = readResource("templates/admin/demands.html");
        assertThat(demand).contains("demand-filter-form", "demand-status-filter",
                "demand-category-filter", "demand-table-body", "demand-detail-dialog",
                "demand-audit-dialog", "demand-audit-remark", "last-audit-card");
    }

    @Test
    void scriptsReuseAdminCommonHelperAndExpectedEndpoints() throws Exception {
        String helper = readResource("static/js/admin-business-common.js");
        assertThat(helper).contains("window.AdminUi", "request:", "401", "/login",
                "createBadge", "setButtonBusy", "textContent");
        assertThat(helper).doesNotContain("innerHTML", "eval(", "document.write");

        String categories = readResource("static/js/admin-categories.js");
        assertThat(categories).contains("/api/admin/categories", "'POST'", "'PUT'",
                "'PATCH'", "/status", "sortOrder", "categoryName",
                "category-sort-order", "category-status-filter");
        assertThat(categories).doesNotContain("innerHTML", "eval(", "document.write");

        String supplies = readResource("static/js/admin-supplies.js");
        assertThat(supplies).contains("/api/admin/supplies/pending",
                "/api/admin/supplies/", "'PATCH'", "/audit", "auditStatus",
                "auditRemark", "last-audit-card", "audit-remark");
        assertThat(supplies).doesNotContain("innerHTML", "eval(", "document.write");

        String demands = readResource("static/js/admin-demands.js");
        assertThat(demands).contains("/api/admin/demands", "/api/admin/categories",
                "/api/admin/users/", "'PATCH'", "/audit", "auditStatus",
                "auditRemark", "categoryId", "last-audit-card");
        assertThat(demands).doesNotContain("innerHTML", "eval(", "document.write");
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
