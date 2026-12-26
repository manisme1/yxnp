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
import com.yxnp.controller.FarmerDemandController;
import com.yxnp.dto.DemandPageResponse;
import com.yxnp.dto.FarmerDemandResponse;
import com.yxnp.entity.SysUser;
import com.yxnp.exception.DemandBusinessException;
import com.yxnp.exception.GlobalExceptionHandler;
import com.yxnp.mapper.SysUserMapper;
import com.yxnp.security.AuthInterceptor;
import com.yxnp.security.AuthSessionConstants;
import com.yxnp.security.CsrfInterceptor;
import com.yxnp.security.CsrfTokenManager;
import com.yxnp.security.RequireRole;
import com.yxnp.service.PurchaseDemandService;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Collections;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

/**
 * 农户采购需求接口的登录、角色和响应契约检查，不启动 Spring Boot、不连接数据库。
 */
class FarmerDemandControllerSecurityTest {

    private static final String FARMER_URL = "/api/farmer/demands";

    private PurchaseDemandService purchaseDemandService;

    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        purchaseDemandService = mock(PurchaseDemandService.class);
        SysUserMapper sysUserMapper = mock(SysUserMapper.class);
        when(sysUserMapper.selectCurrentUserById(1L))
                .thenReturn(user(1L, "admin01", "管理员", 3, 1));
        when(sysUserMapper.selectCurrentUserById(4L))
                .thenReturn(user(4L, "buyer01", "采购商", 2, 1));
        when(sysUserMapper.selectCurrentUserById(2L))
                .thenReturn(user(2L, "farmer01", "农户", 1, 1));

