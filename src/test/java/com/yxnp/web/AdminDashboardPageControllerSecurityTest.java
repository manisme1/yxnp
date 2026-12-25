package com.yxnp.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.view;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.yxnp.controller.AdminDashboardPageController;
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
 * 管理员工作台入口、角色权限、真实数据来源与统一布局的资源约定测试。
 * 不加载 Spring Boot，不连接数据库。
 */
class AdminDashboardPageControllerSecurityTest {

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
                // 仅验证 controller 返回的视图名，实际模板渲染由 rendering 测试覆盖。
            }
        };
        mockMvc = MockMvcBuilders.standaloneSetup(new AdminDashboardPageController())
                .setControllerAdvice(new GlobalExceptionHandler())
                .setViewResolvers(stubResolver)
                .addMappedInterceptors(new String[]{"/api/**", "/admin/**"},
                        new CsrfInterceptor(new CsrfTokenManager(), objectMapper),
                        new AuthInterceptor(sysUserMapper, objectMapper))
                .build();
    }

    @Test
    void dashboardRedirectsAnonymousToLoginAndNonAdminToForbidden() throws Exception {
        mockMvc.perform(get("/admin"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/login"));
        mockMvc.perform(get("/admin").session(sessionWithUser(4L)))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/forbidden"));
        mockMvc.perform(get("/admin").session(sessionWithUser(2L)))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/forbidden"));
    }

    @Test
    void adminCanOpenDashboardAndReceivesExpectedView() throws Exception {
        mockMvc.perform(get("/admin").session(sessionWithUser(1L)))
                .andExpect(status().isOk())
                .andExpect(view().name("admin/dashboard"));
    }

    @Test
    void dashboardMappingRequiresAdminRoleAtRootPath() throws Exception {
        Method method = AdminDashboardPageController.class.getMethod("adminDashboardPage");
        GetMapping mapping = method.getAnnotation(GetMapping.class);
        RequireRole requireRole = method.getAnnotation(RequireRole.class);

        assertThat(mapping).isNotNull();
        assertThat(mapping.value()).containsExactly("/admin");
        assertThat(requireRole).isNotNull();
        assertThat(requireRole.value()).containsExactly(3);
        assertThat(new AdminDashboardPageController().adminDashboardPage())
                .isEqualTo("admin/dashboard");
    }

    @Test
    void dashboardTemplateContainsRealDataSlotsNavigationAndNoChartDependency() throws Exception {
        assertThat(new ClassPathResource("templates/admin/dashboard.html").exists()).isTrue();
        assertThat(new ClassPathResource("templates/fragments/admin-layout.html").exists())
                .isTrue();
        assertThat(new ClassPathResource("static/css/admin-layout.css").exists()).isTrue();
        assertThat(new ClassPathResource("static/css/admin-dashboard.css").exists()).isTrue();
        assertThat(new ClassPathResource("static/js/admin-dashboard.js").exists()).isTrue();

        String html = readResource("templates/admin/dashboard.html");
        assertThat(html).contains(
                "th:replace=\"~{/fragments/admin-layout :: sidebar('dashboard')}\"",
                "th:replace=\"~{/fragments/admin-layout :: topbar('工作台')}\"",
                "/css/admin-layout.css", "/css/admin-dashboard.css",
                "/js/admin-business-common.js", "/js/admin-dashboard.js",
                "dashboard-user-total", "dashboard-supply-total",
                "dashboard-order-total", "dashboard-total-order-amount",
                "dashboard-pending-supply-total", "dashboard-pending-demand-total",
                "dashboard-refresh-button", "快捷入口",
                "th:href=\"@{/admin/users}\" href=\"/admin/users\"",
                "th:href=\"@{/admin/orders}\" href=\"/admin/orders\"",
                "th:href=\"@{/admin/categories}\" href=\"/admin/categories\"",
                "th:href=\"@{/admin/supplies}\" href=\"/admin/supplies\"",
                "th:href=\"@{/admin/demands}\" href=\"/admin/demands\"",
                "th:href=\"@{/admin/statistics}\" href=\"/admin/statistics\"");
        assertThat(html).doesNotContain("innerHTML", "onclick=", "<canvas", "订单趋势",
                "增长率", "成交额", "cdn.jsdelivr.net", "unpkg.com");
    }

    @Test
    void dashboardScriptUsesApprovedEndpointsAndIsolatesFailures() throws Exception {
        String script = readResource("static/js/admin-dashboard.js");
        assertThat(script).contains("/api/admin/statistics/overview",
                "/api/admin/supplies/pending?page=1&pageSize=1",
                "/api/admin/demands?page=1&pageSize=1&auditStatus=0",
                "Promise.allSettled([", "api.request(OVERVIEW_URL)",
                "api.request(PENDING_SUPPLY_URL)", "api.request(PENDING_DEMAND_URL)",
                "formatInteger(data ? data.total : null)",
                "field[2](data ? data[field[0]] : null)",
                "loading ? '加载中…' : '—'",
                "data ? data[field[0]] : null");
        assertThat(script).doesNotContain("innerHTML", "eval(", "Math.random",
                "farmerTotal", "buyerTotal", "demandTotal", "orderStatusDistribution",
                "增长率", "成交额");
    }

    @Test
    void adminRoleDefaultDestinationAndExistingFormDataHandlingArePreserved() throws Exception {
        String common = readResource("static/js/common.js").replace("\r\n", "\n");
        int adminBranch = common.indexOf("if (Number(role) === 3) {");
        assertThat(adminBranch).isGreaterThanOrEqualTo(0);
        int roleFallback = common.indexOf("return '/';", adminBranch);
        assertThat(common.substring(adminBranch, roleFallback))
                .contains("return '/admin';")
                .doesNotContain("return '/admin/users';");
        assertThat(common).contains("options.body instanceof FormData",
                "fetchOptions.body = options.body;",
                "由浏览器自动生成 multipart boundary，不能手动设置 Content-Type。");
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
