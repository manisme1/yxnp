package com.yxnp.web;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.yxnp.controller.CategoryOptionController;
import com.yxnp.dto.CategoryResponse;
import com.yxnp.entity.SysUser;
import com.yxnp.exception.GlobalExceptionHandler;
import com.yxnp.mapper.SysUserMapper;
import com.yxnp.security.AuthInterceptor;
import com.yxnp.security.AuthSessionConstants;
import com.yxnp.security.CsrfInterceptor;
import com.yxnp.security.CsrfTokenManager;
import com.yxnp.service.ProductCategoryService;
import java.time.LocalDateTime;
import java.util.Arrays;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

/**
 * 普通登录用户启用分类只读接口的权限和响应测试。
 */
class CategoryOptionControllerSecurityTest {

    private static final String URL = "/api/categories/enabled";

    private ProductCategoryService productCategoryService;

    private SysUserMapper sysUserMapper;

    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        productCategoryService = mock(ProductCategoryService.class);
        sysUserMapper = mock(SysUserMapper.class);
        when(sysUserMapper.selectCurrentUserById(1L))
                .thenReturn(user(1L, "admin01", "管理员", 3, 1));
        when(sysUserMapper.selectCurrentUserById(4L))
                .thenReturn(user(4L, "buyer01", "林海", 2, 1));
        when(sysUserMapper.selectCurrentUserById(2L))
                .thenReturn(user(2L, "farmer01", "陈志强", 1, 1));

        ObjectMapper objectMapper = new ObjectMapper();
        mockMvc = MockMvcBuilders.standaloneSetup(
                        new CategoryOptionController(productCategoryService))
                .setControllerAdvice(new GlobalExceptionHandler())
                .addMappedInterceptors(new String[]{"/api/**"},
                        new CsrfInterceptor(new CsrfTokenManager(), objectMapper),
                        new AuthInterceptor(sysUserMapper, objectMapper))
                .build();
    }

    @Test
    void buyerCanReadEnabledCategories() throws Exception {
        when(productCategoryService.getEnabledCategories()).thenReturn(Arrays.asList(
                category(1L, "水果", 1, 1),
                category(4L, "禽蛋", 4, 1)));

        mockMvc.perform(get(URL).session(sessionWithUser(4L)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.message").value("启用分类查询成功"))
                .andExpect(jsonPath("$.data.length()").value(2))
                .andExpect(jsonPath("$.data[0].id").value(1))
                .andExpect(jsonPath("$.data[0].categoryName").value("水果"))
                .andExpect(jsonPath("$.data[1].status").value(1));

        verify(productCategoryService).getEnabledCategories();
    }

    @Test
    void farmerCanReadEnabledCategories() throws Exception {
        when(productCategoryService.getEnabledCategories()).thenReturn(Arrays.asList(
                category(1L, "水果", 1, 1)));

        mockMvc.perform(get(URL).session(sessionWithUser(2L)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data[0].categoryName").value("水果"));

        verify(productCategoryService).getEnabledCategories();
    }

    @Test
    void anonymousUserGetsJsonUnauthorized() throws Exception {
        mockMvc.perform(get(URL))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.code").value("UNAUTHENTICATED"));

        verifyNoInteractions(productCategoryService);
    }

    @Test
    void administratorDoesNotUseOrdinaryUserCategoryOptionEndpoint() throws Exception {
        mockMvc.perform(get(URL).session(sessionWithUser(1L)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.code").value("FORBIDDEN"));

        verifyNoInteractions(productCategoryService);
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

    private CategoryResponse category(Long id, String name, int sortOrder, int status) {
        return new CategoryResponse(id, name, "分类说明", sortOrder, status,
                LocalDateTime.of(2026, 12, 24, 9, 0),
                LocalDateTime.of(2026, 12, 24, 9, 30));
    }
}
