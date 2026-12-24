package com.yxnp.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.yxnp.controller.AdminUserController;
import com.yxnp.controller.AdminUserPageController;
import com.yxnp.dto.AdminUserPageResponse;
import com.yxnp.dto.AdminUserResponse;
import com.yxnp.dto.UpdateUserStatusRequest;
import com.yxnp.entity.SysUser;
import com.yxnp.exception.AdminUserBusinessException;
import com.yxnp.exception.GlobalExceptionHandler;
import com.yxnp.mapper.SysUserMapper;
import com.yxnp.security.AuthInterceptor;
import com.yxnp.security.AuthSessionConstants;
import com.yxnp.security.CsrfInterceptor;
import com.yxnp.security.CsrfTokenManager;
import com.yxnp.security.RequireRole;
import com.yxnp.service.AdminUserService;
import java.lang.reflect.Method;
import java.time.LocalDateTime;
import java.util.Collections;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

/**
 * 管理员用户管理 Web 层的纯 MockMvc 测试。
 *
 * 使用独立的 Mock Service 与 Mock Mapper，不加载 Spring Boot、不连接数据库；
 * 同时使用真实的 CSRF 与登录拦截器，验证会话身份、角色与 CSRF 的行为。
 */
class AdminUserControllerSecurityTest {

    private static final String LIST_URL = "/api/admin/users";
    private static final String DETAIL_URL = "/api/admin/users/4";
    private static final String STATUS_URL = "/api/admin/users/4/status";

    private AdminUserService adminUserService;

    private SysUserMapper sysUserMapper;

    private CsrfTokenManager csrfTokenManager;

    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        adminUserService = mock(AdminUserService.class);
        sysUserMapper = mock(SysUserMapper.class);
        csrfTokenManager = new CsrfTokenManager();
        when(sysUserMapper.selectCurrentUserById(1L))
                .thenReturn(user(1L, "admin01", "管理员", 3, 1));
        when(sysUserMapper.selectCurrentUserById(4L))
                .thenReturn(user(4L, "buyer01", "林海", 2, 1));
        when(sysUserMapper.selectCurrentUserById(2L))
                .thenReturn(user(2L, "farmer01", "陈志强", 1, 1));

