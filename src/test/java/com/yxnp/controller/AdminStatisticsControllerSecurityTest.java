package com.yxnp.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.yxnp.dto.AdminStatisticsOverviewResponse;
import com.yxnp.entity.SysUser;
import com.yxnp.exception.GlobalExceptionHandler;
import com.yxnp.mapper.SysUserMapper;
import com.yxnp.security.AuthInterceptor;
import com.yxnp.security.AuthSessionConstants;
import com.yxnp.security.CsrfInterceptor;
import com.yxnp.security.CsrfTokenManager;
import com.yxnp.security.RequireRole;
import com.yxnp.service.AdminStatisticsService;
import java.lang.reflect.Method;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;

/**
 * 管理员统计接口权限与返回结构测试，不加载 Spring Boot、不连接数据库。
 */
class AdminStatisticsControllerSecurityTest {

    private AdminStatisticsService adminStatisticsService;

    private SysUserMapper sysUserMapper;

    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        adminStatisticsService = mock(AdminStatisticsService.class);
        sysUserMapper = mock(SysUserMapper.class);
        when(sysUserMapper.selectCurrentUserById(1L))
                .thenReturn(user(1L, "admin", "系统管理员", 3, 1));
        when(sysUserMapper.selectCurrentUserById(2L))
                .thenReturn(user(2L, "farmer01", "陈志强", 1, 1));
        when(sysUserMapper.selectCurrentUserById(4L))
                .thenReturn(user(4L, "buyer01", "林海", 2, 1));

        ObjectMapper objectMapper = new ObjectMapper();
        mockMvc = MockMvcBuilders.standaloneSetup(
                        new AdminStatisticsController(adminStatisticsService))
                .setControllerAdvice(new GlobalExceptionHandler())
                .addMappedInterceptors(new String[]{"/api/**"},
                        new CsrfInterceptor(new CsrfTokenManager(), objectMapper),
                        new AuthInterceptor(sysUserMapper, objectMapper))
                .build();
    }

    @Test
    void overviewRejectsAnonymousBuyerAndFarmerBeforeCallingService() throws Exception {
        mockMvc.perform(get("/api/admin/statistics/overview"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHENTICATED"));
        mockMvc.perform(get("/api/admin/statistics/overview").session(sessionWithUser(4L)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"));
        mockMvc.perform(get("/api/admin/statistics/overview").session(sessionWithUser(2L)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"));
        verifyNoInteractions(adminStatisticsService);
    }

    @Test
    void adminReceivesUnifiedSuccessResponseWithFullStatistics() throws Exception {
        when(adminStatisticsService.getOverview()).thenReturn(sampleOverview());

        mockMvc.perform(get("/api/admin/statistics/overview").session(sessionWithUser(1L)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.code").value("OK"))
                .andExpect(jsonPath("$.message").value("管理员业务统计查询成功"))
                .andExpect(jsonPath("$.data.userTotal").value(18))
                .andExpect(jsonPath("$.data.farmerTotal").value(11))
                .andExpect(jsonPath("$.data.buyerTotal").value(6))
                .andExpect(jsonPath("$.data.supplyTotal").value(31))
                .andExpect(jsonPath("$.data.demandTotal").value(12))
                .andExpect(jsonPath("$.data.orderTotal").value(7))
                .andExpect(jsonPath("$.data.totalOrderAmount").value(1234.5))
                .andExpect(jsonPath("$.data.orderStatusDistribution.length()").value(5))
                .andExpect(jsonPath("$.data.orderStatusDistribution[0].status").value(0))
                .andExpect(jsonPath("$.data.orderStatusDistribution[0].label").value("待确认"))
                .andExpect(jsonPath("$.data.orderStatusDistribution[0].count").value(1))
                .andExpect(jsonPath("$.data.orderStatusDistribution[4].status").value(4))
                .andExpect(jsonPath("$.data.orderStatusDistribution[4].label").value("已完成"))
                .andExpect(jsonPath("$.data.orderStatusDistribution[4].count").value(2));
        verify(adminStatisticsService).getOverview();
    }

    @Test
    void overviewMappingRequiresAdminRoleAndExpectedPath() throws Exception {
        Method method = AdminStatisticsController.class.getMethod("getOverview");
        GetMapping mapping = method.getAnnotation(GetMapping.class);
        RequireRole requireRole = method.getAnnotation(RequireRole.class);
        RequestMapping classMapping =
                AdminStatisticsController.class.getAnnotation(RequestMapping.class);

        assertThat(classMapping).isNotNull();
        assertThat(classMapping.value()).containsExactly("/api/admin/statistics");
        assertThat(mapping).isNotNull();
        assertThat(mapping.value()).containsExactly("/overview");
        assertThat(requireRole).isNotNull();
        assertThat(requireRole.value()).containsExactly(3);
    }

    private AdminStatisticsOverviewResponse sampleOverview() {
        List<AdminStatisticsOverviewResponse.OrderStatusItem> distribution =
                new ArrayList<AdminStatisticsOverviewResponse.OrderStatusItem>();
        distribution.add(new AdminStatisticsOverviewResponse.OrderStatusItem(0, "待确认", 1L));
        distribution.add(new AdminStatisticsOverviewResponse.OrderStatusItem(
                1, "已确认待支付", 0L));
        distribution.add(new AdminStatisticsOverviewResponse.OrderStatusItem(
                2, "已支付待发货", 3L));
        distribution.add(new AdminStatisticsOverviewResponse.OrderStatusItem(3, "已发货", 0L));
        distribution.add(new AdminStatisticsOverviewResponse.OrderStatusItem(4, "已完成", 2L));
        return new AdminStatisticsOverviewResponse(18L, 11L, 6L, 31L, 12L, 7L,
                new BigDecimal("1234.50"), distribution);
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
}
