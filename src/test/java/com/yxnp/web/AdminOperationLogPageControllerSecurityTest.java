package com.yxnp.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.view;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.yxnp.controller.AdminOperationLogPageController;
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
 * 管理员操作日志页面权限、模板和静态资源契约测试，不加载 Spring Boot、不连接数据库。
 */
class AdminOperationLogPageControllerSecurityTest {

    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        SysUserMapper sysUserMapper = mock(SysUserMapper.class);
        when(sysUserMapper.selectCurrentUserById(1L))
                .thenReturn(user(1L, "admin", 3, 1));
        when(sysUserMapper.selectCurrentUserById(2L))
                .thenReturn(user(2L, "farmer01", 1, 1));
        when(sysUserMapper.selectCurrentUserById(4L))
                .thenReturn(user(4L, "buyer01", 2, 1));
        ObjectMapper objectMapper = new ObjectMapper();
        ViewResolver stubResolver = (viewName, locale) -> new View() {
            @Override
            public String getContentType() {
                return "text/html;charset=UTF-8";
            }

            @Override
            public void render(Map<String, ?> model, HttpServletRequest request,
                               HttpServletResponse response) {
                // 仅验证 controller 返回视图名，不实际渲染 Thymeleaf 页面。
            }
        };
        mockMvc = MockMvcBuilders.standaloneSetup(new AdminOperationLogPageController())
                .setControllerAdvice(new GlobalExceptionHandler())
                .setViewResolvers(stubResolver)
                .addMappedInterceptors(new String[]{"/api/**", "/admin/**"},
                        new CsrfInterceptor(new CsrfTokenManager(), objectMapper),
                        new AuthInterceptor(sysUserMapper, objectMapper))
                .build();
    }

    @Test
    void adminPageRedirectsAnonymousAndNonAdmin() throws Exception {
        mockMvc.perform(get("/admin/operation-logs"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/login"));
        mockMvc.perform(get("/admin/operation-logs").session(sessionWithUser(4L)))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/forbidden"));
        mockMvc.perform(get("/admin/operation-logs").session(sessionWithUser(2L)))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/forbidden"));
    }

    @Test
    void adminCanOpenOperationLogsAndReceivesExpectedView() throws Exception {
        mockMvc.perform(get("/admin/operation-logs").session(sessionWithUser(1L)))
                .andExpect(status().isOk())
                .andExpect(view().name("admin/operation-logs"));
    }

    @Test
    void pageMappingAndRoleAreDeclaredOnControllerMethod() throws Exception {
        Method method = AdminOperationLogPageController.class
                .getMethod("adminOperationLogsPage");
        GetMapping mapping = method.getAnnotation(GetMapping.class);
        RequireRole requireRole = method.getAnnotation(RequireRole.class);

        assertThat(mapping).isNotNull();
        assertThat(mapping.value()).containsExactly("/admin/operation-logs");
        assertThat(requireRole).isNotNull();
        assertThat(requireRole.value()).containsExactly(3);
        assertThat(new AdminOperationLogPageController().adminOperationLogsPage())
                .isEqualTo("admin/operation-logs");
    }

    @Test
    void operationLogsTemplateContainsFiltersTableAndStaticAssets() throws Exception {
        assertThat(new ClassPathResource("templates/admin/operation-logs.html").exists()).isTrue();
        assertThat(new ClassPathResource("static/js/admin-operation-logs.js").exists()).isTrue();
        assertThat(new ClassPathResource("static/css/admin-operation-logs.css").exists()).isTrue();

        String html = readResource("templates/admin/operation-logs.html");
        assertThat(html).contains(
                "th:replace=\"~{/fragments/admin-layout :: sidebar('operation-logs')}\"",
                "th:replace=\"~{/fragments/admin-layout :: topbar('操作日志')}\"",
                "/css/admin-layout.css", "/css/admin-operation-logs.css",
                "/js/common.js", "/js/admin-business-common.js", "/js/admin-operation-logs.js",
                "id=\"operation-log-filter\"", "id=\"filter-username\"",
                "id=\"filter-operation-type\"", "id=\"filter-start-time\"",
                "id=\"filter-end-time\"", "id=\"search-button\"", "id=\"reset-button\"",
                "id=\"operation-log-table-body\"", "id=\"previous-page\"",
                "id=\"page-summary\"", "id=\"next-page\"", "id=\"total-summary\"",
                "用户名关键字", "操作类型", "开始日期", "结束日期",
                "操作用户", "用户角色", "操作描述", "请求方法", "请求路径", "IP 地址", "操作时间",
                "开始日期和结束日期均包含当天", "不记录密码", "AUTH_LOGIN",
                "SUPPLY_CREATE", "DEMAND_AUDIT", "ORDER_CONFIRM", "CHAT_SEND_TEXT",
                "CHAT_SEND_PRODUCT_CARD");
        assertThat(html).doesNotContain("<script>", "onclick=", "innerHTML");
    }

    @Test
    void operationLogsScriptUsesJsonRequestDomApisAndPagination() throws Exception {
        String script = readResource("static/js/admin-operation-logs.js");
        assertThat(script).contains(
                "/api/admin/operation-logs", "/api/auth/me", "AdminUi.request",
                "username", "operationType", "startTime", "endTime", "pageSize",
                "operation-log-table-body", "previous-page", "next-page", "page-summary",
                "total-summary", "textContent", "loadLogs", "TYPE_LABELS");
        assertThat(script).doesNotContain("innerHTML", "eval(", "document.write");

        String css = readResource("static/css/admin-operation-logs.css");
        assertThat(css).contains(".operation-log-filter-form", ".operation-log-table",
                ".operation-log-page", "@media (max-width: 800px)");
    }

    @Test
    void sidebarEntryLinksToOperationLogsAndSupportsActiveState() throws Exception {
        String layout = readResource("templates/fragments/admin-layout.html");
        assertThat(layout).contains(
                "th:href=\"@{/admin/operation-logs}\" href=\"/admin/operation-logs\"",
                "th:classappend=\"${activeNav == 'operation-logs'} ? ' is-active' : ''\"",
                "th:attr=\"aria-current=${activeNav == 'operation-logs'} ? 'page' : null\"",
                ">操作日志</a>");
    }

    private MockHttpSession sessionWithUser(Long userId) {
        MockHttpSession session = new MockHttpSession();
        session.setAttribute(AuthSessionConstants.AUTH_USER_ID, userId);
        return session;
    }

    private SysUser user(Long id, String username, int role, int status) {
        SysUser user = new SysUser();
        user.setId(id);
        user.setUsername(username);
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
