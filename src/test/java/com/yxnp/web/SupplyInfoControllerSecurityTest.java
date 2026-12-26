package com.yxnp.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.yxnp.controller.AdminSupplyController;
import com.yxnp.controller.SupplyInfoController;
import com.yxnp.dto.AuditSupplyRequest;
import com.yxnp.dto.SupplyInfoCreateRequest;
import com.yxnp.dto.SupplyInfoPageResponse;
import com.yxnp.dto.SupplyInfoResponse;
import com.yxnp.dto.SupplyInfoUpdateRequest;
import com.yxnp.dto.UpdateStockRequest;
import com.yxnp.dto.UpdateShelfStatusRequest;
import com.yxnp.entity.SysUser;
import com.yxnp.exception.GlobalExceptionHandler;
import com.yxnp.exception.SupplyInfoBusinessException;
import com.yxnp.mapper.SysUserMapper;
import com.yxnp.security.AuthInterceptor;
import com.yxnp.security.AuthSessionConstants;
import com.yxnp.security.CsrfInterceptor;
import com.yxnp.security.CsrfTokenManager;
import com.yxnp.security.RequireRole;
import com.yxnp.service.SupplyInfoService;
import java.lang.reflect.Method;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Collections;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

/**
 * 供应信息管理 Web 层的纯 MockMvc 测试。
 *
 * 使用 Mock Service 与 Mock SysUserMapper，不加载 Spring Boot、不连接数据库；
 * 使用真实 CSRF 与登录拦截器，验证会话身份、角色、CSRF 和异常映射。
 */
class SupplyInfoControllerSecurityTest {

    private static final String FARMER_URL = "/api/farmer/supplies";
    private static final String ADMIN_PENDING_URL = "/api/admin/supplies/pending";
    private static final String ADMIN_DETAIL_URL = "/api/admin/supplies/7";
    private static final String ADMIN_AUDIT_URL = "/api/admin/supplies/7/audit";

    private SupplyInfoService supplyInfoService;

    private SysUserMapper sysUserMapper;

    private CsrfTokenManager csrfTokenManager;

    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        supplyInfoService = mock(SupplyInfoService.class);
        sysUserMapper = mock(SysUserMapper.class);
        csrfTokenManager = new CsrfTokenManager();
        when(sysUserMapper.selectCurrentUserById(1L)).thenReturn(user(1L, "admin01", 3, 1));
        when(sysUserMapper.selectCurrentUserById(2L)).thenReturn(user(2L, "farmer01", 1, 1));
        when(sysUserMapper.selectCurrentUserById(4L)).thenReturn(user(4L, "buyer01", 2, 1));

