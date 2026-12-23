package com.yxnp.service.impl;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.spy;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

import com.yxnp.dto.ChangePasswordRequest;
import com.yxnp.exception.AuthException;
import com.yxnp.mapper.SysUserMapper;
import java.lang.reflect.Field;
import java.util.Arrays;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

/**
 * 当前登录用户修改密码的 Service 单元测试。
 * 使用 Mockito mock Mapper 和真实本地 BCrypt，不连接数据库、不加载 Spring。
 */
class AuthServiceChangePasswordTest {

    private static final String OLD_PASSWORD = "OldPass#2026";
    private static final String NEW_PASSWORD = "NewPass#2026";

    private SysUserMapper sysUserMapper;

    private PasswordEncoder passwordEncoder;

    private AuthServiceImpl authService;

    private String oldHash;

    @BeforeEach
    void setUp() {
        sysUserMapper = mock(SysUserMapper.class);
        passwordEncoder = spy(new BCryptPasswordEncoder());
        authService = new AuthServiceImpl(sysUserMapper, passwordEncoder);
        oldHash = new BCryptPasswordEncoder().encode(OLD_PASSWORD);
        when(sysUserMapper.selectPasswordHashById(4L)).thenReturn(oldHash);
        when(sysUserMapper.updatePasswordById(anyLong(), anyString())).thenReturn(1);
    }

    @Test
    void changesPasswordWithBcryptAndOnlyUpdatesCurrentUserPassword() {
        authService.changePassword(4L, request(OLD_PASSWORD, NEW_PASSWORD, NEW_PASSWORD));

        ArgumentCaptor<String> encodedCaptor = ArgumentCaptor.forClass(String.class);
        verify(passwordEncoder).encode(NEW_PASSWORD);
        verify(sysUserMapper).selectPasswordHashById(4L);
        verify(sysUserMapper).updatePasswordById(eq(4L), encodedCaptor.capture());
        verifyNoMoreInteractions(sysUserMapper);
        verify(passwordEncoder).matches(OLD_PASSWORD, oldHash);

        String savedHash = encodedCaptor.getValue();
        assertThat(savedHash).isNotEqualTo(NEW_PASSWORD).isNotEqualTo(oldHash)
                .startsWith("$2a$10$").hasSize(60);
        assertThat(passwordEncoder.matches(NEW_PASSWORD, savedHash)).isTrue();
        assertThat(passwordEncoder.matches(OLD_PASSWORD, savedHash)).isFalse();
    }

    @Test
    void rejectsWrongOldPasswordWithoutHashingOrUpdating() {
        AuthException exception = expectAuthException(
                () -> authService.changePassword(4L,
                        request("WrongPass#2026", NEW_PASSWORD, NEW_PASSWORD)));

        assertThat(exception.getCode()).isEqualTo("INVALID_OLD_PASSWORD");
        assertThat(exception.getCode()).isEqualTo(AuthException.CODE_INVALID_OLD_PASSWORD);
        assertThat(exception.getMessage()).isEqualTo("旧密码错误");
        verify(passwordEncoder).matches("WrongPass#2026", oldHash);
        verify(passwordEncoder, never()).encode(anyString());
        verify(sysUserMapper).selectPasswordHashById(4L);
        verify(sysUserMapper, never()).updatePasswordById(anyLong(), anyString());
        verifyNoMoreInteractions(sysUserMapper);
    }

    @Test
    void rejectsBlankOldPasswordBeforeDatabaseAccess() {
        AuthException nullException = expectAuthException(
                () -> authService.changePassword(4L, request(null, NEW_PASSWORD, NEW_PASSWORD)));
        AuthException emptyException = expectAuthException(
                () -> authService.changePassword(4L, request("", NEW_PASSWORD, NEW_PASSWORD)));

        assertThat(nullException.getCode()).isEqualTo(AuthException.CODE_INVALID_REQUEST);
        assertThat(emptyException.getMessage()).contains("旧密码");
        verifyNoInteractions(sysUserMapper, passwordEncoder);
    }

    @Test
    void rejectsNullOrEmptyNewPasswordBeforeDatabaseAccess() {
        String[] invalidPasswords = new String[]{null, ""};
        for (String password : invalidPasswords) {
            AuthException exception = expectAuthException(
                    () -> authService.changePassword(4L,
                            request(OLD_PASSWORD, password, password)));
            assertThat(exception.getCode()).isEqualTo(AuthException.CODE_INVALID_REQUEST);
            assertThat(exception.getMessage()).contains("新密码");
        }
        verifyNoInteractions(sysUserMapper, passwordEncoder);
    }

    @Test
    void rejectsNewPasswordOutsideRegistrationLengthRuleBeforeDatabaseAccess() {
        String[] invalidPasswords = new String[]{repeat('p', 7), repeat('p', 51)};
        for (String password : invalidPasswords) {
            AuthException exception = expectAuthException(
                    () -> authService.changePassword(4L,
                            request(OLD_PASSWORD, password, password)));
            assertThat(exception.getCode()).isEqualTo(AuthException.CODE_INVALID_REQUEST);
            assertThat(exception.getMessage()).contains("8 至 50");
        }
        verifyNoInteractions(sysUserMapper, passwordEncoder);
    }

    @Test
    void acceptsMinimumAndMaximumNewPasswordLengths() {
        for (int length : new int[]{8, 50}) {
            String password = repeat('p', length);
            authService.changePassword(4L, request(OLD_PASSWORD, password, password));
        }

        ArgumentCaptor<String> encodedCaptor = ArgumentCaptor.forClass(String.class);
        verify(passwordEncoder, times(2)).encode(encodedCaptor.capture());
        assertThat(encodedCaptor.getAllValues()).containsExactly(
                repeat('p', 8), repeat('p', 50));

        ArgumentCaptor<String> storedHashCaptor = ArgumentCaptor.forClass(String.class);
        verify(sysUserMapper, times(2)).updatePasswordById(eq(4L), storedHashCaptor.capture());
        assertThat(passwordEncoder.matches(repeat('p', 8),
                storedHashCaptor.getAllValues().get(0))).isTrue();
        assertThat(passwordEncoder.matches(repeat('p', 50),
                storedHashCaptor.getAllValues().get(1))).isTrue();
    }