        ObjectMapper objectMapper = new ObjectMapper();
        CsrfInterceptor csrfInterceptor = new CsrfInterceptor(csrfTokenManager, objectMapper);
        AuthInterceptor authInterceptor = new AuthInterceptor(sysUserMapper, objectMapper);
        mockMvc = MockMvcBuilders.standaloneSetup(
                        new AdminUserController(adminUserService),
                        new AdminUserPageController())
                .setControllerAdvice(new GlobalExceptionHandler())
                .addMappedInterceptors(new String[]{"/api/**", "/admin/**"},
                        csrfInterceptor, authInterceptor)
                .build();
    }

    @Test
    void adminListUsesSessionAdminAndPassesFiltersToService() throws Exception {
        when(adminUserService.getAdminUsers(1L, 2, 20, " 张 ", 1, 1))
                .thenReturn(samplePage());

        mockMvc.perform(get(LIST_URL)
                        .session(sessionWithUser(1L))
                        .param("username", " 张 ")
                        .param("role", "1")
                        .param("status", "1")
                        .param("page", "2")
                        .param("pageSize", "20"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.message").value("管理员用户列表查询成功"))
                .andExpect(jsonPath("$.data.total").value(12))
                .andExpect(jsonPath("$.data.page").value(2))
                .andExpect(jsonPath("$.data.pageSize").value(20))
                .andExpect(jsonPath("$.data.totalPages").value(1))
                .andExpect(jsonPath("$.data.records[0].userId").value(4))
                .andExpect(jsonPath("$.data.records[0].username").value("buyer01"))
                .andExpect(jsonPath("$.data.records[0].realName").value("林海"))
                .andExpect(jsonPath("$.data.records[0].role").value(2))
                .andExpect(jsonPath("$.data.records[0].roleName").value("采购商"))
                .andExpect(jsonPath("$.data.records[0].phone").value("13800000004"))
                .andExpect(jsonPath("$.data.records[0].email").value("buyer01@example.com"))
                .andExpect(jsonPath("$.data.records[0].status").value(1))
                .andExpect(jsonPath("$.data.records[0].password").doesNotExist())
                .andExpect(jsonPath("$.data.records[0].passwordHash").doesNotExist());

        verify(adminUserService).getAdminUsers(1L, 2, 20, " 张 ", 1, 1);
    }

    @Test
    void adminListUsesDefaultPagingAndNullFiltersWhenParametersAreOmitted() throws Exception {
        when(adminUserService.getAdminUsers(1L, 1, 10, null, null, null))
                .thenReturn(samplePage());

        mockMvc.perform(get(LIST_URL).session(sessionWithUser(1L)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true));

        verify(adminUserService).getAdminUsers(1L, 1, 10, null, null, null);
    }

    @Test
    void anonymousAndNonAdminCannotCallAdminApis() throws Exception {
        mockMvc.perform(get(LIST_URL))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHENTICATED"));
        mockMvc.perform(get(LIST_URL).session(sessionWithUser(4L)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"));
        mockMvc.perform(get(DETAIL_URL).session(sessionWithUser(2L)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"));

        MockHttpSession farmerWithCsrf = sessionWithCsrf(4L);
        mockMvc.perform(patch(STATUS_URL)
                        .session(farmerWithCsrf)
                        .header(CsrfTokenManager.CSRF_HEADER, csrfOf(farmerWithCsrf))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":0}"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"));

        verifyNoInteractions(adminUserService);
    }

    @Test
    void adminDetailUsesSessionUserIdAndReturnsNonSensitiveUser() throws Exception {
        when(adminUserService.getUserDetail(1L, 4L)).thenReturn(sampleUser(4L, 2, 1));

        mockMvc.perform(get(DETAIL_URL).session(sessionWithUser(1L)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.message").value("管理员用户详情查询成功"))
                .andExpect(jsonPath("$.data.userId").value(4))
                .andExpect(jsonPath("$.data.username").value("buyer01"))
                .andExpect(jsonPath("$.data.roleName").value("采购商"))
                .andExpect(jsonPath("$.data.password").doesNotExist())
                .andExpect(jsonPath("$.data.passwordHash").doesNotExist());

        verify(adminUserService).getUserDetail(1L, 4L);
    }

    @Test
    void adminPatchUsesSessionIdCsrfAndIgnoresClientSuppliedIdentityFields() throws Exception {
        when(adminUserService.updateUserStatus(eq(1L), eq(4L), any(UpdateUserStatusRequest.class)))
                .thenReturn(sampleUser(4L, 2, 0));
        MockHttpSession session = sessionWithCsrf(1L);

        mockMvc.perform(patch(STATUS_URL)
                        .session(session)
                        .header(CsrfTokenManager.CSRF_HEADER, csrfOf(session))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":0,\"adminId\":999,\"role\":3,\"username\":\"hacked\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.message").value("用户状态更新成功"))
                .andExpect(jsonPath("$.data.userId").value(4))
                .andExpect(jsonPath("$.data.status").value(0))
                .andExpect(jsonPath("$.data.password").doesNotExist());

        ArgumentCaptor<UpdateUserStatusRequest> captor =
                ArgumentCaptor.forClass(UpdateUserStatusRequest.class);
        verify(adminUserService).updateUserStatus(eq(1L), eq(4L), captor.capture());
        assertThat(captor.getValue().getStatus()).isEqualTo(0);
    }

    @Test
    void adminPatchRequiresValidCsrfAndLoggedInSession() throws Exception {
        MockHttpSession withoutCsrf = sessionWithUser(1L);
        mockMvc.perform(patch(STATUS_URL)
                        .session(withoutCsrf)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":0}"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("CSRF_INVALID"));

        MockHttpSession adminWithCsrf = sessionWithCsrf(1L);
        mockMvc.perform(patch(STATUS_URL)
                        .session(adminWithCsrf)
                        .header(CsrfTokenManager.CSRF_HEADER, "wrong-token")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":0}"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("CSRF_INVALID"));

        MockHttpSession noLogin = new MockHttpSession();
        String token = csrfTokenManager.getOrCreateToken(noLogin);
        mockMvc.perform(patch(STATUS_URL)
                        .session(noLogin)
                        .header(CsrfTokenManager.CSRF_HEADER, token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":0}"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHENTICATED"));

        verifyNoInteractions(adminUserService);
    }

    @Test
    void adminBusinessErrorsKeepTheirHttpStatusAndCode() throws Exception {
        when(adminUserService.updateUserStatus(eq(1L), eq(4L), any(UpdateUserStatusRequest.class)))
                .thenThrow(AdminUserBusinessException.cannotDisableSelf())
                .thenThrow(AdminUserBusinessException.cannotManageAdmin())
                .thenThrow(AdminUserBusinessException.userNotFound())
                .thenThrow(AdminUserBusinessException.invalidRequest("非法状态"));
        MockHttpSession session = sessionWithCsrf(1L);

        performAdminPatch(session, "{\"status\":0}")
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("CANNOT_DISABLE_SELF"));
        performAdminPatch(session, "{\"status\":0}")
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("CANNOT_MANAGE_ADMIN"));
        performAdminPatch(session, "{\"status\":0}")
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("USER_NOT_FOUND"));
        performAdminPatch(session, "{\"status\":0}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_REQUEST"))
                .andExpect(jsonPath("$.message").value("非法状态"));
    }

    @Test
    void disabledAdminAndMalformedQueryAreRejectedBeforeService() throws Exception {
        when(sysUserMapper.selectCurrentUserById(1L))
                .thenReturn(user(1L, "admin01", "管理员", 3, 0));
        mockMvc.perform(get(LIST_URL).session(sessionWithUser(1L)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("ACCOUNT_DISABLED"));

        when(sysUserMapper.selectCurrentUserById(1L))
                .thenReturn(user(1L, "admin01", "管理员", 3, 1));
        mockMvc.perform(get(LIST_URL).session(sessionWithUser(1L)).param("role", "not-a-number"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_REQUEST"));

        verifyNoInteractions(adminUserService);
    }

    @Test
    void adminPageRedirectsAnonymousAndNonAdminAndDeclaresAdminRole() throws Exception {
        mockMvc.perform(get("/admin/users"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/login"));
        mockMvc.perform(get("/admin/users").session(sessionWithUser(4L)))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/forbidden"));

        Method method = AdminUserPageController.class.getMethod("adminUsersPage");
        RequireRole requireRole = method.getAnnotation(RequireRole.class);
        assertThat(requireRole).isNotNull();
        assertThat(requireRole.value()).containsExactly(3);
        verifyNoInteractions(adminUserService);
    }

    private org.springframework.test.web.servlet.ResultActions performAdminPatch(
            MockHttpSession session, String body) throws Exception {
        return mockMvc.perform(patch(STATUS_URL)
                .session(session)
                .header(CsrfTokenManager.CSRF_HEADER, csrfOf(session))
                .contentType(MediaType.APPLICATION_JSON)
                .content(body));
    }

    private MockHttpSession sessionWithUser(Long userId) {
        MockHttpSession session = new MockHttpSession();
        session.setAttribute(AuthSessionConstants.AUTH_USER_ID, userId);
        return session;
    }

    private MockHttpSession sessionWithCsrf(Long userId) {
        MockHttpSession session = sessionWithUser(userId);
        csrfTokenManager.getOrCreateToken(session);
        return session;
    }

    private String csrfOf(MockHttpSession session) {
        return (String) session.getAttribute(AuthSessionConstants.AUTH_CSRF_TOKEN);
    }

    private AdminUserPageResponse samplePage() {
        return new AdminUserPageResponse(Collections.singletonList(sampleUser(4L, 2, 1)),
                12L, 2, 20);
    }

    private AdminUserResponse sampleUser(Long id, int role, int status) {
        String roleName = role == 1 ? "农户" : (role == 2 ? "采购商" : "管理员");
        return new AdminUserResponse(id, "buyer01", "林海", role, roleName,
                "13800000004", "buyer01@example.com", status,
                LocalDateTime.of(2026, 12, 23, 10, 0, 0),
                LocalDateTime.of(2026, 12, 23, 10, 1, 0));
    }

    private SysUser user(Long id, String username, String realName, int role, int status) {
        SysUser user = new SysUser();
        user.setId(id);
        user.setUsername(username);
        user.setPassword("$2a$10$storedPasswordHashForTestOnly");
        user.setRealName(realName);
        user.setRole(role);
        user.setPhone("13800000004");
        user.setEmail(username + "@example.com");
        user.setAvatar("/avatar/" + id + ".png");
        user.setStatus(status);
        user.setCreateTime(LocalDateTime.of(2026, 12, 23, 10, 0, 0));
        user.setUpdateTime(LocalDateTime.of(2026, 12, 23, 10, 1, 0));
        return user;
    }
}