        ObjectMapper objectMapper = new ObjectMapper();
        CsrfInterceptor csrfInterceptor = new CsrfInterceptor(csrfTokenManager, objectMapper);
        AuthInterceptor authInterceptor = new AuthInterceptor(sysUserMapper, objectMapper);
        mockMvc = MockMvcBuilders.standaloneSetup(
                        new SupplyInfoController(supplyInfoService),
                        new AdminSupplyController(supplyInfoService))
                .setControllerAdvice(new GlobalExceptionHandler())
                .addMappedInterceptors(new String[]{"/api/**"}, csrfInterceptor, authInterceptor)
                .build();
    }

    @Test
    void farmerCreateUsesSessionIdentityCsrfAndDoesNotAcceptClientIdentityFields() throws Exception {
        when(supplyInfoService.createSupply(eq(2L), any(SupplyInfoCreateRequest.class)))
                .thenReturn(sampleResponse(7L, 0, 0));
        MockHttpSession session = sessionWithCsrf(2L);

        ResultActions actions = mockMvc.perform(post(FARMER_URL)
                        .session(session)
                        .header(CsrfTokenManager.CSRF_HEADER, csrfOf(session))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"categoryId\":2,\"productName\":\"雷州青椒\",\"description\":\"新鲜青椒\","
                                + "\"price\":2.50,\"unit\":\"斤\",\"origin\":\"湛江\",\"stock\":25,"
                                + "\"imageUrl\":\"/images/pepper.jpg\",\"farmerId\":99999,"
                                + "\"auditStatus\":1,\"shelfStatus\":0,\"userId\":99999}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.message").value("供应信息发布成功"))
                .andExpect(jsonPath("$.data.id").value(7))
                .andExpect(jsonPath("$.data.auditStatus").value(0))
                .andExpect(jsonPath("$.data.shelfStatus").value(0))
                .andExpect(jsonPath("$.data.auditRemark").doesNotExist())
                .andExpect(jsonPath("$.data.password").doesNotExist())
                .andExpect(jsonPath("$.data.passwordHash").doesNotExist());
        assertThat(actions).isNotNull();

        ArgumentCaptor<SupplyInfoCreateRequest> captor =
                ArgumentCaptor.forClass(SupplyInfoCreateRequest.class);
        verify(supplyInfoService).createSupply(eq(2L), captor.capture());
        assertThat(captor.getValue().getCategoryId()).isEqualTo(2L);
        assertThat(captor.getValue().getProductName()).isEqualTo("雷州青椒");
        assertThat(captor.getValue().getPrice()).isEqualByComparingTo("2.50");
        assertThat(captor.getValue().getStock()).isEqualByComparingTo("25");
    }

    @Test
    void farmerWriteEndpointsRequireCsrfValidRoleAndLogin() throws Exception {
        mockMvc.perform(post(FARMER_URL)
                        .session(sessionWithUser(2L))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(createBody()))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("CSRF_INVALID"));

        MockHttpSession buyerSession = sessionWithCsrf(4L);
        mockMvc.perform(post(FARMER_URL)
                        .session(buyerSession)
                        .header(CsrfTokenManager.CSRF_HEADER, csrfOf(buyerSession))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(createBody()))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"));

        MockHttpSession anonymous = sessionWithCsrfForAnonymous();
        mockMvc.perform(post(FARMER_URL)
                        .session(anonymous)
                        .header(CsrfTokenManager.CSRF_HEADER, csrfOf(anonymous))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(createBody()))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHENTICATED"));

        MockHttpSession noLogin = new MockHttpSession();
        mockMvc.perform(post(FARMER_URL).session(noLogin).contentType(MediaType.APPLICATION_JSON)
                        .content(createBody()))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("CSRF_INVALID"));

        verifyNoInteractions(supplyInfoService);
    }

    @Test
    void farmerListAndDetailPassSessionUserIdAndFilters() throws Exception {
        when(supplyInfoService.getFarmerSupplies(2L, 1, 0, 2, 20))
                .thenReturn(samplePage());

        mockMvc.perform(get(FARMER_URL)
                        .session(sessionWithUser(2L))
                        .param("auditStatus", "1")
                        .param("shelfStatus", "0")
                        .param("page", "2")
                        .param("pageSize", "20"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.message").value("供应信息列表查询成功"))
                .andExpect(jsonPath("$.data.total").value(1))
                .andExpect(jsonPath("$.data.page").value(2))
                .andExpect(jsonPath("$.data.pageSize").value(20))
                .andExpect(jsonPath("$.data.totalPages").value(1))
                .andExpect(jsonPath("$.data.records[0].id").value(7))
                .andExpect(jsonPath("$.data.records[0].farmerId").value(2))
                .andExpect(jsonPath("$.data.records[0].auditStatus").value(1))
                .andExpect(jsonPath("$.data.records[0].shelfStatus").value(0))
                .andExpect(jsonPath("$.data.records[0].password").doesNotExist());
        verify(supplyInfoService).getFarmerSupplies(2L, 1, 0, 2, 20);

        when(supplyInfoService.getFarmerSupplyDetail(2L, 7L)).thenReturn(sampleResponse(7L, 1, 0));
        mockMvc.perform(get(FARMER_URL + "/7").session(sessionWithUser(2L)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.message").value("供应信息详情查询成功"))
                .andExpect(jsonPath("$.data.id").value(7));
        verify(supplyInfoService).getFarmerSupplyDetail(2L, 7L);
    }

    @Test
    void farmerReadsDoNotRequireCsrfButDoRequireFarmerRole() throws Exception {
        when(supplyInfoService.getFarmerSupplies(2L, null, null, 1, 10))
                .thenReturn(samplePage());
        mockMvc.perform(get(FARMER_URL).session(sessionWithUser(2L)))
                .andExpect(status().isOk());

        mockMvc.perform(get(FARMER_URL).session(sessionWithUser(4L)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"));
        mockMvc.perform(get(FARMER_URL))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHENTICATED"));
        verify(supplyInfoService).getFarmerSupplies(2L, null, null, 1, 10);
    }

    @Test
    void farmerUpdateAndShelfStatusRequireCsrfAndUseSessionUserId() throws Exception {
        when(supplyInfoService.updateSupply(eq(2L), eq(7L), any(SupplyInfoUpdateRequest.class)))
                .thenReturn(sampleResponse(7L, 0, 0));
        MockHttpSession session = sessionWithCsrf(2L);

        mockMvc.perform(put(FARMER_URL + "/7")
                        .session(session)
                        .header(CsrfTokenManager.CSRF_HEADER, csrfOf(session))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"categoryId\":2,\"productName\":\"廉江红橙\",\"price\":6.80,"
                                + "\"unit\":\"箱\",\"farmerId\":99999,\"auditStatus\":1}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.message").value("供应信息修改成功"))
                .andExpect(jsonPath("$.data.auditStatus").value(0))
                .andExpect(jsonPath("$.data.shelfStatus").value(0));

        ArgumentCaptor<SupplyInfoUpdateRequest> updateCaptor =
                ArgumentCaptor.forClass(SupplyInfoUpdateRequest.class);
        verify(supplyInfoService).updateSupply(eq(2L), eq(7L), updateCaptor.capture());
        assertThat(updateCaptor.getValue().getProductName()).isEqualTo("廉江红橙");
        assertThat(updateCaptor.getValue().getPrice()).isEqualByComparingTo("6.80");

        when(supplyInfoService.updateShelfStatus(eq(2L), eq(7L), any(UpdateShelfStatusRequest.class)))
                .thenReturn(sampleResponse(7L, 1, 0));
        mockMvc.perform(patch(FARMER_URL + "/7/shelf-status")
                        .session(session)
                        .header(CsrfTokenManager.CSRF_HEADER, csrfOf(session))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"shelfStatus\":0,\"farmerId\":99999,\"auditStatus\":2}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.message").value("供应信息上下架状态更新成功"))
                .andExpect(jsonPath("$.data.shelfStatus").value(0));

        ArgumentCaptor<UpdateShelfStatusRequest> shelfCaptor =
                ArgumentCaptor.forClass(UpdateShelfStatusRequest.class);
        verify(supplyInfoService).updateShelfStatus(eq(2L), eq(7L), shelfCaptor.capture());
        assertThat(shelfCaptor.getValue().getShelfStatus()).isEqualTo(0);
    }

    @Test
    void farmerStockUpdateRequiresCsrfFarmerRoleAndUsesSessionUserId() throws Exception {
        SupplyInfoResponse updated = sampleResponse(7L, 1, 1);
        updated.setStock(new BigDecimal("0.00"));
        when(supplyInfoService.updateStock(eq(2L), eq(7L), any(UpdateStockRequest.class)))
                .thenReturn(updated);
        MockHttpSession session = sessionWithCsrf(2L);
        String body = "{\"stock\":0,\"farmerId\":99999,\"auditStatus\":2,\"shelfStatus\":0}";

        mockMvc.perform(patch(FARMER_URL + "/7/stock")
                        .session(session)
                        .header(CsrfTokenManager.CSRF_HEADER, csrfOf(session))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.message").value("供应库存修改成功"))
                .andExpect(jsonPath("$.data.stock").value(0))
                .andExpect(jsonPath("$.data.auditStatus").value(1))
                .andExpect(jsonPath("$.data.shelfStatus").value(1));

        ArgumentCaptor<UpdateStockRequest> captor = ArgumentCaptor.forClass(UpdateStockRequest.class);
        verify(supplyInfoService).updateStock(eq(2L), eq(7L), captor.capture());
        assertThat(captor.getValue().getStock()).isEqualByComparingTo("0");

        MockHttpSession noCsrf = sessionWithUser(2L);
        mockMvc.perform(patch(FARMER_URL + "/7/stock")
                        .session(noCsrf)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("CSRF_INVALID"));

        MockHttpSession buyer = sessionWithCsrf(4L);
        mockMvc.perform(patch(FARMER_URL + "/7/stock")
                        .session(buyer)
                        .header(CsrfTokenManager.CSRF_HEADER, csrfOf(buyer))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"));
    }

    @Test
    void farmerUpdateAndShelfStatusWithoutCsrfAreRejectedBeforeService() throws Exception {
        MockHttpSession session = sessionWithUser(2L);
        mockMvc.perform(put(FARMER_URL + "/7")
                        .session(session)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"categoryId\":2,\"productName\":\"x\",\"price\":1}"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("CSRF_INVALID"));
        mockMvc.perform(patch(FARMER_URL + "/7/shelf-status")
                        .session(session)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"shelfStatus\":0}"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("CSRF_INVALID"));
        verifyNoInteractions(supplyInfoService);
    }

    @Test
    void adminPendingListUsesSessionAdminAndPaging() throws Exception {
        when(supplyInfoService.getPendingSupplies(1L, 2, 5)).thenReturn(samplePage());

        mockMvc.perform(get(ADMIN_PENDING_URL)
                        .session(sessionWithUser(1L))
                        .param("page", "2")
                        .param("pageSize", "5"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.message").value("待审核供应信息列表查询成功"))
                .andExpect(jsonPath("$.data.records[0].id").value(7))
                .andExpect(jsonPath("$.data.total").value(1));
        verify(supplyInfoService).getPendingSupplies(1L, 2, 5);
    }

    @Test
    void adminAuditUsesSessionAdminCsrfAndIgnoresClientIdentityFields() throws Exception {
        when(supplyInfoService.auditSupply(eq(1L), eq(7L), any(AuditSupplyRequest.class)))
                .thenReturn(sampleResponse(7L, 2, 1));
        MockHttpSession session = sessionWithCsrf(1L);

        mockMvc.perform(patch(ADMIN_AUDIT_URL)
                        .session(session)
                        .header(CsrfTokenManager.CSRF_HEADER, csrfOf(session))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"auditStatus\":2,\"auditRemark\":\"缺少产地\","
                                + "\"adminId\":99999,\"userId\":99999,\"shelfStatus\":0}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.message").value("供应信息审核成功"))
                .andExpect(jsonPath("$.data.auditStatus").value(2))
                .andExpect(jsonPath("$.data.auditRemark").value("缺少产地"));

        ArgumentCaptor<AuditSupplyRequest> captor = ArgumentCaptor.forClass(AuditSupplyRequest.class);
        verify(supplyInfoService).auditSupply(eq(1L), eq(7L), captor.capture());
        assertThat(captor.getValue().getAuditStatus()).isEqualTo(2);
        assertThat(captor.getValue().getAuditRemark()).isEqualTo("缺少产地");
    }

    @Test
    void adminDetailBySupplyIdUsesSessionAdminAndReturnsFarmerIdentity() throws Exception {
        when(supplyInfoService.getAdminSupplyDetail(1L, 7L))
                .thenReturn(sampleResponse(7L, 1, 1));

        mockMvc.perform(get(ADMIN_DETAIL_URL).session(sessionWithUser(1L)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.message").value("供应信息查询成功"))
                .andExpect(jsonPath("$.data.id").value(7))
                .andExpect(jsonPath("$.data.farmerId").value(2L))
                .andExpect(jsonPath("$.data.productName").value("雷州青椒"))
                .andExpect(jsonPath("$.data.auditStatus").value(1));
        verify(supplyInfoService).getAdminSupplyDetail(1L, 7L);
    }

    @Test
    void adminDetailRejectsAnonymousAndNonAdminAndKeepsNotFound() throws Exception {
        mockMvc.perform(get(ADMIN_DETAIL_URL))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHENTICATED"));
        mockMvc.perform(get(ADMIN_DETAIL_URL).session(sessionWithUser(4L)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"));
        mockMvc.perform(get(ADMIN_DETAIL_URL).session(sessionWithUser(2L)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"));
        verifyNoInteractions(supplyInfoService);

        when(supplyInfoService.getAdminSupplyDetail(1L, 7L))
                .thenThrow(SupplyInfoBusinessException.supplyNotFound());
        mockMvc.perform(get(ADMIN_DETAIL_URL).session(sessionWithUser(1L)))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("SUPPLY_NOT_FOUND"));
    }

    @Test
    void adminEndpointsRequireAdminRoleAndCsrf() throws Exception {
        mockMvc.perform(get(ADMIN_PENDING_URL))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHENTICATED"));
        mockMvc.perform(get(ADMIN_PENDING_URL).session(sessionWithUser(4L)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"));
        mockMvc.perform(get(ADMIN_PENDING_URL).session(sessionWithUser(2L)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"));

        MockHttpSession adminWithoutCsrf = sessionWithUser(1L);
        mockMvc.perform(patch(ADMIN_AUDIT_URL)
                        .session(adminWithoutCsrf)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"auditStatus\":1}"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("CSRF_INVALID"));

        MockHttpSession buyerWithCsrf = sessionWithCsrf(4L);
        mockMvc.perform(patch(ADMIN_AUDIT_URL)
                        .session(buyerWithCsrf)
                        .header(CsrfTokenManager.CSRF_HEADER, csrfOf(buyerWithCsrf))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"auditStatus\":1}"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"));
        verifyNoInteractions(supplyInfoService);
    }

    @Test
    void supplyBusinessErrorsKeepHttpStatusAndCode() throws Exception {
        MockHttpSession farmer = sessionWithCsrf(2L);
        when(supplyInfoService.createSupply(eq(2L), any(SupplyInfoCreateRequest.class)))
                .thenThrow(SupplyInfoBusinessException.invalidRequest("商品名称不能为空"));
        mockMvc.perform(post(FARMER_URL)
                        .session(farmer)
                        .header(CsrfTokenManager.CSRF_HEADER, csrfOf(farmer))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(createBody()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_REQUEST"))
                .andExpect(jsonPath("$.message").value("商品名称不能为空"));

        when(supplyInfoService.updateShelfStatus(eq(2L), eq(7L), any(UpdateShelfStatusRequest.class)))
                .thenThrow(SupplyInfoBusinessException.notApproved());
        mockMvc.perform(patch(FARMER_URL + "/7/shelf-status")
                        .session(farmer)
                        .header(CsrfTokenManager.CSRF_HEADER, csrfOf(farmer))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"shelfStatus\":0}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("SUPPLY_NOT_APPROVED"));

        MockHttpSession admin = sessionWithCsrf(1L);
        when(supplyInfoService.auditSupply(eq(1L), eq(7L), any(AuditSupplyRequest.class)))
                .thenThrow(SupplyInfoBusinessException.alreadyAudited());
        mockMvc.perform(patch(ADMIN_AUDIT_URL)
                        .session(admin)
                        .header(CsrfTokenManager.CSRF_HEADER, csrfOf(admin))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"auditStatus\":1}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("SUPPLY_ALREADY_AUDITED"));

        when(supplyInfoService.getFarmerSupplyDetail(2L, 7L))
                .thenThrow(SupplyInfoBusinessException.accessDenied());
        mockMvc.perform(get(FARMER_URL + "/7").session(sessionWithUser(2L)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("SUPPLY_ACCESS_DENIED"));
    }

    @Test
    void farmerDeleteUsesSessionIdentityCsrfAndReturnsSuccess() throws Exception {
        MockHttpSession session = sessionWithCsrf(2L);

        mockMvc.perform(delete(FARMER_URL + "/7")
                        .session(session)
                        .header(CsrfTokenManager.CSRF_HEADER, csrfOf(session)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.message").value("供应信息删除成功"));

        verify(supplyInfoService).deleteSupply(2L, 7L);
    }

    @Test
    void farmerDeleteRequiresCsrfActiveFarmerRoleAndLogin() throws Exception {
        mockMvc.perform(delete(FARMER_URL + "/7")
                        .session(sessionWithUser(2L)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("CSRF_INVALID"));

        MockHttpSession buyerSession = sessionWithCsrf(4L);
        mockMvc.perform(delete(FARMER_URL + "/7")
                        .session(buyerSession)
                        .header(CsrfTokenManager.CSRF_HEADER, csrfOf(buyerSession)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"));

        MockHttpSession anonymous = sessionWithCsrfForAnonymous();
        mockMvc.perform(delete(FARMER_URL + "/7")
                        .session(anonymous)
                        .header(CsrfTokenManager.CSRF_HEADER, csrfOf(anonymous)))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHENTICATED"));

        when(sysUserMapper.selectCurrentUserById(3L)).thenReturn(user(3L, "disabledFarmer", 1, 0));
        MockHttpSession disabled = sessionWithCsrf(3L);
        mockMvc.perform(delete(FARMER_URL + "/7")
                        .session(disabled)
                        .header(CsrfTokenManager.CSRF_HEADER, csrfOf(disabled)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("ACCOUNT_DISABLED"));

        verifyNoInteractions(supplyInfoService);
    }

    @Test
    void farmerDeleteMapsReferenceConflictAndMissingRecordToExistingErrorCodes() throws Exception {
        doThrow(SupplyInfoBusinessException.supplyInUse())
                .doThrow(SupplyInfoBusinessException.supplyNotFound())
                .when(supplyInfoService).deleteSupply(2L, 7L);
        MockHttpSession session = sessionWithCsrf(2L);

        mockMvc.perform(delete(FARMER_URL + "/7")
                        .session(session)
                        .header(CsrfTokenManager.CSRF_HEADER, csrfOf(session)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.code").value("SUPPLY_IN_USE"))
                .andExpect(jsonPath("$.message").value(
                        "供应信息已被订单、虚拟订单明细或旧咨询记录引用，无法删除"));

        mockMvc.perform(delete(FARMER_URL + "/7")
                        .session(session)
                        .header(CsrfTokenManager.CSRF_HEADER, csrfOf(session)))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("SUPPLY_NOT_FOUND"));
    }

    @Test
    void farmerDeleteMapsOnShelfConflictToDedicatedErrorCode() throws Exception {
        doThrow(SupplyInfoBusinessException.supplyOnShelf())
                .when(supplyInfoService).deleteSupply(2L, 7L);
        MockHttpSession session = sessionWithCsrf(2L);

        mockMvc.perform(delete(FARMER_URL + "/7")
                        .session(session)
                        .header(CsrfTokenManager.CSRF_HEADER, csrfOf(session)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.code").value("SUPPLY_ON_SHELF"))
                .andExpect(jsonPath("$.message").value("已上架的供应信息不能删除，请先下架后再试"));

        verify(supplyInfoService).deleteSupply(2L, 7L);
    }

    @Test
    void controllerMethodsDeclareExpectedFarmerAndAdminRoles() throws Exception {
        Method create = SupplyInfoController.class.getMethod("createSupply",
                com.yxnp.security.LoginUser.class, SupplyInfoCreateRequest.class);
        Method list = SupplyInfoController.class.getMethod("getFarmerSupplies",
                com.yxnp.security.LoginUser.class, Integer.class, Integer.class, int.class, int.class);
        Method detail = SupplyInfoController.class.getMethod("getFarmerSupplyDetail",
                com.yxnp.security.LoginUser.class, Long.class);
        Method update = SupplyInfoController.class.getMethod("updateSupply",
                com.yxnp.security.LoginUser.class, Long.class, SupplyInfoUpdateRequest.class);
        Method deleteMethod = SupplyInfoController.class.getMethod("deleteSupply",
                com.yxnp.security.LoginUser.class, Long.class);
        Method shelf = SupplyInfoController.class.getMethod("updateShelfStatus",
                com.yxnp.security.LoginUser.class, Long.class, UpdateShelfStatusRequest.class);
        Method stock = SupplyInfoController.class.getMethod("updateStock",
                com.yxnp.security.LoginUser.class, Long.class, UpdateStockRequest.class);
        Method pending = AdminSupplyController.class.getMethod("getPendingSupplies",
                com.yxnp.security.LoginUser.class, int.class, int.class);
        Method adminDetail = AdminSupplyController.class.getMethod("getSupplyDetail",
                com.yxnp.security.LoginUser.class, Long.class);
        Method audit = AdminSupplyController.class.getMethod("auditSupply",
                com.yxnp.security.LoginUser.class, Long.class, AuditSupplyRequest.class);
        for (Method method : new Method[]{create, list, detail, update, deleteMethod, shelf, stock}) {
            assertThat(method.getAnnotation(RequireRole.class).value()).containsExactly(1);
        }
        assertThat(pending.getAnnotation(RequireRole.class).value()).containsExactly(3);
        assertThat(adminDetail.getAnnotation(RequireRole.class).value()).containsExactly(3);
        assertThat(audit.getAnnotation(RequireRole.class).value()).containsExactly(3);
    }

    private ResultActions performAdminPatch(MockHttpSession session, String body) throws Exception {
        return mockMvc.perform(patch(ADMIN_AUDIT_URL)
                .session(session)
                .header(CsrfTokenManager.CSRF_HEADER, csrfOf(session))
                .contentType(MediaType.APPLICATION_JSON)
                .content(body));
    }

    private String createBody() {
        return "{\"categoryId\":2,\"productName\":\"雷州青椒\",\"description\":\"新鲜青椒\","
                + "\"price\":2.50,\"unit\":\"斤\",\"origin\":\"湛江\",\"stock\":25}";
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

    private MockHttpSession sessionWithCsrfForAnonymous() {
        MockHttpSession session = new MockHttpSession();
        csrfTokenManager.getOrCreateToken(session);
        return session;
    }

    private String csrfOf(MockHttpSession session) {
        return (String) session.getAttribute(AuthSessionConstants.AUTH_CSRF_TOKEN);
    }

    private SupplyInfoPageResponse samplePage() {
        return new SupplyInfoPageResponse(
                Collections.singletonList(sampleResponse(7L, 1, 0)), 1L, 2, 20);
    }

    private SupplyInfoResponse sampleResponse(Long id, int auditStatus, int shelfStatus) {
        SupplyInfoResponse response = new SupplyInfoResponse();
        response.setId(id);
        response.setFarmerId(2L);
        response.setFarmerUsername("farmer01");
        response.setFarmerRealName("陈志强");
        response.setCategoryId(2L);
        response.setCategoryName("蔬菜");
        response.setProductName("雷州青椒");
        response.setDescription("新鲜青椒");
        response.setPrice(new BigDecimal("2.50"));
        response.setStock(new BigDecimal("25.00"));
        response.setUnit("斤");
        response.setOrigin("湛江");
        response.setImageUrl("/images/pepper.jpg");
        response.setAuditStatus(auditStatus);
        response.setAuditRemark(auditStatus == 2 ? "缺少产地" : null);
        response.setShelfStatus(shelfStatus);
        response.setCreateTime(LocalDateTime.of(2026, 12, 23, 10, 0, 0));
        response.setUpdateTime(LocalDateTime.of(2026, 12, 23, 10, 1, 0));
        return response;
    }

    private SysUser user(Long id, String username, int role, int status) {
        SysUser user = new SysUser();
        user.setId(id);
        user.setUsername(username);
        user.setPassword("$2a$10$storedPasswordHashForTestOnly");
        user.setRealName("用户" + id);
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
