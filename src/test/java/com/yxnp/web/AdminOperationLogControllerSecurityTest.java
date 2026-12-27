package com.yxnp.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.yxnp.controller.AdminOperationLogController;
import com.yxnp.dto.OperationLogPageResponse;
import com.yxnp.dto.OperationLogResponse;
import com.yxnp.entity.SysUser;
import com.yxnp.exception.GlobalExceptionHandler;
import com.yxnp.exception.OperationLogBusinessException;
import com.yxnp.mapper.SysUserMapper;
import com.yxnp.security.AuthInterceptor;
import com.yxnp.security.AuthSessionConstants;
import com.yxnp.security.CsrfInterceptor;
import com.yxnp.security.CsrfTokenManager;
import com.yxnp.security.RequireRole;
import com.yxnp.service.OperationLogService;
import java.lang.reflect.Method;
import java.time.LocalDateTime;
import java.util.Collections;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;

/**
 * 管理员操作日志查询接口的纯 MockMvc 安全与参数测试。
 */
class AdminOperationLogControllerSecurityTest {

    private static final String LIST_URL = "/api/admin/operation-logs";

    private OperationLogService operationLogService;

    private SysUserMapper sysUserMapper;

    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        operationLogService = mock(OperationLogService.class);
        sysUserMapper = mock(SysUserMapper.class);
        when(sysUserMapper.selectCurrentUserById(1L)).thenReturn(user(1L, "admin01", 3, 1));
        when(sysUserMapper.selectCurrentUserById(2L)).thenReturn(user(2L, "farmer01", 1, 1));
        when(sysUserMapper.selectCurrentUserById(4L)).thenReturn(user(4L, "buyer01", 2, 1));

