package com.yxnp.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.view;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.yxnp.controller.AdminStatisticsPageController;
import com.yxnp.entity.SysUser;
import com.yxnp.exception.GlobalExceptionHandler;
import com.yxnp.mapper.SysUserMapper;
import com.yxnp.security.AuthInterceptor;
import com.yxnp.security.AuthSessionConstants;
import com.yxnp.security.CsrfInterceptor;
import com.yxnp.security.CsrfTokenManager;
import com.yxnp.security.RequireRole;
import java.io.InputStream;
import java.lang.reflect.Method;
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
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.servlet.View;
import org.springframework.web.servlet.ViewResolver;

/**
 * 管理员业务统计页面权限、路由、模板和导航入口测试，不加载 Spring Boot、不连接数据库。
 */
class AdminStatisticsPageControllerSecurityTest {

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
                // 仅验证 controller 返回的视图名，不实际渲染 Thymeleaf 页面。
            }
        };
        mockMvc = MockMvcBuilders.standaloneSetup(new AdminStatisticsPageController())
                .setControllerAdvice(new GlobalExceptionHandler())
                .setViewResolvers(stubResolver)
                .addMappedInterceptors(new String[]{"/api/**", "/admin/**"},
                        new CsrfInterceptor(new CsrfTokenManager(), objectMapper),
                        new AuthInterceptor(sysUserMapper, objectMapper))
                .build();
    }

    @Test
    void adminPageRedirectsAnonymousToLoginAndNonAdminToForbidden() throws Exception {
        mockMvc.perform(get("/admin/statistics"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/login"));
        mockMvc.perform(get("/admin/statistics").session(sessionWithUser(4L)))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/forbidden"));
        mockMvc.perform(get("/admin/statistics").session(sessionWithUser(2L)))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/forbidden"));
    }

    @Test
    void adminCanOpenStatisticsPageAndReceivesExpectedView() throws Exception {
        mockMvc.perform(get("/admin/statistics").session(sessionWithUser(1L)))
                .andExpect(status().isOk())
                .andExpect(view().name("admin/statistics"));
    }

    @Test
    void adminPageMappingRequiresAdminRoleAndExpectedPath() throws Exception {
        Method method = AdminStatisticsPageController.class
                .getMethod("adminStatisticsPage");
        GetMapping mapping = method.getAnnotation(GetMapping.class);
        RequireRole requireRole = method.getAnnotation(RequireRole.class);

        assertThat(mapping).isNotNull();
        assertThat(mapping.value()).containsExactly("/admin/statistics");
        assertThat(requireRole).isNotNull();
        assertThat(requireRole.value()).containsExactly(3);
        assertThat(new AdminStatisticsPageController().adminStatisticsPage())
                .isEqualTo("admin/statistics");
    }

    @Test
    void adminPageTemplateContainsRequiredRegionsAndStaticAssets() throws Exception {
        assertThat(new ClassPathResource("templates/admin/statistics.html").exists()).isTrue();
        assertThat(new ClassPathResource("static/js/admin-statistics.js").exists()).isTrue();
        assertThat(new ClassPathResource("static/css/admin-statistics.css").exists()).isTrue();

        String html = readResource("templates/admin/statistics.html");
        assertThat(html).contains("id=\"user-total\"", "id=\"farmer-total\"",
                "id=\"buyer-total\"", "id=\"supply-total\"", "id=\"demand-total\"",
                "id=\"order-total\"", "id=\"total-order-amount\"",
                "id=\"order-status-body\"", "id=\"refresh-button\"",
                "全部订单金额", "包含未支付订单", "/js/admin-statistics.js",
                "/css/admin-statistics.css");
        assertThat(html).doesNotContain("<script>", "onclick=", "innerHTML");

        String script = readResource("static/js/admin-statistics.js");
        assertThat(script).contains("/api/admin/statistics/overview", "orderStatusDistribution",
                "textContent", "待确认", "已确认待支付", "已支付待发货", "已发货",
                "已完成", "toFixed(2)", "加载中");
        assertThat(script).doesNotContain("innerHTML", "/api/db/counts");

        String css = readResource("static/css/admin-statistics.css");
        assertThat(css).contains(".statistics-grid", ".stat-card", ".status-table");
    }

    @Test
    void existingAdminPagesShareUnifiedAdminLayout() throws Exception {
        String users = readResource("templates/admin/users.html");
        String orders = readResource("templates/admin/orders.html");
        String adminStatistics = readResource("templates/admin/statistics.html");
        String layout = readResource("templates/fragments/admin-layout.html");

        assertThat(layout).contains("th:fragment=\"sidebar(activeNav)\"",
                "th:fragment=\"topbar(pageTitle)\"", "id=\"current-admin-name\"",
                "data-logout", "退出登录",
                "th:href=\"@{/admin}\" href=\"/admin\"",
                "th:href=\"@{/admin/users}\" href=\"/admin/users\"",
                "th:href=\"@{/admin/orders}\" href=\"/admin/orders\"",
                "th:href=\"@{/admin/categories}\" href=\"/admin/categories\"",
                "th:href=\"@{/admin/supplies}\" href=\"/admin/supplies\"",
                "th:href=\"@{/admin/demands}\" href=\"/admin/demands\"",
                "th:href=\"@{/admin/statistics}\" href=\"/admin/statistics\"",
                "th:href=\"@{/}\" href=\"/\"");
        String[][] pages = {
                {users, "users", "/js/admin-users.js", "/css/admin-users.css"},
                {orders, "orders", "/js/admin-orders.js", "/css/admin-orders.css"},
                {adminStatistics, "statistics", "/js/admin-statistics.js",
                        "/css/admin-statistics.css"}
        };
        for (String[] page : pages) {
            assertThat(page[0]).contains(
                    "th:replace=\"~{/fragments/admin-layout :: sidebar('" + page[1] + "')}\"",
                    "th:replace=\"~{/fragments/admin-layout :: topbar(",
                    "/css/admin-layout.css", page[3], page[2], "/js/common.js");
            assertThat(page[0]).doesNotContain("fragments/common :: adminNav");
        }
        assertThat(readResource("static/css/admin-layout.css")).contains(".admin-sidebar",
                "@media (max-width: 960px)", "overflow-x: auto", ".admin-nav-link.is-active");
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
