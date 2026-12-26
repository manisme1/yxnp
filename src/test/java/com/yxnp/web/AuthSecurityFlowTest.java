package com.yxnp.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.spy;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.head;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.options;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.yxnp.common.ApiResponse;
import com.yxnp.common.DatabaseTableCountResult;
import com.yxnp.controller.AuthController;
import com.yxnp.controller.DatabaseTableCountController;
import com.yxnp.dto.ChangePasswordRequest;
import com.yxnp.dto.LoginRequest;
import com.yxnp.dto.PasswordResetCodeRequest;
import com.yxnp.dto.PasswordResetCodeResponse;
import com.yxnp.dto.PasswordResetRequest;
import com.yxnp.dto.RegisterRequest;
import com.yxnp.dto.UpdateProfileRequest;
import com.yxnp.entity.SysUser;
import com.yxnp.exception.AuthException;
import com.yxnp.exception.GlobalExceptionHandler;
import com.yxnp.mapper.SysUserMapper;
import com.yxnp.security.AuthInterceptor;
import com.yxnp.security.AuthSessionConstants;
import com.yxnp.security.CsrfInterceptor;
import com.yxnp.security.CsrfTokenManager;
import com.yxnp.security.LoginUser;
import com.yxnp.security.RequireRole;
import com.yxnp.service.AuthService;
import com.yxnp.service.DatabaseHealthService;
import com.yxnp.service.PasswordResetService;
import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 第二批登录鉴权流程的 MockMvc 测试。
 * 全部使用 Mock Mapper / Mock Service，不加载 Spring Boot、不连接 yxnp 数据库。
 */
class AuthSecurityFlowTest {

    private static final String LOGIN_JSON =
            "{\"username\":\"buyer01\",\"password\":\"Correct#123\"}";

    private static final String REGISTER_JSON =
            "{\"username\":\"new_farmer\",\"password\":\"Register#2026\","
                    + "\"realName\":\"张三\",\"role\":1,\"phone\":\"13800000000\","
                    + "\"email\":\"new@example.com\"}";

    private static final String UPDATE_PROFILE_JSON =
            "{\"realName\":\"新姓名\",\"phone\":\"13900001111\","
                    + "\"email\":\"new@example.com\"}";

    private static final String CHANGE_PASSWORD_JSON =
            "{\"oldPassword\":\"OldPass#2026\",\"newPassword\":\"NewPass#2026\","
                    + "\"confirmPassword\":\"NewPass#2026\"}";

    private static final String PASSWORD_RESET_CODE_JSON =
            "{\"username\":\"buyer01\",\"phone\":\"13800000004\"}";

    private static final String PASSWORD_RESET_JSON =
            "{\"username\":\"buyer01\",\"phone\":\"13800000004\","
                    + "\"verificationCode\":\"123456\","
                    + "\"newPassword\":\"NewPass#2026\","
                    + "\"confirmPassword\":\"NewPass#2026\"}";

    private AuthService authService;

    private PasswordResetService passwordResetService;

    private SysUserMapper sysUserMapper;

    private DatabaseHealthService databaseHealthService;

    private CsrfTokenManager csrfTokenManager;

    private CsrfInterceptor csrfInterceptor;

    private AuthInterceptor authInterceptorSpy;

    private MockMvc mockMvc;

    private TestController testController;

    @BeforeEach
    void setUp() {
        authService = mock(AuthService.class);
        passwordResetService = mock(PasswordResetService.class);
        sysUserMapper = mock(SysUserMapper.class);
        databaseHealthService = mock(DatabaseHealthService.class);
        csrfTokenManager = new CsrfTokenManager();
        ObjectMapper objectMapper = new ObjectMapper();
        csrfInterceptor = new CsrfInterceptor(csrfTokenManager, objectMapper);
        authInterceptorSpy = spy(new AuthInterceptor(sysUserMapper, objectMapper));
        testController = new TestController();

        AuthController authController = new AuthController(
                authService, passwordResetService, csrfTokenManager,
                "JSESSIONID", "/", true, false, "Lax");
        DatabaseTableCountController databaseTableCountController =
                new DatabaseTableCountController(databaseHealthService);

        mockMvc = MockMvcBuilders.standaloneSetup(
                        authController, databaseTableCountController, testController)
                .setControllerAdvice(new GlobalExceptionHandler())
                .addMappedInterceptors(new String[]{"/api/**"}, csrfInterceptor, authInterceptorSpy)
                .build();
        mockMvc.getDispatcherServlet().setDispatchOptionsRequest(true);
    }

    @Test
    void anonymousCsrfEndpointIssuesTokenWithoutExposingSessionId() throws Exception {
        MvcResult result = mockMvc.perform(get("/api/auth/csrf"))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.token").isNotEmpty())
                .andReturn();

        MockHttpSession session = (MockHttpSession) result.getRequest().getSession(false);
        assertThat(session).isNotNull();
        String token = (String) session.getAttribute(AuthSessionConstants.AUTH_CSRF_TOKEN);
        String body = result.getResponse().getContentAsString(StandardCharsets.UTF_8);
        assertThat(token).hasSize(43);
        assertThat(body).contains(token);
        assertThat(body).doesNotContain(session.getId()).doesNotContain("JSESSIONID");
        assertThat(session.getAttribute(AuthSessionConstants.AUTH_USER_ID)).isNull();
    }

    @Test
    void loginWithoutCsrfTokenIsRejectedBeforeAuthAndController() throws Exception {
        MvcResult result = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(LOGIN_JSON))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.code").value("CSRF_INVALID"))
                .andReturn();

