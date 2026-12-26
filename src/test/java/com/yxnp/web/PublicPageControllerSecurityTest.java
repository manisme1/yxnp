package com.yxnp.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.view;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.yxnp.controller.AdminOrderPageController;
import com.yxnp.controller.AdminStatisticsPageController;
import com.yxnp.controller.AdminUserPageController;
import com.yxnp.controller.AuthPageController;
import com.yxnp.controller.BuyerPageController;
import com.yxnp.controller.FarmerPageController;
import com.yxnp.controller.HomeController;
import com.yxnp.controller.PageErrorController;
import com.yxnp.controller.RoleHomePageController;
import com.yxnp.entity.SysUser;
import com.yxnp.mapper.SysUserMapper;
import com.yxnp.security.AuthInterceptor;
import com.yxnp.security.AuthSessionConstants;
import com.yxnp.security.CsrfInterceptor;
import com.yxnp.security.CsrfTokenManager;
import com.yxnp.security.RequireRole;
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
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.View;
import org.springframework.web.servlet.ViewResolver;

/**
 * 第十阶段公共页面、登录注册页、角色入口和页面认证跳转的纯 MockMvc 测试。
 * 不加载 Spring Boot、不连接数据库。
 */
class PublicPageControllerSecurityTest {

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
                // 仅验证页面路由和视图名，不实际渲染 Thymeleaf 模板。
            }
        };
        mockMvc = MockMvcBuilders.standaloneSetup(
                        new HomeController(),
                        new AuthPageController(),
                        new BuyerPageController(),
                        new FarmerPageController(),
                        new RoleHomePageController(),
                        new PageErrorController(),
                        new AdminUserPageController(),
                        new AdminOrderPageController(),
                        new AdminStatisticsPageController(),
                        new ApiProbeController())
                .setViewResolvers(stubResolver)
                .addMappedInterceptors(new String[]{"/api/**", "/admin/**", "/buyer/**", "/farmer/**"},
                        new CsrfInterceptor(new CsrfTokenManager(), objectMapper),
                        new AuthInterceptor(sysUserMapper, objectMapper))
                .build();
    }

    @Test
    void publicPagesAreAccessibleWithoutLoginAndReturnExpectedViews() throws Exception {
        mockMvc.perform(get("/"))
                .andExpect(status().isOk())
                .andExpect(view().name("index"));
        mockMvc.perform(get("/login"))
                .andExpect(status().isOk())
                .andExpect(view().name("auth/login"));
        mockMvc.perform(get("/register"))
                .andExpect(status().isOk())
                .andExpect(view().name("auth/register"));
        mockMvc.perform(get("/forgot-password"))
                .andExpect(status().isOk())
                .andExpect(view().name("auth/forgot-password"));
        mockMvc.perform(get("/forbidden"))
                .andExpect(status().isForbidden())
                .andExpect(view().name("error/403"));
    }

    @Test
    void protectedPagesRedirectAnonymousUsersToLogin() throws Exception {
        mockMvc.perform(get("/buyer"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/login"));
        mockMvc.perform(get("/farmer"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/login"));
        mockMvc.perform(get("/admin/users"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/login"));
    }

    @Test
    void rolePagesEnforceRoleAndRenderRoleHomeForCorrectRole() throws Exception {
        mockMvc.perform(get("/buyer").session(sessionWithUser(4L)))
                .andExpect(status().isOk())
                .andExpect(view().name("buyer/home"));
        mockMvc.perform(get("/farmer").session(sessionWithUser(2L)))
                .andExpect(status().isOk())
                .andExpect(view().name("farmer/home"));
        mockMvc.perform(get("/farmer").session(sessionWithUser(4L)))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/forbidden"));
        mockMvc.perform(get("/buyer").session(sessionWithUser(2L)))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/forbidden"));
    }

    @Test
    void adminCanOpenExistingPagesAfterPageAuthChange() throws Exception {
        mockMvc.perform(get("/admin/users").session(sessionWithUser(1L)))
                .andExpect(status().isOk())
                .andExpect(view().name("admin/users"));
        mockMvc.perform(get("/admin/orders").session(sessionWithUser(1L)))
                .andExpect(status().isOk())
                .andExpect(view().name("admin/orders"));
        mockMvc.perform(get("/admin/statistics").session(sessionWithUser(1L)))
                .andExpect(status().isOk())
                .andExpect(view().name("admin/statistics"));
    }

    @Test
    void apiRequestsKeepJsonErrorsAndRoleEnforcement() throws Exception {
        mockMvc.perform(get("/api/test/admin-only"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.code").value("UNAUTHENTICATED"));
        mockMvc.perform(get("/api/test/admin-only").session(sessionWithUser(4L)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.code").value("FORBIDDEN"));
        mockMvc.perform(get("/api/test/admin-only").session(sessionWithUser(1L)))
                .andExpect(status().isOk());
    }

    @Test
    void homePageIsBusinessPortalWithoutDevelopmentDatabaseDetails() throws Exception {
        assertThat(new ClassPathResource("templates/index.html").exists()).isTrue();
        String html = readResource("templates/index.html");
        assertThat(html).contains("粤乡农品", "data-role-link", "data-current-user",
                "data-guest-only", "登录系统", "注册账号",
                "th:replace=\"~{/fragments/common :: siteHeader}\"",
                "th:replace=\"~{/fragments/common :: siteFooter}\"", "/js/common.js");
        assertThat(html).doesNotContain("databaseHealth", "MySQL", "业务表数量",
                "第三阶段基础环境验证首页", "暂不提供登录或业务功能");
    }

    @Test
    void loginAndRegisterTemplatesUseExpectedFieldsAndFragment() throws Exception {
        String common = readResource("templates/fragments/common.html");
        assertThat(common).contains("th:fragment=\"siteHeader\"",
                "th:fragment=\"adminNav\"", "th:fragment=\"siteFooter\"",
                "data-auth-area", "data-guest-only", "data-auth-only", "data-admin-only",
                "data-current-user", "data-role-link", "data-logout", "退出登录",
                "th:href=\"@{/login}\"", "th:href=\"@{/register}\"");

        String login = readResource("templates/auth/login.html");
        assertThat(login).contains("id=\"login-form\"", "id=\"login-username\"",
                "name=\"username\"", "id=\"login-password\"", "name=\"password\"",
                "id=\"login-message\"", "id=\"login-submit\"", "/js/auth-login.js",
                "th:href=\"@{/forgot-password}\"", "忘记密码",
                "th:replace=\"~{/fragments/common :: siteHeader}\"", "/js/common.js");
        assertThat(login).doesNotContain("<script>", "onclick=", "innerHTML");

        String register = readResource("templates/auth/register.html");
        assertThat(register).contains("id=\"register-form\"", "name=\"username\"",
                "name=\"password\"", "name=\"confirmPassword\"", "id=\"register-confirm-password\"",
                "name=\"realName\"", "name=\"role\"", "name=\"phone\"", "name=\"email\"",
                "id=\"register-message\"", "id=\"register-success\"",
                "option value=\"1\"", "option value=\"2\"", "/js/auth-register.js",
                "th:replace=\"~{/fragments/common :: siteHeader}\"", "/js/common.js");
        assertThat(register).doesNotContain("<option value=\"3\"", "注册管理员");

        String forgotPassword = readResource("templates/auth/forgot-password.html");
        assertThat(forgotPassword).contains("id=\"password-reset-code-form\"",
                "id=\"password-reset-form\"", "id=\"password-reset-username\"",
                "id=\"password-reset-phone\"", "id=\"password-reset-verification-code\"",
                "id=\"password-reset-new-password\"", "id=\"password-reset-confirm-password\"",
                "name=\"verificationCode\"", "name=\"newPassword\"", "name=\"confirmPassword\"",
                "id=\"password-reset-code\"", "id=\"password-reset-message\"",
                "不会发送真实短信", "非真实短信", "5 分钟内有效", "60 秒内不能重复获取",
                "/js/auth-forgot-password.js", "/js/common.js",
                "th:href=\"@{/login}\"");
        assertThat(forgotPassword).doesNotContain("<script>", "onclick=", "innerHTML");

        String roleHome = readResource("templates/role-home.html");
        assertThat(roleHome).contains("workspaceTitle", "roleCode",
                "th:replace=\"~{/fragments/common :: siteHeader}\"", "/js/common.js");
    }

    @Test
    void frontendScriptsUseSharedCsrfAndApiEndpoints() throws Exception {
        String common = readResource("static/js/common.js");
        assertThat(common).contains("/api/auth/csrf", "X-CSRF-Token",
                "credentials: 'same-origin'", "requestJson", "/api/auth/logout",
                "requestJson", "destinationForRole", "textContent");

        String login = readResource("static/js/auth-login.js");
        assertThat(login).contains("/api/auth/login", "window.Yxnp.requestJson",
                "destinationForRole", "window.location.assign", "clearAuthState");
        assertThat(login).doesNotContain("/api/auth/csrf", "innerHTML", "eval(");

        String register = readResource("static/js/auth-register.js");
        assertThat(register).contains("/api/auth/register", "window.Yxnp.requestJson",
                "register-confirm-password", "role: role", "window.Yxnp.showMessage");
        assertThat(register).doesNotContain("/api/auth/login", "window.location.assign", "innerHTML");

        String forgotPassword = readResource("static/js/auth-forgot-password.js");
        assertThat(forgotPassword).contains("/api/auth/password-reset/code",
                "/api/auth/password-reset", "window.Yxnp.requestJson",
                "verificationCode: code", "newPassword: newPassword",
                "confirmPassword: confirmPassword", "codeDisplay.textContent = code",
                "clearAuthState", "window.location.assign('/login?reset=1')",
                "password-reset-code-form", "password-reset-form");
        assertThat(forgotPassword).doesNotContain("innerHTML", "eval(", "document.write",
                "/api/auth/csrf", "localStorage", "sessionStorage");

        String loginScript = readResource("static/js/auth-login.js");
        assertThat(loginScript).contains("query.get('reset') === '1'", "密码重置成功，请使用新密码登录");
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

    @RestController
    static class ApiProbeController {

        @GetMapping("/api/test/admin-only")
        @RequireRole(3)
        public String adminOnly() {
            return "ok";
        }
    }
}
