package com.yxnp.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.yxnp.controller.AdminCategoryController;
import com.yxnp.dto.CategoryCreateRequest;
import com.yxnp.dto.CategoryResponse;
import com.yxnp.dto.CategoryStatusRequest;
import com.yxnp.dto.CategoryUpdateRequest;
import com.yxnp.entity.SysUser;
import com.yxnp.exception.CategoryBusinessException;
import com.yxnp.exception.GlobalExceptionHandler;
import com.yxnp.mapper.SysUserMapper;
import com.yxnp.security.AuthInterceptor;
import com.yxnp.security.AuthSessionConstants;
import com.yxnp.security.CsrfInterceptor;
import com.yxnp.security.CsrfTokenManager;
import com.yxnp.security.RequireRole;
import com.yxnp.service.ProductCategoryService;
import java.time.LocalDateTime;
import java.util.Arrays;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

/**
 * 管理员分类接口 Web 层测试。
 *
 * 使用真实的登录、角色和 CSRF 拦截器，Mock Service 与 Mock 用户 Mapper，
 * 不加载 Spring Boot，也不连接数据库。
 */
class AdminCategoryControllerSecurityTest {

    private static final String LIST_URL = "/api/admin/categories";

    private ProductCategoryService productCategoryService;

    private SysUserMapper sysUserMapper;

    private CsrfTokenManager csrfTokenManager;

    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        productCategoryService = mock(ProductCategoryService.class);
        sysUserMapper = mock(SysUserMapper.class);
        csrfTokenManager = new CsrfTokenManager();
        when(sysUserMapper.selectCurrentUserById(1L))
                .thenReturn(user(1L, "admin01", "管理员", 3, 1));
        when(sysUserMapper.selectCurrentUserById(4L))
                .thenReturn(user(4L, "buyer01", "采购商", 2, 1));
        when(sysUserMapper.selectCurrentUserById(2L))
                .thenReturn(user(2L, "farmer01", "农户", 1, 1));