        verify(authInterceptorSpy, never()).preHandle(any(), any(), any());
        verifyNoInteractions(authService);
        assertThat(result.getResponse().getContentAsString(StandardCharsets.UTF_8))
                .doesNotContain("Exception");
    }

    @Test
    void successfulLoginRotatesSessionIdAndCsrfTokenAndInvalidatesOldToken() throws Exception {
        MockHttpSession session = newCsrfSession();
        String oldSessionId = session.getId();
        String oldToken = csrfOf(session);
        when(authService.authenticate(any(LoginRequest.class)))
                .thenReturn(buyerLoginUser());

        MvcResult result = mockMvc.perform(post("/api/auth/login")
                        .session(session)
                        .header(CsrfTokenManager.CSRF_HEADER, oldToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(LOGIN_JSON))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.code").value("OK"))
                .andExpect(jsonPath("$.data.userId").value(4))
                .andExpect(jsonPath("$.data.username").value("buyer01"))
                .andExpect(jsonPath("$.data.role").value(2))
                .andReturn();

        assertThat(session.getId()).isNotEqualTo(oldSessionId);
        String newToken = csrfOf(session);
        assertThat(newToken).isNotBlank().isNotEqualTo(oldToken);
        assertThat(session.getAttribute(AuthSessionConstants.AUTH_USER_ID)).isEqualTo(4L);
        assertThat(session.getAttribute(AuthSessionConstants.AUTH_LOGIN_TIME)).isInstanceOf(Long.class);
        assertThat(Collections.list(session.getAttributeNames()))
                .containsOnly(AuthSessionConstants.AUTH_CSRF_TOKEN,
                        AuthSessionConstants.AUTH_USER_ID,
                        AuthSessionConstants.AUTH_LOGIN_TIME);
        assertThat(result.getResponse().getContentAsString(StandardCharsets.UTF_8))
                .doesNotContain("password").doesNotContain("$2a$");

        mockMvc.perform(post("/api/auth/logout")
                        .session(session)
                        .header(CsrfTokenManager.CSRF_HEADER, oldToken))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("CSRF_INVALID"));
        assertThat(session.isInvalid()).isFalse();
        assertThat(session.getAttribute(AuthSessionConstants.AUTH_USER_ID)).isEqualTo(4L);
        verifyNoInteractions(sysUserMapper);
    }

    @Test
    void wrongPasswordReturns401WithoutRotatingAuthenticationState() throws Exception {
        MockHttpSession session = newCsrfSession();
        String oldToken = csrfOf(session);
        when(authService.authenticate(any(LoginRequest.class)))
                .thenThrow(AuthException.invalidCredentials());

        MvcResult result = mockMvc.perform(post("/api/auth/login")
                        .session(session)
                        .header(CsrfTokenManager.CSRF_HEADER, oldToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(LOGIN_JSON))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.code").value("INVALID_CREDENTIALS"))
                .andReturn();

        assertThat(session.getAttribute(AuthSessionConstants.AUTH_USER_ID)).isNull();
        assertThat(csrfOf(session)).isEqualTo(oldToken);
        assertThat(result.getResponse().getContentAsString(StandardCharsets.UTF_8))
                .doesNotContain("Exception").doesNotContain("at com.");
    }

    @Test
    void disabledAccountLoginReturns403() throws Exception {
        MockHttpSession session = newCsrfSession();
        when(authService.authenticate(any(LoginRequest.class)))
                .thenThrow(AuthException.accountDisabled());

        mockMvc.perform(post("/api/auth/login")
                        .session(session)
                        .header(CsrfTokenManager.CSRF_HEADER, csrfOf(session))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(LOGIN_JSON))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.code").value("ACCOUNT_DISABLED"));

        assertThat(session.getAttribute(AuthSessionConstants.AUTH_USER_ID)).isNull();
    }

    @Test
    void unauthenticatedMeReturns401WithoutLoadingUser() throws Exception {
        mockMvc.perform(get("/api/auth/me"))
                .andExpect(status().isUnauthorized())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.code").value("UNAUTHENTICATED"));

        verifyNoInteractions(sysUserMapper);
    }

    @Test
    void authenticatedMeReturnsProfileAndReloadsUserOnEveryRequest() throws Exception {
        when(sysUserMapper.selectCurrentUserById(4L)).thenReturn(activeBuyer());
        MockHttpSession session = sessionWithUser(4L);

        mockMvc.perform(get("/api/auth/me").session(session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.userId").value(4))
                .andExpect(jsonPath("$.data.username").value("buyer01"))
                .andExpect(jsonPath("$.data.realName").value("林海"))
                .andExpect(jsonPath("$.data.roleName").value("采购商"));

        mockMvc.perform(get("/api/auth/me").session(session))
                .andExpect(status().isOk());

        verify(sysUserMapper, times(2)).selectCurrentUserById(4L);
    }

    @Test
    void logoutInvalidatesSessionAndClearsCookieWithConfiguredAttributes() throws Exception {
        MockHttpSession session = completeBuyerLogin();
        when(sysUserMapper.selectCurrentUserById(4L)).thenReturn(activeBuyer());

        MvcResult result = mockMvc.perform(post("/api/auth/logout")
                        .session(session)
                        .header(CsrfTokenManager.CSRF_HEADER, csrfOf(session)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andReturn();

        assertThat(session.isInvalid()).isTrue();
        String setCookie = result.getResponse().getHeader("Set-Cookie");
        assertThat(setCookie).isNotNull()
                .contains("JSESSIONID=")
                .contains("Max-Age=0")
                .contains("Path=/")
                .contains("HttpOnly")
                .contains("SameSite=Lax")
                .doesNotContain("Secure");
    }

    @Test
    void meAfterLogoutReturns401() throws Exception {
        MockHttpSession session = completeBuyerLogin();
        when(sysUserMapper.selectCurrentUserById(4L)).thenReturn(activeBuyer());
        mockMvc.perform(post("/api/auth/logout")
                        .session(session)
                        .header(CsrfTokenManager.CSRF_HEADER, csrfOf(session)))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/auth/me").session(session))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHENTICATED"));
    }

    @Test
    void logoutWithoutCsrfTokenIsRejectedAndKeepsSession() throws Exception {
        MockHttpSession session = completeBuyerLogin();
        String token = csrfOf(session);

        mockMvc.perform(post("/api/auth/logout").session(session))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("CSRF_INVALID"));

        assertThat(session.isInvalid()).isFalse();
        assertThat(session.getAttribute(AuthSessionConstants.AUTH_USER_ID)).isEqualTo(4L);
        assertThat(csrfOf(session)).isEqualTo(token);
        verifyNoInteractions(sysUserMapper);
    }

    @Test
    void anonymousRegisterWithCsrfReturns201ProfileAndDoesNotLogIn() throws Exception {
        MockHttpSession session = newCsrfSession();
        String sessionId = session.getId();
        String token = csrfOf(session);
        when(authService.register(any(RegisterRequest.class)))
                .thenReturn(new LoginUser(31L, "new_farmer", "张三", 1, 1));

        MvcResult result = mockMvc.perform(post("/api/auth/register")
                        .session(session)
                        .header(CsrfTokenManager.CSRF_HEADER, token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(REGISTER_JSON))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.code").value("OK"))
                .andExpect(jsonPath("$.message").value("注册成功"))
                .andExpect(jsonPath("$.data.userId").value(31))
                .andExpect(jsonPath("$.data.username").value("new_farmer"))
                .andExpect(jsonPath("$.data.role").value(1))
                .andExpect(jsonPath("$.data.roleName").value("农户"))
                .andExpect(jsonPath("$.data.status").value(1))
                .andExpect(jsonPath("$.data.password").doesNotExist())
                .andReturn();

        ArgumentCaptor<RegisterRequest> captor = ArgumentCaptor.forClass(RegisterRequest.class);
        verify(authService).register(captor.capture());
        assertThat(captor.getValue().getUsername()).isEqualTo("new_farmer");
        assertThat(captor.getValue().getRole()).isEqualTo(1);
        assertThat(result.getResponse().getContentAsString(StandardCharsets.UTF_8))
                .doesNotContain("Register#2026")
                .doesNotContain("$2a$")
                .doesNotContain("password");
        assertThat(session.getId()).isEqualTo(sessionId);
        assertThat(session.getAttribute(AuthSessionConstants.AUTH_USER_ID)).isNull();
        assertThat(session.getAttribute(AuthSessionConstants.AUTH_LOGIN_TIME)).isNull();
        assertThat(csrfOf(session)).isEqualTo(token);
        assertThat(session.isInvalid()).isFalse();
        verify(authService, never()).authenticate(any(LoginRequest.class));

        mockMvc.perform(get("/api/auth/me").session(session))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void registerWithoutCsrfTokenIsRejectedBeforeAuthAndService() throws Exception {
        MockHttpSession session = newCsrfSession();
        clearInvocations(authInterceptorSpy);

        mockMvc.perform(post("/api/auth/register")
                        .session(session)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(REGISTER_JSON))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.code").value("CSRF_INVALID"));

        verify(authInterceptorSpy, never()).preHandle(any(), any(), any());
        verifyNoInteractions(authService);
        assertThat(session.getAttribute(AuthSessionConstants.AUTH_USER_ID)).isNull();
    }

    @Test
    void registerWithWrongCsrfTokenIsRejectedBeforeAuthAndService() throws Exception {
        MockHttpSession session = newCsrfSession();
        clearInvocations(authInterceptorSpy);

        mockMvc.perform(post("/api/auth/register")
                        .session(session)
                        .header(CsrfTokenManager.CSRF_HEADER, csrfOf(session) + "x")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(REGISTER_JSON))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.code").value("CSRF_INVALID"));

        verify(authInterceptorSpy, never()).preHandle(any(), any(), any());
        verifyNoInteractions(authService);
    }

    @Test
    void anonymousRegistrationWhitelistDoesNotOpenSiblingPath() throws Exception {
        MockHttpSession session = newCsrfSession();

        mockMvc.perform(post("/api/auth/register/extra")
                        .session(session)
                        .header(CsrfTokenManager.CSRF_HEADER, csrfOf(session))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.code").value("UNAUTHENTICATED"));

        verifyNoInteractions(authService);
    }

    @Test
    void registerExistingUsernameReturnsConflictWithStableSafeError() throws Exception {
        MockHttpSession session = newCsrfSession();
        when(authService.register(any(RegisterRequest.class)))
                .thenThrow(AuthException.usernameAlreadyExists());

        MvcResult result = mockMvc.perform(post("/api/auth/register")
                        .session(session)
                        .header(CsrfTokenManager.CSRF_HEADER, csrfOf(session))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(REGISTER_JSON))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.code").value("USERNAME_ALREADY_EXISTS"))
                .andExpect(jsonPath("$.message").value("用户名已存在"))
                .andReturn();

        assertThat(result.getResponse().getContentAsString(StandardCharsets.UTF_8))
                .doesNotContain("SQLException")
                .doesNotContain("Duplicate entry")
                .doesNotContain("Register#2026");
        assertThat(session.getAttribute(AuthSessionConstants.AUTH_USER_ID)).isNull();
    }

    @Test
    void registerAdminRoleIsRejectedWithBadRequest() throws Exception {
        MockHttpSession session = newCsrfSession();
        when(authService.register(any(RegisterRequest.class)))
                .thenThrow(AuthException.invalidRequest(
                        "注册角色仅支持 1（农户）或 2（采购商）"));

        mockMvc.perform(post("/api/auth/register")
                        .session(session)
                        .header(CsrfTokenManager.CSRF_HEADER, csrfOf(session))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(REGISTER_JSON.replace("\"role\":1", "\"role\":3")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.code").value("INVALID_REQUEST"))
                .andExpect(jsonPath("$.message").value(
                        "注册角色仅支持 1（农户）或 2（采购商）"));
    }

    @Test
    void profileUpdateWithoutLoginIsRejectedWith401AndDoesNotCallService() throws Exception {
        MockHttpSession session = newCsrfSession();

        mockMvc.perform(put("/api/auth/profile")
                        .session(session)
                        .header(CsrfTokenManager.CSRF_HEADER, csrfOf(session))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(UPDATE_PROFILE_JSON))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.code").value("UNAUTHENTICATED"));

        verifyNoInteractions(sysUserMapper, authService);
    }

    @Test
    void profileUpdateWithoutCsrfTokenIsRejectedBeforeAuthentication() throws Exception {
        MockHttpSession session = loggedInSession(4L);

        mockMvc.perform(put("/api/auth/profile")
                        .session(session)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(UPDATE_PROFILE_JSON))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.code").value("CSRF_INVALID"));

        verifyNoInteractions(sysUserMapper, authService);
    }

    @Test
    void profileUpdateWithInvalidCsrfTokenIsRejectedBeforeAuthentication() throws Exception {
        MockHttpSession session = loggedInSession(4L);

        mockMvc.perform(put("/api/auth/profile")
                        .session(session)
                        .header(CsrfTokenManager.CSRF_HEADER, csrfOf(session) + "x")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(UPDATE_PROFILE_JSON))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.code").value("CSRF_INVALID"));

        verifyNoInteractions(sysUserMapper, authService);
    }

    @Test
    void successfulProfileUpdateUsesLoginUserAndReturnsUpdatedFields() throws Exception {
        when(sysUserMapper.selectCurrentUserById(4L)).thenReturn(activeBuyer());
        when(authService.updateProfile(eq(4L), any(UpdateProfileRequest.class)))
                .thenReturn(new LoginUser(4L, "buyer01", "新姓名", 2, 1,
                        "13900001111", "new@example.com"));
        MockHttpSession session = loggedInSession(4L);

        MvcResult result = mockMvc.perform(put("/api/auth/profile")
                        .session(session)
                        .header(CsrfTokenManager.CSRF_HEADER, csrfOf(session))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(UPDATE_PROFILE_JSON))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.code").value("OK"))
                .andExpect(jsonPath("$.message").value("个人资料修改成功"))
                .andExpect(jsonPath("$.data.userId").value(4))
                .andExpect(jsonPath("$.data.username").value("buyer01"))
                .andExpect(jsonPath("$.data.realName").value("新姓名"))
                .andExpect(jsonPath("$.data.phone").value("13900001111"))
                .andExpect(jsonPath("$.data.email").value("new@example.com"))
                .andExpect(jsonPath("$.data.role").value(2))
                .andReturn();

        ArgumentCaptor<UpdateProfileRequest> captor =
                ArgumentCaptor.forClass(UpdateProfileRequest.class);
        verify(authService).updateProfile(eq(4L), captor.capture());
        assertThat(captor.getValue().getRealName()).isEqualTo("新姓名");
        assertThat(captor.getValue().getPhone()).isEqualTo("13900001111");
        assertThat(captor.getValue().getEmail()).isEqualTo("new@example.com");
        assertThat(result.getResponse().getContentAsString(StandardCharsets.UTF_8))
                .doesNotContain("password");
    }

    @Test
    void profileUpdateBodyCannotRedirectToAnotherUser() throws Exception {
        when(sysUserMapper.selectCurrentUserById(4L)).thenReturn(activeBuyer());
        when(authService.updateProfile(eq(4L), any(UpdateProfileRequest.class)))
                .thenReturn(new LoginUser(4L, "buyer01", "新姓名", 2, 1,
                        "13900001111", "new@example.com"));
        MockHttpSession session = loggedInSession(4L);
        String maliciousBody = "{\"userId\":99999999,\"id\":99999999,"
                + "\"username\":\"other_user\",\"role\":3,\"status\":0,"
                + "\"password\":\"hack\",\"realName\":\"新姓名\","
                + "\"phone\":\"13900001111\",\"email\":\"new@example.com\"}";

        mockMvc.perform(put("/api/auth/profile")
                        .session(session)
                        .header(CsrfTokenManager.CSRF_HEADER, csrfOf(session))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(maliciousBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.userId").value(4))
                .andExpect(jsonPath("$.data.username").value("buyer01"))
                .andExpect(jsonPath("$.data.role").value(2))
                .andExpect(jsonPath("$.data.status").value(1));

        verify(authService).updateProfile(eq(4L), any(UpdateProfileRequest.class));
        verify(sysUserMapper, times(1)).selectCurrentUserById(4L);
        verify(sysUserMapper, never()).selectCurrentUserById(99999999L);
    }

    @Test
    void allThreeRolesCanUpdateTheirOwnProfiles() throws Exception {
        for (int i = 0; i < 3; i++) {
            long userId = 20L + i;
            int role = i + 1;
            String username = "profile_role_" + role;
            SysUser current = user(userId, username, "原姓名", role);
            when(sysUserMapper.selectCurrentUserById(userId)).thenReturn(current);
            when(authService.updateProfile(eq(userId), any(UpdateProfileRequest.class)))
                    .thenReturn(new LoginUser(userId, username, "新姓名", role, 1,
                            "13900001111", "new@example.com"));
            MockHttpSession session = loggedInSession(userId);

            mockMvc.perform(put("/api/auth/profile")
                            .session(session)
                            .header(CsrfTokenManager.CSRF_HEADER, csrfOf(session))
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(UPDATE_PROFILE_JSON))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.data.userId").value(userId))
                    .andExpect(jsonPath("$.data.role").value(role))
                    .andExpect(jsonPath("$.data.realName").value("新姓名"));

            verify(authService).updateProfile(eq(userId), any(UpdateProfileRequest.class));
        }
    }

    @Test
    void meReturnsLatestProfileAfterSuccessfulProfileUpdate() throws Exception {
        SysUser updatedBuyer = user(4L, "buyer01", "新姓名", 2);
        updatedBuyer.setPhone("13900001111");
        updatedBuyer.setEmail("new@example.com");
        when(sysUserMapper.selectCurrentUserById(4L))
                .thenReturn(activeBuyer(), updatedBuyer);
        when(authService.updateProfile(eq(4L), any(UpdateProfileRequest.class)))
                .thenReturn(new LoginUser(4L, "buyer01", "新姓名", 2, 1,
                        "13900001111", "new@example.com"));
        MockHttpSession session = loggedInSession(4L);

        mockMvc.perform(put("/api/auth/profile")
                        .session(session)
                        .header(CsrfTokenManager.CSRF_HEADER, csrfOf(session))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(UPDATE_PROFILE_JSON))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.phone").value("13900001111"));

        mockMvc.perform(get("/api/auth/me").session(session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.realName").value("新姓名"))
                .andExpect(jsonPath("$.data.phone").value("13900001111"))
                .andExpect(jsonPath("$.data.email").value("new@example.com"));

        verify(sysUserMapper, times(2)).selectCurrentUserById(4L);
    }

    @Test
    void loggedInUserWithoutRequiredRoleGets403() throws Exception {
        when(sysUserMapper.selectCurrentUserById(2L)).thenReturn(activeFarmer());

        mockMvc.perform(get("/api/test/buyer-or-admin").session(sessionWithUser(2L)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.code").value("FORBIDDEN"));
    }

    @Test
    void loggedInUserWithAllowedRoleCanAccessRoleProtectedEndpoint() throws Exception {
        when(sysUserMapper.selectCurrentUserById(4L)).thenReturn(activeBuyer());

        mockMvc.perform(get("/api/test/buyer-or-admin").session(sessionWithUser(4L)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data").value("buyer-or-admin"));
    }

    @Test
    void adminOnlyEndpointStillChecksExactRole() throws Exception {
        when(sysUserMapper.selectCurrentUserById(4L)).thenReturn(activeBuyer());
        mockMvc.perform(get("/api/test/admin-only").session(sessionWithUser(4L)))
                .andExpect(status().isForbidden());

        SysUser admin = user(1L, "admin", "系统管理员", 3);
        when(sysUserMapper.selectCurrentUserById(1L)).thenReturn(admin);
        mockMvc.perform(get("/api/test/admin-only").session(sessionWithUser(1L)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data").value("admin-only"));
    }

    @Test
    void databaseCountsEndpointRemainsPublic() throws Exception {
        Map<String, Long> counts = new LinkedHashMap<String, Long>();
        counts.put("sys_user", 5L);
        counts.put("product_category", 5L);
        counts.put("supply_info", 6L);
        counts.put("purchase_demand", 3L);
        counts.put("consult_message", 3L);
        counts.put("virtual_order", 5L);
        counts.put("virtual_order_item", 5L);
        when(databaseHealthService.countBusinessTables())
                .thenReturn(DatabaseTableCountResult.up("yxnp", counts, 32L));

        mockMvc.perform(get("/api/db/counts"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("UP"))
                .andExpect(jsonPath("$.database").value("yxnp"))
                .andExpect(jsonPath("$.counts.sys_user").value(5))
                .andExpect(jsonPath("$.total").value(32));

        verifyNoInteractions(sysUserMapper);
    }

    @Test
    void otherDatabasePathIsNotCoveredByThePublicWhitelist() throws Exception {
        mockMvc.perform(get("/api/db/private-test"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHENTICATED"));
        verifyNoInteractions(sysUserMapper);
    }

    @Test
    void headAndOptionsDoNotGetAnonymousApiAccess() throws Exception {
        // HEAD 响应没有响应体，不能要求 JSON error body；状态码仍必须由 AuthInterceptor 拒绝。
        mockMvc.perform(head("/api/db/counts"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(options("/api/db/counts"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHENTICATED"));
        verifyNoInteractions(databaseHealthService);
    }

    @Test
    void csrfFailureStopsBeforeAuthInterceptorAndController() throws Exception {
        mockMvc.perform(post("/api/test/probe")
                        .session(sessionWithUser(4L))
                        .header(CsrfTokenManager.CSRF_HEADER, "wrong-token"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("CSRF_INVALID"));

        verify(authInterceptorSpy, never()).preHandle(any(), any(), any());
        verifyNoInteractions(sysUserMapper);
        assertThat(testController.probeCount.get()).isZero();
    }

    @Test
    void disablingUserInvalidatesExistingSessionAndBlocksAccess() throws Exception {
        when(sysUserMapper.selectCurrentUserById(4L)).thenReturn(activeBuyer());
        MockHttpSession session = sessionWithUser(4L);
        mockMvc.perform(get("/api/auth/me").session(session))
                .andExpect(status().isOk());

        when(sysUserMapper.selectCurrentUserById(4L)).thenReturn(disabledBuyer());
        mockMvc.perform(get("/api/auth/me").session(session))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("ACCOUNT_DISABLED"));
        assertThat(session.isInvalid()).isTrue();

        mockMvc.perform(get("/api/auth/me").session(session))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHENTICATED"));
    }

    @Test
    void malformedJsonReturns400WithSafeUnifiedJson() throws Exception {
        MockHttpSession session = newCsrfSession();
        MvcResult result = mockMvc.perform(post("/api/auth/login")
                        .session(session)
                        .header(CsrfTokenManager.CSRF_HEADER, csrfOf(session))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{bad-json"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.code").value("INVALID_REQUEST"))
                .andReturn();

        assertThat(result.getResponse().getContentAsString(StandardCharsets.UTF_8))
                .doesNotContain("Exception").doesNotContain("at com.").doesNotContain("stack");
    }

    @Test
    void unexpectedExceptionReturns500WithoutInternalDetails() throws Exception {
        when(sysUserMapper.selectCurrentUserById(4L)).thenReturn(activeBuyer());
        MvcResult result = mockMvc.perform(get("/api/test/boom").session(sessionWithUser(4L)))
                .andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.code").value("INTERNAL_ERROR"))
                .andReturn();

        assertThat(result.getResponse().getContentAsString(StandardCharsets.UTF_8))
                .doesNotContain("SENSITIVE_SQL_MARKER")
                .doesNotContain("RuntimeException")
                .doesNotContain("at com.");
    }

    @Test
    void csrfInterceptorSkipsOnlyGetHeadAndOptions() throws Exception {
        for (String method : new String[]{"GET", "HEAD", "OPTIONS"}) {
            MockHttpServletRequest request =
                    new MockHttpServletRequest(method, "/api/test/probe");
            MockHttpServletResponse response = new MockHttpServletResponse();
            assertThat(csrfInterceptor.preHandle(request, response, new Object())).isTrue();
        }

        MockHttpServletRequest postRequest =
                new MockHttpServletRequest("POST", "/api/test/probe");
        MockHttpServletResponse postResponse = new MockHttpServletResponse();
        assertThat(csrfInterceptor.preHandle(postRequest, postResponse, new Object())).isFalse();
        assertThat(postResponse.getStatus()).isEqualTo(403);
        assertThat(postResponse.getContentAsString(StandardCharsets.UTF_8))
                .contains("CSRF_INVALID");
    }

    @Test
    void csrfTokenManagerReusesRotatesAndUsesConstantTimeMatch() {
        MockHttpSession session = new MockHttpSession();
        String first = csrfTokenManager.getOrCreateToken(session);
        assertThat(first).hasSize(43);
        assertThat(csrfTokenManager.getOrCreateToken(session)).isEqualTo(first);
        assertThat(csrfTokenManager.matches(session, first)).isTrue();
        assertThat(csrfTokenManager.matches(session, first + "x")).isFalse();

        String rotated = csrfTokenManager.rotateToken(session);
        assertThat(rotated).isNotEqualTo(first);
        assertThat(csrfTokenManager.matches(session, first)).isFalse();
        assertThat(csrfTokenManager.matches(session, rotated)).isTrue();
        assertThat(csrfTokenManager.matches(session, null)).isFalse();
        assertThat(csrfTokenManager.matches(null, rotated)).isFalse();
    }

    @Test
    void passwordChangeWithoutLoginIsRejectedWith401AndDoesNotCallService() throws Exception {
        MockHttpSession session = newCsrfSession();

        mockMvc.perform(put("/api/auth/password")
                        .session(session)
                        .header(CsrfTokenManager.CSRF_HEADER, csrfOf(session))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(CHANGE_PASSWORD_JSON))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.code").value("UNAUTHENTICATED"));

        verifyNoInteractions(authService, sysUserMapper);
    }

    @Test
    void passwordChangeWithoutCsrfTokenIsRejectedBeforeAuthentication() throws Exception {
        MockHttpSession session = loggedInSession(4L);

        mockMvc.perform(put("/api/auth/password")
                        .session(session)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(CHANGE_PASSWORD_JSON))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.code").value("CSRF_INVALID"));

        verifyNoInteractions(authService, sysUserMapper);
    }

    @Test
    void passwordChangeWithInvalidCsrfTokenIsRejectedBeforeAuthentication() throws Exception {
        MockHttpSession session = loggedInSession(4L);

        mockMvc.perform(put("/api/auth/password")
                        .session(session)
                        .header(CsrfTokenManager.CSRF_HEADER, csrfOf(session) + "x")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(CHANGE_PASSWORD_JSON))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.code").value("CSRF_INVALID"));

        verifyNoInteractions(authService, sysUserMapper);
    }

    @Test
    void successfulPasswordChangeInvalidatesSessionAndClearsConfiguredCookie() throws Exception {
        when(sysUserMapper.selectCurrentUserById(4L)).thenReturn(activeBuyer());
        MockHttpSession session = loggedInSession(4L);

        MvcResult result = mockMvc.perform(put("/api/auth/password")
                        .session(session)
                        .header(CsrfTokenManager.CSRF_HEADER, csrfOf(session))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(CHANGE_PASSWORD_JSON))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.code").value("OK"))
                .andExpect(jsonPath("$.message").value("密码修改成功，请重新登录"))
                .andReturn();

        assertThat(session.isInvalid()).isTrue();
        String setCookie = result.getResponse().getHeader("Set-Cookie");
        assertThat(setCookie).isNotNull()
                .contains("JSESSIONID=")
                .contains("Max-Age=0")
                .contains("Path=/")
                .contains("HttpOnly")
                .contains("SameSite=Lax")
                .doesNotContain("Secure");
        assertThat(result.getResponse().getContentAsString(StandardCharsets.UTF_8))
                .doesNotContain("NewPass#2026").doesNotContain("$2a$");

        ArgumentCaptor<ChangePasswordRequest> captor =
                ArgumentCaptor.forClass(ChangePasswordRequest.class);
        verify(authService).changePassword(eq(4L), captor.capture());
        assertThat(captor.getValue().getOldPassword()).isEqualTo("OldPass#2026");
        assertThat(captor.getValue().getNewPassword()).isEqualTo("NewPass#2026");
        assertThat(captor.getValue().getConfirmPassword()).isEqualTo("NewPass#2026");
        verify(sysUserMapper).selectCurrentUserById(4L);
    }

    @Test
    void wrongOldPasswordReturnsExplicitCodeAndKeepsSession() throws Exception {
        when(sysUserMapper.selectCurrentUserById(4L)).thenReturn(activeBuyer());
        doThrow(AuthException.invalidOldPassword())
                .when(authService).changePassword(eq(4L), any(ChangePasswordRequest.class));
        MockHttpSession session = loggedInSession(4L);
        String token = csrfOf(session);

        MvcResult result = mockMvc.perform(put("/api/auth/password")
                        .session(session)
                        .header(CsrfTokenManager.CSRF_HEADER, token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(CHANGE_PASSWORD_JSON))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.code").value("INVALID_OLD_PASSWORD"))
                .andReturn();

        assertThat(session.isInvalid()).isFalse();
        assertThat(session.getAttribute(AuthSessionConstants.AUTH_USER_ID)).isEqualTo(4L);
        assertThat(csrfOf(session)).isEqualTo(token);
        assertThat(result.getResponse().getHeader("Set-Cookie")).isNull();
        assertThat(result.getResponse().getContentAsString(StandardCharsets.UTF_8))
                .doesNotContain("OldPass#2026").doesNotContain("NewPass#2026");
    }

    @Test
    void passwordValidationFailureKeepsSessionAndDoesNotClearCookie() throws Exception {
        when(sysUserMapper.selectCurrentUserById(4L)).thenReturn(activeBuyer());
        doThrow(AuthException.invalidRequest("新密码长度必须为 8 至 50 个字符"))
                .when(authService).changePassword(eq(4L), any(ChangePasswordRequest.class));
        MockHttpSession session = loggedInSession(4L);
        String token = csrfOf(session);

        MvcResult result = mockMvc.perform(put("/api/auth/password")
                        .session(session)
                        .header(CsrfTokenManager.CSRF_HEADER, token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(CHANGE_PASSWORD_JSON))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.code").value("INVALID_REQUEST"))
                .andReturn();

        assertThat(session.isInvalid()).isFalse();
        assertThat(session.getAttribute(AuthSessionConstants.AUTH_USER_ID)).isEqualTo(4L);
        assertThat(csrfOf(session)).isEqualTo(token);
        assertThat(result.getResponse().getHeader("Set-Cookie")).isNull();
    }

    @Test
    void passwordChangeBodyCannotRedirectToAnotherUser() throws Exception {
        when(sysUserMapper.selectCurrentUserById(4L)).thenReturn(activeBuyer());
        MockHttpSession session = loggedInSession(4L);
        String maliciousBody = "{\"oldPassword\":\"OldPass#2026\","
                + "\"newPassword\":\"NewPass#2026\","
                + "\"confirmPassword\":\"NewPass#2026\","
                + "\"userId\":99999999,\"id\":99999999,"
                + "\"username\":\"other_user\",\"role\":3,\"status\":0}";

        mockMvc.perform(put("/api/auth/password")
                        .session(session)
                        .header(CsrfTokenManager.CSRF_HEADER, csrfOf(session))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(maliciousBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true));

        verify(authService).changePassword(eq(4L), any(ChangePasswordRequest.class));
        verify(sysUserMapper, never()).selectCurrentUserById(99999999L);
        verify(sysUserMapper, never()).selectPasswordHashById(99999999L);
    }

    @Test
    void disabledUserCannotChangePasswordAndSessionIsInvalidated() throws Exception {
        when(sysUserMapper.selectCurrentUserById(4L)).thenReturn(disabledBuyer());
        MockHttpSession session = loggedInSession(4L);

        mockMvc.perform(put("/api/auth/password")
                        .session(session)
                        .header(CsrfTokenManager.CSRF_HEADER, csrfOf(session))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(CHANGE_PASSWORD_JSON))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("ACCOUNT_DISABLED"));

        assertThat(session.isInvalid()).isTrue();
        verifyNoInteractions(authService);
    }

    @Test
    void allThreeRolesCanChangeTheirOwnPassword() throws Exception {
        for (int i = 0; i < 3; i++) {
            long userId = 20L + i;
            int role = i + 1;
            when(sysUserMapper.selectCurrentUserById(userId))
                    .thenReturn(user(userId, "password_role_" + role, "密码测试", role));
            MockHttpSession session = loggedInSession(userId);

            mockMvc.perform(put("/api/auth/password")
                            .session(session)
                            .header(CsrfTokenManager.CSRF_HEADER, csrfOf(session))
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(CHANGE_PASSWORD_JSON))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.success").value(true));

            verify(authService).changePassword(eq(userId), any(ChangePasswordRequest.class));
            assertThat(session.isInvalid()).isTrue();
        }
    }

    @Test
    void afterPasswordChangeOnlyNewPasswordCanLogIn() throws Exception {
        when(sysUserMapper.selectCurrentUserById(4L)).thenReturn(activeBuyer());
        MockHttpSession oldSession = loggedInSession(4L);
        mockMvc.perform(put("/api/auth/password")
                        .session(oldSession)
                        .header(CsrfTokenManager.CSRF_HEADER, csrfOf(oldSession))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(CHANGE_PASSWORD_JSON))
                .andExpect(status().isOk());
        assertThat(oldSession.isInvalid()).isTrue();

        doAnswer(invocation -> {
            LoginRequest login = invocation.getArgument(0);
            if ("NewPass#2026".equals(login.getPassword())) {
                return buyerLoginUser();
            }
            throw AuthException.invalidCredentials();
        }).when(authService).authenticate(any(LoginRequest.class));

        MockHttpSession oldLoginSession = newCsrfSession();
        mockMvc.perform(post("/api/auth/login")
                        .session(oldLoginSession)
                        .header(CsrfTokenManager.CSRF_HEADER, csrfOf(oldLoginSession))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"buyer01\",\"password\":\"OldPass#2026\"}"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("INVALID_CREDENTIALS"));
        assertThat(oldLoginSession.getAttribute(AuthSessionConstants.AUTH_USER_ID)).isNull();

        MockHttpSession newLoginSession = newCsrfSession();
        mockMvc.perform(post("/api/auth/login")
                        .session(newLoginSession)
                        .header(CsrfTokenManager.CSRF_HEADER, csrfOf(newLoginSession))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"buyer01\",\"password\":\"NewPass#2026\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.userId").value(4));
        assertThat(newLoginSession.getAttribute(AuthSessionConstants.AUTH_USER_ID)).isEqualTo(4L);
    }

    @Test
    void passwordResetEndpointsRequireCsrfTokenBeforeService() throws Exception {
        MockHttpSession codeSession = newCsrfSession();
        mockMvc.perform(post("/api/auth/password-reset/code")
                        .session(codeSession)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(PASSWORD_RESET_CODE_JSON))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.code").value("CSRF_INVALID"));

        MockHttpSession resetSession = newCsrfSession();
        mockMvc.perform(post("/api/auth/password-reset")
                        .session(resetSession)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(PASSWORD_RESET_JSON))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.code").value("CSRF_INVALID"));

        verifyNoInteractions(passwordResetService);
        assertThat(codeSession.isInvalid()).isFalse();
        assertThat(resetSession.isInvalid()).isFalse();
        assertThat(codeSession.getAttribute(AuthSessionConstants.PASSWORD_RESET_TICKET)).isNull();
        assertThat(resetSession.getAttribute(AuthSessionConstants.PASSWORD_RESET_TICKET)).isNull();
    }

    @Test
    void passwordResetWhitelistIsExactAndPostOnly() throws Exception {
        MockHttpSession session = newCsrfSession();
        mockMvc.perform(post("/api/auth/password-reset/extra")
                        .session(session)
                        .header(CsrfTokenManager.CSRF_HEADER, csrfOf(session))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHENTICATED"));
        mockMvc.perform(post("/api/auth/password-reset/code/extra")
                        .session(session)
                        .header(CsrfTokenManager.CSRF_HEADER, csrfOf(session))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHENTICATED"));
        mockMvc.perform(get("/api/auth/password-reset/code").session(session))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHENTICATED"));

        verifyNoInteractions(passwordResetService);
    }

    @Test
    void passwordResetCodeEndpointReturnsDemoCodeWithoutCachingForAnonymousSession()
            throws Exception {
        MockHttpSession session = newCsrfSession();
        when(passwordResetService.issueCode(any(PasswordResetCodeRequest.class), eq(session)))
                .thenReturn(new PasswordResetCodeResponse("000123", 300, 60));

        MvcResult result = mockMvc.perform(post("/api/auth/password-reset/code")
                        .session(session)
                        .header(CsrfTokenManager.CSRF_HEADER, csrfOf(session))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(PASSWORD_RESET_CODE_JSON))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.message").value("演示验证码已生成，非真实短信"))
                .andExpect(jsonPath("$.data.code").value("000123"))
                .andExpect(jsonPath("$.data.expiresInSeconds").value(300))
                .andExpect(jsonPath("$.data.resendAfterSeconds").value(60))
                .andReturn();

        assertThat(result.getResponse().getHeader("Cache-Control")).isEqualTo("no-store");
        assertThat(session.isInvalid()).isFalse();
        assertThat(session.getAttribute(AuthSessionConstants.AUTH_USER_ID)).isNull();
        ArgumentCaptor<PasswordResetCodeRequest> captor =
                ArgumentCaptor.forClass(PasswordResetCodeRequest.class);
        verify(passwordResetService).issueCode(captor.capture(), eq(session));
        assertThat(captor.getValue().getUsername()).isEqualTo("buyer01");
        assertThat(captor.getValue().getPhone()).isEqualTo("13800000004");
    }

    @Test
    void successfulPasswordResetInvalidatesSessionAndClearsConfiguredCookie() throws Exception {
        MockHttpSession session = newCsrfSession();
        session.setAttribute(AuthSessionConstants.PASSWORD_RESET_TICKET, "current-ticket");

        MvcResult result = mockMvc.perform(post("/api/auth/password-reset")
                        .session(session)
                        .header(CsrfTokenManager.CSRF_HEADER, csrfOf(session))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(PASSWORD_RESET_JSON))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.message").value("密码重置成功，请重新登录"))
                .andReturn();

        assertThat(session.isInvalid()).isTrue();
        assertThat(result.getResponse().getHeader("Set-Cookie")).isNotNull()
                .contains("JSESSIONID=")
                .contains("Max-Age=0")
                .contains("Path=/")
                .contains("HttpOnly")
                .contains("SameSite=Lax")
                .doesNotContain("Secure");
        assertThat(result.getResponse().getHeader("Cache-Control")).isEqualTo("no-store");
        assertThat(result.getResponse().getContentAsString(StandardCharsets.UTF_8))
                .doesNotContain("NewPass#2026").doesNotContain("verificationCode");

        ArgumentCaptor<PasswordResetRequest> captor =
                ArgumentCaptor.forClass(PasswordResetRequest.class);
        verify(passwordResetService).resetPassword(captor.capture(), eq(session));
        assertThat(captor.getValue().getUsername()).isEqualTo("buyer01");
        assertThat(captor.getValue().getPhone()).isEqualTo("13800000004");
        assertThat(captor.getValue().getVerificationCode()).isEqualTo("123456");
        assertThat(captor.getValue().getNewPassword()).isEqualTo("NewPass#2026");
    }

    @Test
    void passwordResetValidationFailureKeepsSessionTicketAndCsrfToken() throws Exception {
        MockHttpSession session = newCsrfSession();
        String token = csrfOf(session);
        session.setAttribute(AuthSessionConstants.PASSWORD_RESET_TICKET, "current-ticket");
        doThrow(AuthException.invalidRequest("验证码错误或已过期，请重新获取"))
                .when(passwordResetService).resetPassword(any(PasswordResetRequest.class), eq(session));

        MvcResult result = mockMvc.perform(post("/api/auth/password-reset")
                        .session(session)
                        .header(CsrfTokenManager.CSRF_HEADER, token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(PASSWORD_RESET_JSON))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.code").value("INVALID_REQUEST"))
                .andReturn();

        assertThat(session.isInvalid()).isFalse();
        assertThat(session.getAttribute(AuthSessionConstants.PASSWORD_RESET_TICKET))
                .isEqualTo("current-ticket");
        assertThat(csrfOf(session)).isEqualTo(token);
        assertThat(result.getResponse().getHeader("Set-Cookie")).isNull();
        assertThat(result.getResponse().getContentAsString(StandardCharsets.UTF_8))
                .doesNotContain("NewPass#2026").doesNotContain("current-ticket");
    }

    @Test
    void passwordResetUnexpectedFailureDoesNotPretendSuccessOrDestroySession() throws Exception {
        MockHttpSession session = newCsrfSession();
        String token = csrfOf(session);
        session.setAttribute(AuthSessionConstants.PASSWORD_RESET_TICKET, "current-ticket");
        doThrow(new IllegalStateException("密码更新影响行数异常"))
                .when(passwordResetService).resetPassword(any(PasswordResetRequest.class), eq(session));

        MvcResult result = mockMvc.perform(post("/api/auth/password-reset")
                        .session(session)
                        .header(CsrfTokenManager.CSRF_HEADER, token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(PASSWORD_RESET_JSON))
                .andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.success").value(false))
                .andReturn();

        assertThat(session.isInvalid()).isFalse();
        assertThat(session.getAttribute(AuthSessionConstants.PASSWORD_RESET_TICKET))
                .isEqualTo("current-ticket");
        assertThat(csrfOf(session)).isEqualTo(token);
        assertThat(result.getResponse().getHeader("Set-Cookie")).isNull();
        assertThat(result.getResponse().getContentAsString(StandardCharsets.UTF_8))
                .doesNotContain("密码更新影响行数异常")
                .doesNotContain("NewPass#2026")
                .doesNotContain("current-ticket");
    }

    private MockHttpSession newCsrfSession() throws Exception {
        MvcResult result = mockMvc.perform(get("/api/auth/csrf"))
                .andExpect(status().isOk())
                .andReturn();
        MockHttpSession session = (MockHttpSession) result.getRequest().getSession(false);
        assertThat(session).isNotNull();
        assertThat(csrfOf(session)).isNotBlank();
        return session;
    }

    private String csrfOf(MockHttpSession session) {
        return (String) session.getAttribute(AuthSessionConstants.AUTH_CSRF_TOKEN);
    }

    private MockHttpSession completeBuyerLogin() throws Exception {
        MockHttpSession session = newCsrfSession();
        when(authService.authenticate(any(LoginRequest.class))).thenReturn(buyerLoginUser());
        mockMvc.perform(post("/api/auth/login")
                        .session(session)
                        .header(CsrfTokenManager.CSRF_HEADER, csrfOf(session))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(LOGIN_JSON))
                .andExpect(status().isOk());
        return session;
    }

    private MockHttpSession sessionWithUser(Long userId) {
        MockHttpSession session = new MockHttpSession();
        session.setAttribute(AuthSessionConstants.AUTH_USER_ID, userId);
        return session;
    }

    private MockHttpSession loggedInSession(Long userId) throws Exception {
        MockHttpSession session = newCsrfSession();
        session.setAttribute(AuthSessionConstants.AUTH_USER_ID, userId);
        return session;
    }

    private LoginUser buyerLoginUser() {
        return new LoginUser(4L, "buyer01", "林海", 2, 1,
                "13800000004", "buyer01@example.com");
    }

    private SysUser activeBuyer() {
        SysUser user = user(4L, "buyer01", "林海", 2);
        user.setPhone("13800000004");
        user.setEmail("buyer01@example.com");
        return user;
    }

    private SysUser disabledBuyer() {
        SysUser user = user(4L, "buyer01", "林海", 2);
        user.setStatus(0);
        return user;
    }

    private SysUser activeFarmer() {
        return user(2L, "farmer01", "陈志强", 1);
    }

    private SysUser user(Long id, String username, String realName, int role) {
        SysUser user = new SysUser();
        user.setId(id);
        user.setUsername(username);
        user.setRealName(realName);
        user.setRole(role);
        user.setStatus(1);
        return user;
    }

    /**
     * 只用于验证拦截器/异常处理的测试控制器，不对应任何业务接口。
     */
    @RestController
    static class TestController {

        private final AtomicInteger probeCount = new AtomicInteger();

        @GetMapping("/api/db/private-test")
        public ApiResponse<String> privateDatabaseApi() {
            return ApiResponse.ok("private");
        }

        @PostMapping("/api/test/probe")
        public ApiResponse<String> probe() {
            probeCount.incrementAndGet();
            return ApiResponse.ok("probe");
        }

        @PostMapping("/api/auth/register/extra")
        public ApiResponse<String> registerExtra() {
            return ApiResponse.ok("should-not-be-public");
        }

        @PostMapping("/api/auth/password-reset/extra")
        public ApiResponse<String> passwordResetExtra() {
            return ApiResponse.ok("should-not-be-public");
        }

        @PostMapping("/api/auth/password-reset/code/extra")
        public ApiResponse<String> passwordResetCodeExtra() {
            return ApiResponse.ok("should-not-be-public");
        }

        @GetMapping("/api/auth/password-reset/code")
        public ApiResponse<String> passwordResetCodeGet() {
            return ApiResponse.ok("should-not-be-public");
        }

        @RequireRole({2, 3})
        @GetMapping("/api/test/buyer-or-admin")
        public ApiResponse<String> buyerOrAdmin() {
            return ApiResponse.ok("buyer-or-admin");
        }

        @RequireRole(3)
        @GetMapping("/api/test/admin-only")
        public ApiResponse<String> adminOnly() {
            return ApiResponse.ok("admin-only");
        }

        @GetMapping("/api/test/boom")
        public ApiResponse<String> boom() {
            throw new IllegalStateException("SENSITIVE_SQL_MARKER SELECT password FROM sys_user");
        }
    }
}
