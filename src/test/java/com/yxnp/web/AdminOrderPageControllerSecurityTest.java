package com.yxnp.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.yxnp.controller.AdminOrderPageController;
import com.yxnp.entity.SysUser;
import com.yxnp.exception.GlobalExceptionHandler;
import com.yxnp.mapper.SysUserMapper;
import com.yxnp.security.AuthInterceptor;
import com.yxnp.security.AuthSessionConstants;
import com.yxnp.security.CsrfInterceptor;
import com.yxnp.security.CsrfTokenManager;
import com.yxnp.security.RequireRole;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.ClassPathResource;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.util.StreamUtils;
import org.springframework.web.bind.annotation.GetMapping;

/**
 * 管理员订单页面入口的权限与模板约定测试，不加载 Spring Boot、不连接数据库。
 */
class AdminOrderPageControllerSecurityTest {

    private SysUserMapper sysUserMapper;

    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        sysUserMapper = mock(SysUserMapper.class);
        when(sysUserMapper.selectCurrentUserById(1L))
                .thenReturn(user(1L, "admin", "系统管理员", 3, 1));
        when(sysUserMapper.selectCurrentUserById(4L))
                .thenReturn(user(4L, "buyer01", "林海", 2, 1));
        when(sysUserMapper.selectCurrentUserById(2L))
                .thenReturn(user(2L, "farmer01", "陈志强", 1, 1));

        ObjectMapper objectMapper = new ObjectMapper();
        CsrfInterceptor csrfInterceptor = new CsrfInterceptor(new CsrfTokenManager(), objectMapper);
        AuthInterceptor authInterceptor = new AuthInterceptor(sysUserMapper, objectMapper);
        mockMvc = MockMvcBuilders.standaloneSetup(new AdminOrderPageController())
                .setControllerAdvice(new GlobalExceptionHandler())
                .addMappedInterceptors(new String[]{"/api/**", "/admin/**"},
                        csrfInterceptor, authInterceptor)
                .build();
    }

    @Test
    void adminPageRejectsAnonymousAndNonAdmin() throws Exception {
        mockMvc.perform(get("/admin/orders"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHENTICATED"));
        mockMvc.perform(get("/admin/orders").session(sessionWithUser(4L)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"));
        mockMvc.perform(get("/admin/orders").session(sessionWithUser(2L)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"));
    }

    @Test
    void adminPageMappingRequiresAdminRoleAndReturnsExpectedView() throws Exception {
        Method method = AdminOrderPageController.class.getMethod("adminOrdersPage");
        GetMapping mapping = method.getAnnotation(GetMapping.class);
        RequireRole requireRole = method.getAnnotation(RequireRole.class);

        assertThat(mapping).isNotNull();
        assertThat(mapping.value()).containsExactly("/admin/orders");
        assertThat(requireRole).isNotNull();
        assertThat(requireRole.value()).containsExactly(3);
        assertThat(new AdminOrderPageController().adminOrdersPage()).isEqualTo("admin/orders");
    }

    @Test
    void adminPageTemplateAndStaticAssetsExist() throws Exception {
        assertThat(new ClassPathResource("templates/admin/orders.html").exists()).isTrue();
        assertThat(new ClassPathResource("static/js/admin-orders.js").exists()).isTrue();
        assertThat(new ClassPathResource("static/css/admin-orders.css").exists()).isTrue();

        String html = readResource("templates/admin/orders.html");
        assertThat(html).contains("id=\"filter-form\"", "name=\"orderNo\"", "name=\"status\"",
                "name=\"payStatus\"", "name=\"buyerId\"", "name=\"farmerId\"",
                "name=\"startTime\"", "name=\"endTime\"", "name=\"sort\"",
                "id=\"order-detail-dialog\"", "/js/admin-orders.js", "/css/admin-orders.css");
        assertThat(html).contains("type=\"date\"", "type=\"number\"");
        assertThat(readResource("static/js/admin-orders.js"))
                .contains("/api/orders/admin?", "/api/orders/admin/", "buyerName", "farmerName",
                        "startTime", "endTime");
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
        try (java.io.InputStream input = new ClassPathResource(path).getInputStream()) {
            return StreamUtils.copyToString(input, StandardCharsets.UTF_8);
        }
    }
}
