package com.yxnp.service.impl;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.yxnp.dto.AdminUserPageResponse;
import com.yxnp.dto.AdminUserResponse;
import com.yxnp.dto.UpdateUserStatusRequest;
import com.yxnp.entity.SysUser;
import com.yxnp.exception.AdminUserBusinessException;
import com.yxnp.mapper.SysUserMapper;
import java.time.LocalDateTime;
import java.util.Arrays;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.function.Executable;
import org.springframework.http.HttpStatus;

/**
 * 管理员用户管理的纯单元测试，不加载 Spring，不连接数据库。
 */
class AdminUserServiceImplTest {

    private static final Long ADMIN_ID = 1L;
    private static final LocalDateTime CREATED = LocalDateTime.of(2026, 12, 23, 10, 0, 0);
    private static final LocalDateTime UPDATED = LocalDateTime.of(2026, 12, 23, 10, 1, 0);

    private SysUserMapper sysUserMapper;
    private AdminUserServiceImpl service;

    @BeforeEach
    void setUp() {
        sysUserMapper = mock(SysUserMapper.class);
        when(sysUserMapper.selectCurrentUserById(ADMIN_ID)).thenReturn(user(ADMIN_ID, 3, 1));
        service = new AdminUserServiceImpl(sysUserMapper);
    }

    @Test
    void listAppliesTrimmedFiltersAndMapsNonSensitiveFields() throws Exception {
        SysUser first = user(40L, 1, 1);
        first.setUsername("zhang01");
        first.setRealName("张农");
        first.setPhone("13800000001");
        first.setEmail("zhang@example.com");
        when(sysUserMapper.countAdminUsers("张", 1, 1)).thenReturn(12L);
        when(sysUserMapper.selectAdminUsers("张", 1, 1, 5L, 5))
                .thenReturn(Arrays.asList(first, user(41L, 1, 0)));

        AdminUserPageResponse response = service.getAdminUsers(
                ADMIN_ID, 2, 5, "  张  ", 1, 1);

        assertThat(response.getTotal()).isEqualTo(12L);
        assertThat(response.getPage()).isEqualTo(2);
        assertThat(response.getPageSize()).isEqualTo(5);
        assertThat(response.getTotalPages()).isEqualTo(3L);
        assertThat(response.getRecords()).hasSize(2);
        AdminUserResponse record = response.getRecords().get(0);
        assertThat(record.getUserId()).isEqualTo(40L);
        assertThat(record.getUsername()).isEqualTo("zhang01");
        assertThat(record.getRealName()).isEqualTo("张农");
        assertThat(record.getRole()).isEqualTo(1);
        assertThat(record.getRoleName()).isEqualTo("农户");
        assertThat(record.getPhone()).isEqualTo("13800000001");
        assertThat(record.getEmail()).isEqualTo("zhang@example.com");
        assertThat(record.getStatus()).isEqualTo(1);
        assertThat(record.getCreateTime()).isEqualTo(CREATED);
        assertThat(record.getUpdateTime()).isEqualTo(UPDATED);
        assertThat(response.getRecords().get(1).getRoleName()).isEqualTo("农户");

        String json = new ObjectMapper().findAndRegisterModules().writeValueAsString(response);
        assertThat(json).contains("\"userId\":40").doesNotContain("password");
        verify(sysUserMapper).countAdminUsers("张", 1, 1);
        verify(sysUserMapper).selectAdminUsers("张", 1, 1, 5L, 5);
    }

    @Test
    void listReturnsEmptyPageWithoutQueryingRecordsWhenNoMatch() {
        when(sysUserMapper.countAdminUsers(null, null, null)).thenReturn(0L);

        AdminUserPageResponse response = service.getAdminUsers(
                ADMIN_ID, 1, 10, null, null, null);

        assertThat(response.getRecords()).isEmpty();
        assertThat(response.getTotal()).isZero();
        assertThat(response.getTotalPages()).isZero();
        verify(sysUserMapper, never()).selectAdminUsers(
                any(), any(), any(), anyLong(), anyInt());
    }

    @Test
    void listSkipsRecordQueryWhenRequestedOffsetIsBeyondTotal() {
        when(sysUserMapper.countAdminUsers(null, null, null)).thenReturn(10L);

        AdminUserPageResponse response = service.getAdminUsers(
                ADMIN_ID, 3, 5, "   ", null, null);

        assertThat(response.getRecords()).isEmpty();
        assertThat(response.getTotal()).isEqualTo(10L);
        assertThat(response.getPage()).isEqualTo(3);
        assertThat(response.getTotalPages()).isEqualTo(2L);
        verify(sysUserMapper, never()).selectAdminUsers(
                any(), any(), any(), anyLong(), anyInt());
    }