        ObjectMapper objectMapper = new ObjectMapper();
        mockMvc = MockMvcBuilders.standaloneSetup(
                        new AdminCategoryController(productCategoryService))
                .setControllerAdvice(new GlobalExceptionHandler())
                .addMappedInterceptors(new String[]{"/api/**"},
                        new CsrfInterceptor(csrfTokenManager, objectMapper),
                        new AuthInterceptor(sysUserMapper, objectMapper))
                .build();
    }

    @Test
    void adminCanListAllCategoriesIncludingDisabledOnes() throws Exception {
        when(productCategoryService.getCategories()).thenReturn(Arrays.asList(
                response(1L, "水果", "水果分类", 1, 1),
                response(2L, "粮油", "粮油分类", 2, 0)));

        mockMvc.perform(get(LIST_URL).session(sessionWithUser(1L)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.message").value("分类列表查询成功"))
                .andExpect(jsonPath("$.data.length()").value(2))
                .andExpect(jsonPath("$.data[0].id").value(1))
                .andExpect(jsonPath("$.data[0].categoryName").value("水果"))
                .andExpect(jsonPath("$.data[0].status").value(1))
                .andExpect(jsonPath("$.data[1].id").value(2))
                .andExpect(jsonPath("$.data[1].status").value(0));

        verify(productCategoryService).getCategories();
    }

    @Test
    void adminCanCreateCategoryAndServerControlledFieldsAreNotInRequest() throws Exception {
        when(productCategoryService.createCategory(any(CategoryCreateRequest.class)))
                .thenReturn(response(6L, "特色农产品", "特色农产品分类", 6, 1));
        MockHttpSession session = sessionWithCsrf(1L);
        String body = "{\"categoryName\":\"特色农产品\",\"description\":\"特色农产品分类\","
                + "\"sortOrder\":6,\"id\":999,\"status\":0,"
                + "\"createTime\":\"2000-01-01T00:00:00\",\"updateTime\":\"2000-01-01T00:00:00\"}";

        mockMvc.perform(withCsrf(post(LIST_URL), session, body))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.message").value("分类创建成功"))
                .andExpect(jsonPath("$.data.id").value(6))
                .andExpect(jsonPath("$.data.categoryName").value("特色农产品"))
                .andExpect(jsonPath("$.data.sortOrder").value(6))
                .andExpect(jsonPath("$.data.status").value(1));

        ArgumentCaptor<CategoryCreateRequest> captor =
                ArgumentCaptor.forClass(CategoryCreateRequest.class);
        verify(productCategoryService).createCategory(captor.capture());
        assertThat(captor.getValue().getCategoryName()).isEqualTo("特色农产品");
        assertThat(captor.getValue().getDescription()).isEqualTo("特色农产品分类");
        assertThat(captor.getValue().getSortOrder()).isEqualTo(6);
    }

    @Test
    void adminCanUpdateCategory() throws Exception {
        when(productCategoryService.updateCategory(eq(1L), any(CategoryUpdateRequest.class)))
                .thenReturn(response(1L, "优质水果", "优质水果及特色水果", 1, 1));
        MockHttpSession session = sessionWithCsrf(1L);

        mockMvc.perform(withCsrf(put(LIST_URL + "/1"), session,
                        "{\"categoryName\":\"优质水果\",\"description\":\"优质水果及特色水果\","
                                + "\"sortOrder\":1,\"status\":0}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.message").value("分类修改成功"))
                .andExpect(jsonPath("$.data.id").value(1))
                .andExpect(jsonPath("$.data.categoryName").value("优质水果"))
                .andExpect(jsonPath("$.data.sortOrder").value(1));

        ArgumentCaptor<CategoryUpdateRequest> captor =
                ArgumentCaptor.forClass(CategoryUpdateRequest.class);
        verify(productCategoryService).updateCategory(eq(1L), captor.capture());
        assertThat(captor.getValue().getCategoryName()).isEqualTo("优质水果");
        assertThat(captor.getValue().getSortOrder()).isEqualTo(1);
    }

    @Test
    void adminCanDisableAndReenableCategory() throws Exception {
        when(productCategoryService.updateCategoryStatus(eq(1L), any(CategoryStatusRequest.class)))
                .thenReturn(response(1L, "水果", "水果分类", 1, 0),
                        response(1L, "水果", "水果分类", 1, 1));
        MockHttpSession session = sessionWithCsrf(1L);

        mockMvc.perform(withCsrf(patch(LIST_URL + "/1/status"), session, "{\"status\":0}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.message").value("分类状态更新成功"))
                .andExpect(jsonPath("$.data.status").value(0));
        mockMvc.perform(withCsrf(patch(LIST_URL + "/1/status"), session, "{\"status\":1}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value(1));

        ArgumentCaptor<CategoryStatusRequest> captor =
                ArgumentCaptor.forClass(CategoryStatusRequest.class);
        verify(productCategoryService, org.mockito.Mockito.times(2))
                .updateCategoryStatus(eq(1L), captor.capture());
        assertThat(captor.getAllValues()).extracting(CategoryStatusRequest::getStatus)
                .containsExactly(0, 1);
    }

    @Test
    void anonymousUserCannotUseAnyAdminCategoryEndpoint() throws Exception {
        mockMvc.perform(get(LIST_URL))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHENTICATED"));

        mockMvc.perform(withCsrf(post(LIST_URL), sessionWithCsrf(null),
                        "{\"categoryName\":\"特色农产品\"}"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHENTICATED"));
        mockMvc.perform(withCsrf(put(LIST_URL + "/1"), sessionWithCsrf(null),
                        "{\"categoryName\":\"水果\",\"sortOrder\":1}"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHENTICATED"));
        mockMvc.perform(withCsrf(patch(LIST_URL + "/1/status"), sessionWithCsrf(null),
                        "{\"status\":0}"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHENTICATED"));

        verifyNoInteractions(productCategoryService);
    }

    @Test
    void buyerCannotUseAnyAdminCategoryEndpoint() throws Exception {
        expectForbiddenForAllCategoryMethods(4L);
        verifyNoInteractions(productCategoryService);
    }

    @Test
    void farmerCannotUseAnyAdminCategoryEndpoint() throws Exception {
        expectForbiddenForAllCategoryMethods(2L);
        verifyNoInteractions(productCategoryService);
    }

    @Test
    void malformedJsonMalformedIdAndMissingBodyAreRejectedBeforeService() throws Exception {
        MockHttpSession session = sessionWithCsrf(1L);

        mockMvc.perform(withCsrf(post(LIST_URL), session,
                        "{\"categoryName\":\"特色农产品\",\"sortOrder\":\"not-an-integer\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.code").value("INVALID_REQUEST"));
        mockMvc.perform(withCsrf(put(LIST_URL + "/not-a-number"), session,
                        "{\"categoryName\":\"水果\",\"sortOrder\":1}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_REQUEST"));
        mockMvc.perform(post(LIST_URL).session(session)
                        .header(CsrfTokenManager.CSRF_HEADER, csrfOf(session))
                        .contentType(MediaType.APPLICATION_JSON))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_REQUEST"));

        verifyNoInteractions(productCategoryService);
    }

    @Test
    void categoryBusinessErrorsUseUnifiedResponseWithoutLeakingDatabaseDetails() throws Exception {
        when(productCategoryService.createCategory(any(CategoryCreateRequest.class)))
                .thenThrow(CategoryBusinessException.categoryNameAlreadyExists());
        when(productCategoryService.updateCategory(eq(999L), any(CategoryUpdateRequest.class)))
                .thenThrow(CategoryBusinessException.categoryNotFound());
        when(productCategoryService.updateCategoryStatus(eq(1L), any(CategoryStatusRequest.class)))
                .thenThrow(CategoryBusinessException.invalidRequest("分类状态只能是0或1"));
        MockHttpSession session = sessionWithCsrf(1L);

        mockMvc.perform(withCsrf(post(LIST_URL), session,
                        "{\"categoryName\":\"水果\",\"sortOrder\":1}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.code")
                        .value("CATEGORY_NAME_ALREADY_EXISTS"))
                .andExpect(jsonPath("$.message").value("分类名称已存在"))
                .andExpect(jsonPath("$.data").doesNotExist());
        mockMvc.perform(withCsrf(put(LIST_URL + "/999"), session,
                        "{\"categoryName\":\"水果\",\"sortOrder\":1}"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("CATEGORY_NOT_FOUND"))
                .andExpect(jsonPath("$.message").value("分类不存在"));
        mockMvc.perform(withCsrf(patch(LIST_URL + "/1/status"), session, "{\"status\":2}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_REQUEST"))
                .andExpect(jsonPath("$.message").value("分类状态只能是0或1"));
    }

    @Test
    void controllerDeclaresAdminRoleAtClassLevelForEveryEndpoint() {
        RequireRole requireRole = AdminCategoryController.class.getAnnotation(RequireRole.class);

        assertThat(requireRole).isNotNull();
        assertThat(requireRole.value()).containsExactly(3);
    }

    private void expectForbiddenForAllCategoryMethods(Long userId) throws Exception {
        MockHttpSession session = sessionWithCsrf(userId);

        mockMvc.perform(get(LIST_URL).session(session))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"));
        mockMvc.perform(withCsrf(post(LIST_URL), session, "{\"categoryName\":\"特色农产品\"}"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"));
        mockMvc.perform(withCsrf(put(LIST_URL + "/1"), session,
                        "{\"categoryName\":\"水果\",\"sortOrder\":1}"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"));
        mockMvc.perform(withCsrf(patch(LIST_URL + "/1/status"), session, "{\"status\":1}"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"));
    }

    private MockHttpServletRequestBuilder withCsrf(MockHttpServletRequestBuilder builder,
                                                   MockHttpSession session, String body) {
        return builder.session(session)
                .header(CsrfTokenManager.CSRF_HEADER, csrfOf(session))
                .contentType(MediaType.APPLICATION_JSON)
                .content(body);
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

    private CategoryResponse response(Long id, String name, String description,
                                      int sortOrder, int status) {
        return new CategoryResponse(id, name, description, sortOrder, status,
                LocalDateTime.of(2026, 12, 23, 19, 0, 0),
                LocalDateTime.of(2026, 12, 23, 19, 1, 0));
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
