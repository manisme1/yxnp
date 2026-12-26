package com.yxnp.service.impl;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.yxnp.dto.UpdateProfileRequest;
import com.yxnp.entity.SysUser;
import com.yxnp.exception.AuthException;
import com.yxnp.mapper.SysUserMapper;
import com.yxnp.security.LoginUser;
import java.util.Arrays;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

/**
 * 当前登录用户修改个人资料的 Service 单元测试。
 * 使用 Mockito mock Mapper，不连接数据库，不加载 Spring。
 */
class AuthServiceProfileTest {

    private SysUserMapper sysUserMapper;

    private AuthServiceImpl authService;

    @BeforeEach
    void setUp() {
        sysUserMapper = mock(SysUserMapper.class);
        authService = new AuthServiceImpl(sysUserMapper, new BCryptPasswordEncoder());
    }

    @Test
    void updatesAllowedFieldsTrimsValuesAndReturnsLatestUser() {
        when(sysUserMapper.selectCurrentUserById(4L))
                .thenReturn(user(4L, "buyer01", "李小林", 2, 1,
                        "13900001111", "new@example.com"));

        UpdateProfileRequest request = new UpdateProfileRequest(
                "  李小林  ", "  13900001111  ", "  new@example.com  ");
        LoginUser result = authService.updateProfile(4L, request);

        InOrder order = inOrder(sysUserMapper);
        order.verify(sysUserMapper).updateProfileById(
                4L, "李小林", "13900001111", "new@example.com");
        order.verify(sysUserMapper).selectCurrentUserById(4L);
        verify(sysUserMapper, never()).insertSysUser(any(SysUser.class));
        verify(sysUserMapper, never()).selectByUsernameForLogin(anyString());

        assertThat(result.getUserId()).isEqualTo(4L);
        assertThat(result.getRealName()).isEqualTo("李小林");
        assertThat(result.getPhone()).isEqualTo("13900001111");
        assertThat(result.getEmail()).isEqualTo("new@example.com");
    }

    @Test
    void rejectsBlankOrOverlongRealNameBeforeDatabaseAccess() {
        String[] invalidNames = new String[]{null, "", "   ", repeat('名', 51)};
        for (String realName : invalidNames) {
            UpdateProfileRequest request = new UpdateProfileRequest(
                    realName, "13800000000", "new@example.com");
            AuthException exception = expectInvalid(
                    () -> authService.updateProfile(4L, request));
            assertThat(exception.getMessage()).contains("真实姓名");
        }
        verifyNoInteractions(sysUserMapper);
    }

    @Test
    void rejectsInvalidPhoneOrOverlongEmailBeforeDatabaseAccess() {
        String[] invalidPhones = new String[]{
                "1380000000", "138000000000", "12800000000", "1380000000a",
                "138 0000 0000", "+8613800000000", repeat('1', 21)
        };
        for (String invalidPhone : invalidPhones) {
            AuthException phoneException = expectInvalid(
                    () -> authService.updateProfile(4L,
                            new UpdateProfileRequest("张三", invalidPhone, null)));
            assertThat(phoneException.getMessage()).contains("手机号格式不正确");
        }

        AuthException emailException = expectInvalid(
                () -> authService.updateProfile(4L,
                        new UpdateProfileRequest("张三", null, repeat('a', 101))));
        assertThat(emailException.getMessage()).contains("电子邮箱");

        verifyNoInteractions(sysUserMapper);
    }

    @Test
    void missingNullOrBlankPhoneIsWrittenAsNull() {
        when(sysUserMapper.selectCurrentUserById(4L)).thenReturn(
                user(4L, "buyer01", "张三", 2, 1, null, "keep@example.com"));

        UpdateProfileRequest omitted = new UpdateProfileRequest();
        omitted.setRealName("张三");
        omitted.setEmail("keep@example.com");
        UpdateProfileRequest explicitNull = new UpdateProfileRequest(
                "张三", null, "keep@example.com");
        UpdateProfileRequest empty = new UpdateProfileRequest(
                "张三", "", "keep@example.com");
        UpdateProfileRequest whitespace = new UpdateProfileRequest(
                "张三", "   ", "keep@example.com");

        authService.updateProfile(4L, omitted);
        authService.updateProfile(4L, explicitNull);
        authService.updateProfile(4L, empty);
        authService.updateProfile(4L, whitespace);

        ArgumentCaptor<String> phoneCaptor = ArgumentCaptor.forClass(String.class);
        verify(sysUserMapper, times(4)).updateProfileById(
                eq(4L), eq("张三"), phoneCaptor.capture(), eq("keep@example.com"));
        assertThat(phoneCaptor.getAllValues()).hasSize(4).containsOnlyNulls();
    }