    @Test
    void listRejectsIllegalPagingRoleStatusAndKeyword() {
        assertInvalid(() -> service.getAdminUsers(ADMIN_ID, 0, 10, null, null, null));
        assertInvalid(() -> service.getAdminUsers(ADMIN_ID, 1, 0, null, null, null));
        assertInvalid(() -> service.getAdminUsers(ADMIN_ID, 1, 51, null, null, null));
        assertInvalid(() -> service.getAdminUsers(ADMIN_ID, 1, 10, null, 0, null));
        assertInvalid(() -> service.getAdminUsers(ADMIN_ID, 1, 10, null, 4, null));
        assertInvalid(() -> service.getAdminUsers(ADMIN_ID, 1, 10, null, null, -1));
        assertInvalid(() -> service.getAdminUsers(ADMIN_ID, 1, 10, null, null, 2));
        assertInvalid(() -> service.getAdminUsers(ADMIN_ID, 1, 10,
                "123456789012345678901234567890123456789012345678901", null, null));
        verify(sysUserMapper, never()).countAdminUsers(any(), any(), any());
    }

    @Test
    void detailReturnsExistingUserAndReportsMissingAndInvalidId() {
        SysUser buyer = user(60L, 2, 1);
        buyer.setUsername("buyer-x");
        when(sysUserMapper.selectCurrentUserById(60L)).thenReturn(buyer);

        AdminUserResponse detail = service.getUserDetail(ADMIN_ID, 60L);

        assertThat(detail.getUserId()).isEqualTo(60L);
        assertThat(detail.getRoleName()).isEqualTo("采购商");
        assertThat(detail.getUsername()).isEqualTo("buyer-x");
        verify(sysUserMapper).selectCurrentUserById(60L);

        AdminUserBusinessException missing = assertBusinessError(
                () -> service.getUserDetail(ADMIN_ID, 61L));
        assertThat(missing.getStatus()).isEqualTo(HttpStatus.NOT_FOUND);
        assertThat(missing.getCode()).isEqualTo(AdminUserBusinessException.CODE_USER_NOT_FOUND);
        assertInvalid(() -> service.getUserDetail(ADMIN_ID, 0L));
        assertInvalid(() -> service.getUserDetail(ADMIN_ID, null));
    }

    @Test
    void everyServiceOperationRequiresAnActiveAdministrator() {
        when(sysUserMapper.selectCurrentUserById(100L)).thenReturn(null);
        when(sysUserMapper.selectCurrentUserById(101L)).thenReturn(user(101L, 1, 1));
        when(sysUserMapper.selectCurrentUserById(102L)).thenReturn(user(102L, 3, 0));

        AdminUserBusinessException anonymous = assertBusinessError(
                () -> service.getAdminUsers(null, 1, 10, null, null, null));
        assertThat(anonymous.getStatus()).isEqualTo(HttpStatus.UNAUTHORIZED);
        assertThat(anonymous.getCode()).isEqualTo("UNAUTHENTICATED");

        AdminUserBusinessException missing = assertBusinessError(
                () -> service.getUserDetail(100L, 60L));
        assertThat(missing.getStatus()).isEqualTo(HttpStatus.UNAUTHORIZED);

        AdminUserBusinessException farmer = assertBusinessError(
                () -> service.getUserDetail(101L, 60L));
        assertThat(farmer.getStatus()).isEqualTo(HttpStatus.FORBIDDEN);
        assertThat(farmer.getCode()).isEqualTo("FORBIDDEN_ROLE");

        AdminUserBusinessException disabled = assertBusinessError(
                () -> service.updateUserStatus(102L, 60L, new UpdateUserStatusRequest(0)));
        assertThat(disabled.getStatus()).isEqualTo(HttpStatus.FORBIDDEN);
        assertThat(disabled.getCode()).isEqualTo("ACCOUNT_DISABLED");
        verify(sysUserMapper, never()).updateRegularUserStatus(anyLong(), anyInt());
    }

    @Test
    void updateRejectsSelfForBothStatuses() {
        for (int status : new int[]{0, 1}) {
            AdminUserBusinessException exception = assertBusinessError(
                    () -> service.updateUserStatus(
                            ADMIN_ID, ADMIN_ID, new UpdateUserStatusRequest(status)));
            assertThat(exception.getStatus()).isEqualTo(HttpStatus.CONFLICT);
            assertThat(exception.getCode()).isEqualTo("CANNOT_DISABLE_SELF");
        }
        verify(sysUserMapper, never()).updateRegularUserStatus(anyLong(), anyInt());
    }