        ObjectMapper objectMapper = new ObjectMapper();
        CsrfTokenManager tokenManager = new CsrfTokenManager();
        mockMvc = MockMvcBuilders.standaloneSetup(
                        new AdminOperationLogController(operationLogService))
                .setControllerAdvice(new GlobalExceptionHandler())
                .addMappedInterceptors(new String[]{"/api/**"},
                        new CsrfInterceptor(tokenManager, objectMapper),
                        new AuthInterceptor(sysUserMapper, objectMapper))
                .build();
    }

    @Test
    void adminQueryPassesFiltersAndUsesSessionIdentity() throws Exception {
        when(operationLogService.getOperationLogs("  farmer01 ", "SUPPLY_CREATE",
                "2026-12-01", "2026-12-27", 2, 20)).thenReturn(samplePage());

        mockMvc.perform(get(LIST_URL)
                        .session(sessionWithUser(1L))
                        .param("username", "  farmer01 ")
                        .param("operationType", "SUPPLY_CREATE")
                        .param("startTime", "2026-12-01")
                        .param("endTime", "2026-12-27")
                        .param("page", "2")
                        .param("pageSize", "20"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.message").value("管理员操作日志查询成功"))
                .andExpect(jsonPath("$.data.total").value(1))
                .andExpect(jsonPath("$.data.page").value(2))
                .andExpect(jsonPath("$.data.pageSize").value(20))
                .andExpect(jsonPath("$.data.totalPages").value(1))
                .andExpect(jsonPath("$.data.records[0].id").value(7))
                .andExpect(jsonPath("$.data.records[0].userId").value(2))
                .andExpect(jsonPath("$.data.records[0].username").value("farmer01"))
                .andExpect(jsonPath("$.data.records[0].role").value(1))
                .andExpect(jsonPath("$.data.records[0].roleName").value("农户"))
                .andExpect(jsonPath("$.data.records[0].operationType").value("SUPPLY_CREATE"))
                .andExpect(jsonPath("$.data.records[0].description").value("发布供应信息"))
                .andExpect(jsonPath("$.data.records[0].requestMethod").value("POST"))
                .andExpect(jsonPath("$.data.records[0].requestPath")
                        .value("/api/farmer/supplies"))
                .andExpect(jsonPath("$.data.records[0].ip").value("127.0.0.1"))
                .andExpect(jsonPath("$.data.records[0].password").doesNotExist())
                .andExpect(jsonPath("$.data.records[0].cookie").doesNotExist())
                .andExpect(jsonPath("$.data.records[0].token").doesNotExist())
                .andExpect(jsonPath("$.data.records[0].queryString").doesNotExist());

        verify(operationLogService).getOperationLogs("  farmer01 ", "SUPPLY_CREATE",
                "2026-12-01", "2026-12-27", 2, 20);
    }

    @Test
    void adminQueryUsesDefaultPagingAndNullFilters() throws Exception {
        when(operationLogService.getOperationLogs(null, null, null, null, 1, 10))
                .thenReturn(new OperationLogPageResponse(Collections.emptyList(), 0L, 1, 10));

        mockMvc.perform(get(LIST_URL).session(sessionWithUser(1L)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.records").isEmpty())
                .andExpect(jsonPath("$.data.total").value(0))
                .andExpect(jsonPath("$.data.totalPages").value(0));

        verify(operationLogService).getOperationLogs(null, null, null, null, 1, 10);
    }

    @Test
    void anonymousAndNonAdminAreRejectedBeforeQuery() throws Exception {
        mockMvc.perform(get(LIST_URL))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.code").value("UNAUTHENTICATED"));
        mockMvc.perform(get(LIST_URL).session(sessionWithUser(4L)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"));
        mockMvc.perform(get(LIST_URL).session(sessionWithUser(2L)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"));

        verifyNoInteractions(operationLogService);
    }

    @Test
    void adminQueryMapsBusinessValidationErrors() throws Exception {
        when(operationLogService.getOperationLogs(null, null, null, null, 1, 51))
                .thenThrow(OperationLogBusinessException
                        .invalidRequest("每页条数必须在1到50之间"));
        when(operationLogService.getOperationLogs(null, null, "2026-13-01", null, 1, 10))
                .thenThrow(OperationLogBusinessException
                        .invalidRequest("开始日期格式必须为 yyyy-MM-dd"));

        mockMvc.perform(get(LIST_URL).session(sessionWithUser(1L))
                        .param("pageSize", "51"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.code").value("INVALID_REQUEST"))
                .andExpect(jsonPath("$.message").value("每页条数必须在1到50之间"));
        mockMvc.perform(get(LIST_URL).session(sessionWithUser(1L))
                        .param("startTime", "2026-13-01"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_REQUEST"))
                .andExpect(jsonPath("$.message").value("开始日期格式必须为 yyyy-MM-dd"));
    }

    @Test
    void nonNumericPagingIsRejectedBeforeQuery() throws Exception {
        mockMvc.perform(get(LIST_URL).session(sessionWithUser(1L))
                        .param("page", "abc"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.code").value("INVALID_REQUEST"))
                .andExpect(jsonPath("$.message").value("请求参数错误"));

        verifyNoInteractions(operationLogService);
    }

    @Test
    void queryMappingDeclaresAdminRoleAndControllerOwnsPrefix() throws Exception {
        RequestMapping mapping =
                AdminOperationLogController.class.getAnnotation(RequestMapping.class);
        RequireRole role = AdminOperationLogController.class.getAnnotation(RequireRole.class);
        Method method = AdminOperationLogController.class.getMethod("getOperationLogs",
                String.class, String.class, String.class, String.class, int.class, int.class);
        GetMapping getMapping = method.getAnnotation(GetMapping.class);

        assertThat(mapping).isNotNull();
        assertThat(mapping.value()).containsExactly("/api/admin/operation-logs");
        assertThat(role).isNotNull();
        assertThat(role.value()).containsExactly(3);
        assertThat(getMapping).isNotNull();
        assertThat(getMapping.value()).isEmpty();
    }

    private OperationLogPageResponse samplePage() {
        OperationLogResponse record = new OperationLogResponse(7L, 2L, "farmer01", 1, "农户",
                "SUPPLY_CREATE", "发布供应信息", "POST", "/api/farmer/supplies",
                "127.0.0.1", LocalDateTime.of(2026, 12, 27, 14, 30));
        return new OperationLogPageResponse(Collections.singletonList(record), 1L, 2, 20);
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
}