    @Test
    void rejectsMismatchedConfirmPasswordBeforeDatabaseAccess() {
        AuthException exception = expectAuthException(
                () -> authService.changePassword(4L,
                        request(OLD_PASSWORD, NEW_PASSWORD, "NewPass#2027")));

        assertThat(exception.getCode()).isEqualTo(AuthException.CODE_INVALID_REQUEST);
        assertThat(exception.getMessage()).contains("不一致");
        verifyNoInteractions(sysUserMapper, passwordEncoder);
    }

    @Test
    void rejectsNullConfirmPasswordBeforeDatabaseAccess() {
        AuthException exception = expectAuthException(
                () -> authService.changePassword(4L,
                        request(OLD_PASSWORD, NEW_PASSWORD, null)));

        assertThat(exception.getCode()).isEqualTo(AuthException.CODE_INVALID_REQUEST);
        assertThat(exception.getMessage()).contains("不一致");
        verifyNoInteractions(sysUserMapper, passwordEncoder);
    }

    @Test
    void doesNotTrimNewPasswordAndKeepsSpacesAsMeaningfulCharacters() {
        String paddedPassword = "  New Pass#2026  ";
        authService.changePassword(4L,
                request(OLD_PASSWORD, paddedPassword, paddedPassword));

        ArgumentCaptor<String> encodedCaptor = ArgumentCaptor.forClass(String.class);
        verify(passwordEncoder).encode(paddedPassword);
        verify(sysUserMapper).updatePasswordById(eq(4L), encodedCaptor.capture());
        String savedHash = encodedCaptor.getValue();
        assertThat(passwordEncoder.matches(paddedPassword, savedHash)).isTrue();
        assertThat(passwordEncoder.matches(paddedPassword.trim(), savedHash)).isFalse();
    }

    @Test
    void looksUpAndUpdatesOnlyThePassedCurrentUserId() {
        String hashOfOtherUser = new BCryptPasswordEncoder().encode("OtherPass#2026");
        when(sysUserMapper.selectPasswordHashById(99L)).thenReturn(hashOfOtherUser);

        authService.changePassword(99L, request("OtherPass#2026", NEW_PASSWORD, NEW_PASSWORD));

        verify(sysUserMapper).selectPasswordHashById(99L);
        verify(sysUserMapper).updatePasswordById(eq(99L), anyString());
        verify(sysUserMapper, never()).selectPasswordHashById(4L);
        verify(sysUserMapper, never()).updatePasswordById(eq(4L), anyString());
        verifyNoMoreInteractions(sysUserMapper);
    }

    @Test
    void requestDtoHasOnlyTheThreeAllowedPasswordFields() {
        String[] fieldNames = Arrays.stream(ChangePasswordRequest.class.getDeclaredFields())
                .map(Field::getName).toArray(String[]::new);

        assertThat(fieldNames).containsExactlyInAnyOrder(
                "oldPassword", "newPassword", "confirmPassword");
        assertThat(fieldNames).doesNotContain(
                "userId", "id", "username", "password", "role", "status", "avatar");
    }

    @Test
    void rejectsNullCurrentUserIdOrNullRequestBeforeDatabaseAccess() {
        AuthException nullId = expectAuthException(
                () -> authService.changePassword(null, request(
                        OLD_PASSWORD, NEW_PASSWORD, NEW_PASSWORD)));
        AuthException nullRequest = expectAuthException(
                () -> authService.changePassword(4L, null));

        assertThat(nullId.getCode()).isEqualTo(AuthException.CODE_INVALID_REQUEST);
        assertThat(nullRequest.getCode()).isEqualTo(AuthException.CODE_INVALID_REQUEST);
        verifyNoInteractions(sysUserMapper, passwordEncoder);
    }

    @Test
    void rejectsMissingStoredHashAsWrongOldPasswordWithoutUpdating() {
        when(sysUserMapper.selectPasswordHashById(4L)).thenReturn(null);

        AuthException exception = expectAuthException(
                () -> authService.changePassword(4L,
                        request(OLD_PASSWORD, NEW_PASSWORD, NEW_PASSWORD)));

        assertThat(exception.getCode()).isEqualTo(AuthException.CODE_INVALID_OLD_PASSWORD);
        verify(passwordEncoder, never()).matches(anyString(), anyString());
        verify(passwordEncoder, never()).encode(anyString());
        verify(sysUserMapper, never()).updatePasswordById(anyLong(), anyString());
    }

    @Test
    void throwsWhenPasswordUpdateAffectsNoRowAndDoesNotReportSuccess() {
        when(sysUserMapper.updatePasswordById(eq(4L), anyString())).thenReturn(0);

        Throwable throwable = catchThrowable(
                () -> authService.changePassword(4L,
                        request(OLD_PASSWORD, NEW_PASSWORD, NEW_PASSWORD)));

        assertThat(throwable).isInstanceOf(IllegalStateException.class)
                .hasMessage("密码更新影响行数异常");
        verify(sysUserMapper).updatePasswordById(eq(4L), anyString());
    }

    private ChangePasswordRequest request(
            String oldPassword, String newPassword, String confirmPassword) {
        return new ChangePasswordRequest(oldPassword, newPassword, confirmPassword);
    }

    private AuthException expectAuthException(ThrowingCallable callable) {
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