    @Test
    void updateRejectsOtherAdministratorsAndNonRegularRoles() {
        when(sysUserMapper.selectCurrentUserById(30L)).thenReturn(user(30L, 3, 1));
        when(sysUserMapper.selectCurrentUserById(31L)).thenReturn(user(31L, 9, 1));

        AdminUserBusinessException otherAdmin = assertBusinessError(
                () -> service.updateUserStatus(ADMIN_ID, 30L, new UpdateUserStatusRequest(0)));
        assertThat(otherAdmin.getStatus()).isEqualTo(HttpStatus.CONFLICT);
        assertThat(otherAdmin.getCode()).isEqualTo("CANNOT_MANAGE_ADMIN");

        AdminUserBusinessException invalidRole = assertBusinessError(
                () -> service.updateUserStatus(ADMIN_ID, 31L, new UpdateUserStatusRequest(1)));
        assertThat(invalidRole.getStatus()).isEqualTo(HttpStatus.CONFLICT);
        assertThat(invalidRole.getCode()).isEqualTo("CANNOT_MANAGE_ADMIN");
        verify(sysUserMapper, never()).updateRegularUserStatus(anyLong(), anyInt());
    }

    @Test
    void updateValidatesBodyStatusAndTargetId() {
        assertInvalid(() -> service.updateUserStatus(ADMIN_ID, 10L, null));
        assertInvalid(() -> service.updateUserStatus(
                ADMIN_ID, 10L, new UpdateUserStatusRequest()));
        assertInvalid(() -> service.updateUserStatus(
                ADMIN_ID, 10L, new UpdateUserStatusRequest(2)));
        assertInvalid(() -> service.updateUserStatus(
                ADMIN_ID, 10L, new UpdateUserStatusRequest(-1)));
        assertInvalid(() -> service.updateUserStatus(
                ADMIN_ID, 0L, new UpdateUserStatusRequest(0)));
        verify(sysUserMapper, never()).updateRegularUserStatus(anyLong(), anyInt());
    }

    @Test
    void updateReportsMissingTargetAndAllowsSameStatus() {
        AdminUserBusinessException missing = assertBusinessError(
                () -> service.updateUserStatus(ADMIN_ID, 999L, new UpdateUserStatusRequest(0)));
        assertThat(missing.getStatus()).isEqualTo(HttpStatus.NOT_FOUND);
        assertThat(missing.getCode()).isEqualTo("USER_NOT_FOUND");

        SysUser alreadyDisabled = user(50L, 1, 0);
        when(sysUserMapper.selectCurrentUserById(50L)).thenReturn(alreadyDisabled);
        AdminUserResponse response = service.updateUserStatus(
                ADMIN_ID, 50L, new UpdateUserStatusRequest(0));
        assertThat(response.getStatus()).isZero();
        verify(sysUserMapper).updateRegularUserStatus(50L, 0);
    }

    @Test
    void updateAppliesStatusThenReloadsAndReturnsLatestUser() {
        SysUser before = user(60L, 2, 1);
        before.setUsername("buyer-x");
        SysUser after = user(60L, 2, 0);
        after.setUsername("buyer-x");
        after.setUpdateTime(UPDATED);
        when(sysUserMapper.selectCurrentUserById(60L)).thenReturn(before, after);

        AdminUserResponse response = service.updateUserStatus(
                ADMIN_ID, 60L, new UpdateUserStatusRequest(0));

        assertThat(response.getUserId()).isEqualTo(60L);
        assertThat(response.getStatus()).isZero();
        assertThat(response.getRole()).isEqualTo(2);
        assertThat(response.getRoleName()).isEqualTo("采购商");
        assertThat(response.getUpdateTime()).isEqualTo(UPDATED);
        verify(sysUserMapper).updateRegularUserStatus(60L, 0);
        verify(sysUserMapper, org.mockito.Mockito.times(2)).selectCurrentUserById(60L);
    }

    @Test
    void updateThrowsIfReloadedStatusDoesNotMatchTarget() {
        SysUser unchanged = user(60L, 2, 1);
        when(sysUserMapper.selectCurrentUserById(60L)).thenReturn(unchanged, unchanged);

        IllegalStateException exception = assertThrows(IllegalStateException.class,
                () -> service.updateUserStatus(
                        ADMIN_ID, 60L, new UpdateUserStatusRequest(0)));

        assertThat(exception).hasMessage("用户状态更新失败");
        verify(sysUserMapper).updateRegularUserStatus(60L, 0);
    }

    private AdminUserBusinessException assertBusinessError(Executable executable) {
        return assertThrows(AdminUserBusinessException.class, executable);
    }

    private void assertInvalid(Executable executable) {
        AdminUserBusinessException exception = assertBusinessError(executable);
        assertThat(exception.getStatus()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(exception.getCode()).isEqualTo("INVALID_REQUEST");
    }

    private SysUser user(Long id, int role, int status) {
        SysUser user = new SysUser();
        user.setId(id);
        user.setUsername("user" + id);
        user.setPassword("$2a$10$storedPasswordHashForTestOnly");
        user.setRealName("测试用户" + id);
        user.setRole(role);
        user.setPhone("1380000" + id);
        user.setEmail("user" + id + "@example.com");
        user.setAvatar("/avatar/" + id + ".png");
        user.setStatus(status);
        user.setCreateTime(CREATED);
        user.setUpdateTime(UPDATED);
        return user;
    }
}