    @Test
    void missingNullOrBlankEmailIsWrittenAsNull() {
        when(sysUserMapper.selectCurrentUserById(4L)).thenReturn(
                user(4L, "buyer01", "张三", 2, 1, "13800000000", null));

        UpdateProfileRequest omitted = new UpdateProfileRequest();
        omitted.setRealName("张三");
        omitted.setPhone("13800000000");
        UpdateProfileRequest explicitNull = new UpdateProfileRequest(
                "张三", "13800000000", null);
        UpdateProfileRequest empty = new UpdateProfileRequest(
                "张三", "13800000000", "");
        UpdateProfileRequest whitespace = new UpdateProfileRequest(
                "张三", "13800000000", "   ");

        authService.updateProfile(4L, omitted);
        authService.updateProfile(4L, explicitNull);
        authService.updateProfile(4L, empty);
        authService.updateProfile(4L, whitespace);

        ArgumentCaptor<String> emailCaptor = ArgumentCaptor.forClass(String.class);
        verify(sysUserMapper, times(4)).updateProfileById(
                eq(4L), eq("张三"), eq("13800000000"), emailCaptor.capture());
        assertThat(emailCaptor.getAllValues()).hasSize(4).containsOnlyNulls();
    }

    @Test
    void updatesThePassedCurrentUserIdRatherThanAnyClientSuppliedIdentity() {
        when(sysUserMapper.selectCurrentUserById(99L)).thenReturn(
                user(99L, "farmer99", "最新姓名", 1, 1, null, null));

        LoginUser result = authService.updateProfile(
                99L, new UpdateProfileRequest("最新姓名", null, null));

        verify(sysUserMapper).updateProfileById(99L, "最新姓名", null, null);
        verify(sysUserMapper).selectCurrentUserById(99L);
        verify(sysUserMapper, never()).selectCurrentUserById(4L);
        assertThat(result.getUserId()).isEqualTo(99L);
        assertThat(result.getRealName()).isEqualTo("最新姓名");
    }

    @Test
    void acceptsTrimmedValidPhoneAndOtherFieldsAtTheirMaximumLengths() {
        String realName = repeat('名', 50);
        String phone = "19912345678";
        String email = repeat('a', 88) + "@example.com";
        when(sysUserMapper.selectCurrentUserById(4L)).thenReturn(
                user(4L, "buyer01", realName, 2, 1, phone, email));

        LoginUser result = authService.updateProfile(
                4L, new UpdateProfileRequest(
                        "  " + realName + "  ", " " + phone + " ", " " + email + " "));

        verify(sysUserMapper).updateProfileById(4L, realName, phone, email);
        assertThat(result.getRealName()).isEqualTo(realName);
        assertThat(result.getPhone()).isEqualTo(phone);
        assertThat(result.getEmail()).isEqualTo(email);
    }

    @Test
    void rejectsNullCurrentUserIdOrNullRequest() {
        AuthException nullId = expectInvalid(
                () -> authService.updateProfile(null, new UpdateProfileRequest("张三", null, null)));
        assertThat(nullId.getCode()).isEqualTo(AuthException.CODE_INVALID_REQUEST);

        AuthException nullRequest = expectInvalid(() -> authService.updateProfile(4L, null));
        assertThat(nullRequest.getCode()).isEqualTo(AuthException.CODE_INVALID_REQUEST);
        verifyNoInteractions(sysUserMapper);
    }

    @Test
    void reportsMissingCurrentUserAfterUpdateWithoutReturningFabricatedIdentity() {
        when(sysUserMapper.selectCurrentUserById(4L)).thenReturn(null);

        AuthException exception = expectInvalid(
                () -> authService.updateProfile(4L, new UpdateProfileRequest("张三", null, null)));

        assertThat(exception.getMessage()).contains("当前用户不存在");
        verify(sysUserMapper).updateProfileById(4L, "张三", null, null);
    }

    private SysUser user(Long id, String username, String realName, int role, int status,
                         String phone, String email) {
        SysUser user = new SysUser();
        user.setId(id);
        user.setUsername(username);
        user.setRealName(realName);
        user.setRole(role);
        user.setStatus(status);
        user.setPhone(phone);
        user.setEmail(email);
        return user;
    }

    private AuthException expectInvalid(ThrowingCallable callable) {
        Throwable throwable = catchThrowable(callable);
        assertThat(throwable).isInstanceOf(AuthException.class);
        return (AuthException) throwable;
    }

    private static String repeat(char value, int count) {
        char[] chars = new char[count];
        Arrays.fill(chars, value);
        return new String(chars);
    }
}