        mockMvc = MockMvcBuilders.standaloneSetup(
                        new FarmerDemandController(purchaseDemandService))
                .setControllerAdvice(new GlobalExceptionHandler())
                .addMappedInterceptors(new String[]{"/api/**"},
                        new CsrfInterceptor(new CsrfTokenManager(), new ObjectMapper()),
                        new AuthInterceptor(sysUserMapper, new ObjectMapper()))
                .build();
    }

    @Test
    void farmerListsApprovedDemandsWithQueryFiltersAndPagination() throws Exception {
        when(purchaseDemandService.getFarmerDemands("水果", 3L, "湛江", 2, 10))
                .thenReturn(new DemandPageResponse<>(
                        Collections.singletonList(response(31L, 4L)), 12L, 2, 10));

        mockMvc.perform(get(FARMER_URL).session(sessionWithUser(2L))
                        .param("keyword", "水果").param("categoryId", "3")
                        .param("region", "湛江").param("page", "2").param("pageSize", "10"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.message").value("农户采购需求列表查询成功"))
                .andExpect(jsonPath("$.data.total").value(12))
                .andExpect(jsonPath("$.data.page").value(2))
                .andExpect(jsonPath("$.data.totalPages").value(2))
                .andExpect(jsonPath("$.data.records[0].id").value(31))
                .andExpect(jsonPath("$.data.records[0].buyerId").value(4))
                .andExpect(jsonPath("$.data.records[0].title").value("采购徐闻菠萝"))
                .andExpect(jsonPath("$.data.records[0].auditStatus").doesNotExist())
                .andExpect(jsonPath("$.data.records[0].auditRemark").doesNotExist());
        verify(purchaseDemandService).getFarmerDemands("水果", 3L, "湛江", 2, 10);
    }

    @Test
    void farmerListUsesDefaultPaginationWhenQueryParametersAreAbsent() throws Exception {
        when(purchaseDemandService.getFarmerDemands(null, null, null, 1, 10))
                .thenReturn(new DemandPageResponse<>(
                        Collections.singletonList(response(31L, 4L)), 1L, 1, 10));

        mockMvc.perform(get(FARMER_URL).session(sessionWithUser(2L)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.page").value(1))
                .andExpect(jsonPath("$.data.pageSize").value(10));
        verify(purchaseDemandService).getFarmerDemands(null, null, null, 1, 10);
    }

    @Test
    void farmerReadsApprovedDemandDetailWithoutInternalAuditFields() throws Exception {
        when(purchaseDemandService.getFarmerDemandDetail(31L))
                .thenReturn(response(31L, 4L));

        mockMvc.perform(get(FARMER_URL + "/31").session(sessionWithUser(2L)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.message").value("农户采购需求详情查询成功"))
                .andExpect(jsonPath("$.data.id").value(31))
                .andExpect(jsonPath("$.data.buyerId").value(4))
                .andExpect(jsonPath("$.data.categoryId").value(3))
                .andExpect(jsonPath("$.data.title").value("采购徐闻菠萝"))
                .andExpect(jsonPath("$.data.description").value("用于校内水果供应"))
                .andExpect(jsonPath("$.data.quantity").value(20.00))
                .andExpect(jsonPath("$.data.expectedPrice").value(4.50))
                .andExpect(jsonPath("$.data.deliveryAddress").value("广东省湛江市"))
                .andExpect(jsonPath("$.data.deadline[0]").value(2027))
                .andExpect(jsonPath("$.data.deadline[1]").value(1))
                .andExpect(jsonPath("$.data.deadline[2]").value(10))
                .andExpect(jsonPath("$.data.auditStatus").doesNotExist())
                .andExpect(jsonPath("$.data.auditRemark").doesNotExist());
        verify(purchaseDemandService).getFarmerDemandDetail(31L);
    }

    @Test
    void anonymousVisitorsCannotUseFarmerDemandEndpoints() throws Exception {
        expectUnauthenticated(get(FARMER_URL));
        expectUnauthenticated(get(FARMER_URL + "/31"));
        verifyNoInteractions(purchaseDemandService);
    }

    @Test
    void buyerAndAdministratorCannotUseFarmerDemandEndpoints() throws Exception {
        MockHttpSession buyer = sessionWithUser(4L);
        expectForbidden(get(FARMER_URL).session(buyer));
        expectForbidden(get(FARMER_URL + "/31").session(buyer));

        MockHttpSession admin = sessionWithUser(1L);
        expectForbidden(get(FARMER_URL).session(admin));
        expectForbidden(get(FARMER_URL + "/31").session(admin));
        verifyNoInteractions(purchaseDemandService);
    }

    @Test
    void malformedDemandIdAndUnavailableDemandAreRejectedWithoutLeakingDetails() throws Exception {
        mockMvc.perform(get(FARMER_URL + "/not-a-number").session(sessionWithUser(2L)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.code").value("INVALID_REQUEST"));

        when(purchaseDemandService.getFarmerDemandDetail(999L))
                .thenThrow(DemandBusinessException.demandNotFound());
        mockMvc.perform(get(FARMER_URL + "/999").session(sessionWithUser(2L)))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.code").value("DEMAND_NOT_FOUND"))
                .andExpect(jsonPath("$.message").value("采购需求不存在"))
                .andExpect(jsonPath("$.data").doesNotExist());
        verify(purchaseDemandService).getFarmerDemandDetail(999L);
    }

    @Test
    void farmerDemandControllerDeclaresFarmerRoleAtClassLevel() {
        RequireRole role = FarmerDemandController.class.getAnnotation(RequireRole.class);

        assertThat(role).isNotNull();
        assertThat(role.value()).containsExactly(1);
    }

    private void expectUnauthenticated(MockHttpServletRequestBuilder builder) throws Exception {
        mockMvc.perform(builder)
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.code").value("UNAUTHENTICATED"))
                .andExpect(jsonPath("$.data").doesNotExist());
    }

    private void expectForbidden(MockHttpServletRequestBuilder builder) throws Exception {
        mockMvc.perform(builder)
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.code").value("FORBIDDEN"))
                .andExpect(jsonPath("$.data").doesNotExist());
    }

    private MockHttpSession sessionWithUser(Long userId) {
        MockHttpSession session = new MockHttpSession();
        session.setAttribute(AuthSessionConstants.AUTH_USER_ID, userId);
        return session;
    }

    private FarmerDemandResponse response(Long id, Long buyerId) {
        LocalDateTime time = LocalDateTime.of(2026, 12, 25, 10, 0, 0);
        return new FarmerDemandResponse(id, buyerId, 3L, "采购徐闻菠萝",
                "用于校内水果供应", new BigDecimal("20.00"), new BigDecimal("4.50"),
                "广东省湛江市", LocalDate.of(2027, 1, 10), time, time);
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
