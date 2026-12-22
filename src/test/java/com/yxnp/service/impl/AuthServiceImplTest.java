package com.yxnp.service.impl;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

import com.yxnp.dto.LoginRequest;
import com.yxnp.entity.SysUser;
import com.yxnp.exception.AuthException;
import com.yxnp.mapper.SysUserMapper;
import com.yxnp.security.LoginUser;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

/**
 * AuthServiceImpl 单元测试。
 * 只使用 Mock Mapper 和本地 BCrypt，不连接任何数据库。
 */
class AuthServiceImplTest {

    private static final String USERNAME = "buyer01";

    private static final String RAW_PASSWORD = "Correct#123";

    private static String passwordHash;

    private SysUserMapper sysUserMapper;

    private AuthServiceImpl authService;

    @BeforeAll
    static void createHashOnce() {
        passwordHash = new BCryptPasswordEncoder().encode(RAW_PASSWORD);
    }

    @BeforeEach
    void setUp() {
        sysUserMapper = mock(SysUserMapper.class);
        authService = new AuthServiceImpl(sysUserMapper, new BCryptPasswordEncoder());
    }

    @Test
    void correctPasswordReturnsServerSideLoginUserWithRole() {
        when(sysUserMapper.selectByUsernameForLogin(USERNAME))
                .thenReturn(user(4L, USERNAME, 2, 1, passwordHash));

        LoginUser loginUser = authService.authenticate(request("  buyer01  ", RAW_PASSWORD));

        assertThat(loginUser.getUserId()).isEqualTo(4L);
        assertThat(loginUser.getUsername()).isEqualTo(USERNAME);
        assertThat(loginUser.getRealName()).isEqualTo("林海");
        assertThat(loginUser.getRole()).isEqualTo(2);
        assertThat(loginUser.getRoleName()).isEqualTo("采购商");
        assertThat(loginUser.getStatus()).isEqualTo(1);
        verify(sysUserMapper).selectByUsernameForLogin(USERNAME);
    }

    @Test
    void wrongPasswordThrowsInvalidCredentials() {
        when(sysUserMapper.selectByUsernameForLogin(USERNAME))
                .thenReturn(user(4L, USERNAME, 2, 1, passwordHash));

        AuthException exception = expectAuthException(
                () -> authService.authenticate(request(USERNAME, "Wrong#456")));

        assertThat(exception.getCode()).isEqualTo(AuthException.CODE_INVALID_CREDENTIALS);
        assertThat(exception.getMessage()).isEqualTo("用户名或密码错误");
    }

    @Test
    void unknownUsernameThrowsSameInvalidCredentials() {
        when(sysUserMapper.selectByUsernameForLogin("ghost")).thenReturn(null);

        AuthException exception = expectAuthException(
                () -> authService.authenticate(request("ghost", "Anything#123")));

        assertThat(exception.getCode()).isEqualTo(AuthException.CODE_INVALID_CREDENTIALS);
        assertThat(exception.getMessage()).isEqualTo("用户名或密码错误");
    }

    @Test
    void unknownUsernameStillExecutesDummyBcryptCheck() {
        PasswordEncoder mockEncoder = mock(PasswordEncoder.class);
        AuthServiceImpl serviceWithMockEncoder = new AuthServiceImpl(sysUserMapper, mockEncoder);
        when(sysUserMapper.selectByUsernameForLogin("ghost")).thenReturn(null);

        AuthException exception = expectAuthException(
                () -> serviceWithMockEncoder.authenticate(request("ghost", "Anything#123")));

        assertThat(exception.getCode()).isEqualTo(AuthException.CODE_INVALID_CREDENTIALS);
        verify(mockEncoder).matches(
                eq("Anything#123"),
                argThat(hash -> hash != null && hash.startsWith("$2a$10$") && hash.length() == 60));
        verifyNoMoreInteractions(mockEncoder);
    }

    @Test
    void correctPasswordButDisabledAccountThrowsAccountDisabled() {
        when(sysUserMapper.selectByUsernameForLogin(USERNAME))
                .thenReturn(user(4L, USERNAME, 2, 0, passwordHash));

        AuthException exception = expectAuthException(
                () -> authService.authenticate(request(USERNAME, RAW_PASSWORD)));

        assertThat(exception.getCode()).isEqualTo(AuthException.CODE_ACCOUNT_DISABLED);
        assertThat(exception.getMessage()).contains("禁用");
    }

    @Test
    void wrongPasswordOnDisabledAccountDoesNotRevealDisabledStatus() {
        when(sysUserMapper.selectByUsernameForLogin(USERNAME))
                .thenReturn(user(4L, USERNAME, 2, 0, passwordHash));

        AuthException exception = expectAuthException(
                () -> authService.authenticate(request(USERNAME, "Wrong#456")));

        assertThat(exception.getCode()).isEqualTo(AuthException.CODE_INVALID_CREDENTIALS);
    }

    @Test
    void blankInputThrowsInvalidRequestWithoutQueryingMapper() {
        AuthException exception = expectAuthException(
                () -> authService.authenticate(request("   ", RAW_PASSWORD)));

        assertThat(exception.getCode()).isEqualTo(AuthException.CODE_INVALID_REQUEST);
        verifyNoInteractions(sysUserMapper);
    }

    @Test
    void nullRequestThrowsInvalidRequest() {
        AuthException exception = expectAuthException(() -> authService.authenticate(null));

        assertThat(exception.getCode()).isEqualTo(AuthException.CODE_INVALID_REQUEST);
        verifyNoInteractions(sysUserMapper);
    }

    private static LoginRequest request(String username, String password) {
        return new LoginRequest(username, password);
    }

    private static SysUser user(long id, String username, int role, int status, String hash) {
        SysUser user = new SysUser();
        user.setId(id);
        user.setUsername(username);
        user.setPassword(hash);
        user.setRealName("林海");
        user.setRole(role);
        user.setStatus(status);
        return user;
    }

    private static AuthException expectAuthException(Runnable action) {
        try {
            action.run();
        } catch (AuthException exception) {
            return exception;
        }
        throw new AssertionError("Expected AuthException to be thrown");
    }
}
