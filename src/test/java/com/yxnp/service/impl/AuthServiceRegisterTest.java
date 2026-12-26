package com.yxnp.service.impl;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.spy;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.yxnp.dto.RegisterRequest;
import com.yxnp.entity.SysUser;
import com.yxnp.exception.AuthException;
import com.yxnp.mapper.SysUserMapper;
import com.yxnp.security.LoginUser;
import java.lang.reflect.Field;
import java.util.Arrays;
import java.util.concurrent.atomic.AtomicLong;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

/**
 * 用户注册 Service 的单元测试。
 * 使用 Mockito mock 数据访问与真实本地 BCrypt，不连接数据库。
 */
class AuthServiceRegisterTest {

    private static final String VALID_PASSWORD = "SafePass#2026";

    private SysUserMapper sysUserMapper;

    private PasswordEncoder passwordEncoder;

    private AuthServiceImpl authService;

    @BeforeEach
    void setUp() {
        sysUserMapper = mock(SysUserMapper.class);
        passwordEncoder = spy(new BCryptPasswordEncoder());
        authService = new AuthServiceImpl(sysUserMapper, passwordEncoder);
    }

    @Test
    void validFarmerRegistrationTrimsFieldsHashesPasswordAndReturnsSafeProfile() {
        when(sysUserMapper.selectByUsernameForLogin("new_farmer")).thenReturn(null);
        doAnswer(invocation -> {
            SysUser inserting = invocation.getArgument(0);
            inserting.setId(30001L);
            return 1;
        }).when(sysUserMapper).insertSysUser(any(SysUser.class));

        RegisterRequest request = new RegisterRequest(
                "  new_farmer  ", VALID_PASSWORD, "  张三  ", 1,
                "  13800000000  ", "  new_farmer@example.com  ");
        LoginUser result = authService.register(request);

        ArgumentCaptor<SysUser> captor = ArgumentCaptor.forClass(SysUser.class);
        verify(sysUserMapper).insertSysUser(captor.capture());
        verify(sysUserMapper).selectByUsernameForLogin("new_farmer");

        SysUser saved = captor.getValue();
        assertThat(saved.getId()).isEqualTo(30001L);
        assertThat(saved.getUsername()).isEqualTo("new_farmer");
        assertThat(saved.getRealName()).isEqualTo("张三");
        assertThat(saved.getRole()).isEqualTo(1);
        assertThat(saved.getPhone()).isEqualTo("13800000000");
        assertThat(saved.getEmail()).isEqualTo("new_farmer@example.com");
        assertThat(saved.getStatus()).isEqualTo(1);
        assertThat(saved.getPassword()).isNotEqualTo(VALID_PASSWORD)
                .startsWith("$2a$10$").hasSize(60);
        assertThat(passwordEncoder.matches(VALID_PASSWORD, saved.getPassword())).isTrue();
        assertThat(passwordEncoder.matches("WrongPassword#1", saved.getPassword())).isFalse();

        assertThat(result.getUserId()).isEqualTo(30001L);
        assertThat(result.getUsername()).isEqualTo("new_farmer");
        assertThat(result.getRealName()).isEqualTo("张三");
        assertThat(result.getRole()).isEqualTo(1);
        assertThat(result.getRoleName()).isEqualTo("农户");
        assertThat(result.getStatus()).isEqualTo(1);
    }

    @Test
    void validBuyerRegistrationAllowsMissingOptionalFieldsAndDoesNotTrimPassword() {
        String paddedPassword = "  KeepSpaces#2026  ";
        when(sysUserMapper.selectByUsernameForLogin("new_buyer")).thenReturn(null);
        doAnswer(invocation -> {
            SysUser inserting = invocation.getArgument(0);
            inserting.setId(30002L);
            return 1;
        }).when(sysUserMapper).insertSysUser(any(SysUser.class));

        RegisterRequest request = new RegisterRequest(
                "new_buyer", paddedPassword, " 李四 ", 2, null, "   ");
        LoginUser result = authService.register(request);

        ArgumentCaptor<SysUser> captor = ArgumentCaptor.forClass(SysUser.class);
        verify(sysUserMapper).insertSysUser(captor.capture());
        SysUser saved = captor.getValue();
        assertThat(saved.getRole()).isEqualTo(2);
        assertThat(saved.getPhone()).isNull();
        assertThat(saved.getEmail()).isNull();
        assertThat(saved.getStatus()).isEqualTo(1);
        assertThat(saved.getPassword()).isNotEqualTo(paddedPassword);
        assertThat(passwordEncoder.matches(paddedPassword, saved.getPassword())).isTrue();
        assertThat(passwordEncoder.matches(paddedPassword.trim(), saved.getPassword())).isFalse();
        assertThat(result.getRoleName()).isEqualTo("采购商");
    }

    @Test
    void acceptsMinimumAndMaximumPasswordLengths() {
        when(sysUserMapper.selectByUsernameForLogin(anyString())).thenReturn(null);
        AtomicLong nextId = new AtomicLong(30010L);
        doAnswer(invocation -> {
            SysUser inserting = invocation.getArgument(0);
            inserting.setId(nextId.getAndIncrement());
            return 1;
        }).when(sysUserMapper).insertSysUser(any(SysUser.class));

        for (int length : new int[]{8, 50}) {
            String password = repeat('p', length);
            RegisterRequest request = request("password_boundary_" + length, password, 1);
            assertThat(authService.register(request).getStatus()).isEqualTo(1);
        }

        ArgumentCaptor<SysUser> captor = ArgumentCaptor.forClass(SysUser.class);
        verify(sysUserMapper, org.mockito.Mockito.times(2)).insertSysUser(captor.capture());
        for (int i = 0; i < 2; i++) {
            String password = repeat('p', i == 0 ? 8 : 50);
            assertThat(passwordEncoder.matches(password, captor.getAllValues().get(i).getPassword()))
                    .isTrue();
        }
    }

    @Test
    void rejectsBlankOrOverlongUsernameBeforeDatabaseAccess() {
        String[] invalidUsernames = new String[]{null, "", "   ", repeat('a', 51)};
        for (String username : invalidUsernames) {
            RegisterRequest request = request("placeholder", VALID_PASSWORD, 1);
            request.setUsername(username);
            AuthException exception = expectAuthException(() -> authService.register(request));
            assertThat(exception.getCode()).isEqualTo(AuthException.CODE_INVALID_REQUEST);
            assertThat(exception.getMessage()).contains("用户名");
        }
        verifyNoInteractions(sysUserMapper);
        verifyNoInteractions(passwordEncoder);
    }

    @Test
    void rejectsNullOrOutOfRangePasswordBeforeDatabaseAccess() {
        String[] invalidPasswords = new String[]{
                null, "", "1234567", repeat('p', 51)};
        for (String password : invalidPasswords) {
            RegisterRequest request = request("new_farmer", password, 1);
            AuthException exception = expectAuthException(() -> authService.register(request));
            assertThat(exception.getCode()).isEqualTo(AuthException.CODE_INVALID_REQUEST);
            assertThat(exception.getMessage()).contains("密码");
        }
        verifyNoInteractions(sysUserMapper);
        verifyNoInteractions(passwordEncoder);
    }

    @Test
    void rejectsBlankOrOverlongRealNameBeforeDatabaseAccess() {
        String[] invalidNames = new String[]{null, "", "   ", repeat('名', 51)};
        for (String realName : invalidNames) {
            RegisterRequest request = request("new_farmer", VALID_PASSWORD, 1);
            request.setRealName(realName);
            AuthException exception = expectAuthException(() -> authService.register(request));
            assertThat(exception.getCode()).isEqualTo(AuthException.CODE_INVALID_REQUEST);
            assertThat(exception.getMessage()).contains("真实姓名");
        }
        verifyNoInteractions(sysUserMapper);
        verifyNoInteractions(passwordEncoder);
    }

    @Test
    void rejectsMissingUnsupportedAndAdminRolesBeforeDatabaseAccess() {
        Integer[] invalidRoles = new Integer[]{null, 0, 3, 4};
        for (Integer role : invalidRoles) {
            RegisterRequest request = request("new_user", VALID_PASSWORD, role);
            AuthException exception = expectAuthException(() -> authService.register(request));
            assertThat(exception.getCode()).isEqualTo(AuthException.CODE_INVALID_REQUEST);
            assertThat(exception.getMessage()).contains("农户").contains("采购商");
        }
        verifyNoInteractions(sysUserMapper);
        verifyNoInteractions(passwordEncoder);
    }

    @Test
    void rejectsInvalidPhoneOrOverlongEmailBeforeDatabaseAccess() {
        String[] invalidPhones = new String[]{
                "1380000000", "138000000000", "12800000000", "1380000000a",
                "138 0000 0000", "+8613800000000", repeat('1', 21)
        };
        for (String invalidPhone : invalidPhones) {
            RegisterRequest request = request("new_farmer", VALID_PASSWORD, 1);
            request.setPhone(invalidPhone);
            AuthException phoneException = expectAuthException(
                    () -> authService.register(request));
            assertThat(phoneException.getCode()).isEqualTo(AuthException.CODE_INVALID_REQUEST);
            assertThat(phoneException.getMessage()).contains("手机号格式不正确");
        }

        RegisterRequest longEmail = request("new_farmer", VALID_PASSWORD, 1);
        longEmail.setEmail(repeat('a', 90) + "@example.com");
        AuthException emailException = expectAuthException(() -> authService.register(longEmail));
        assertThat(emailException.getCode()).isEqualTo(AuthException.CODE_INVALID_REQUEST);
        assertThat(emailException.getMessage()).contains("电子邮箱");

        verifyNoInteractions(sysUserMapper);
        verifyNoInteractions(passwordEncoder);
    }

    @Test
    void rejectsNullRegistrationRequest() {
        AuthException exception = expectAuthException(() -> authService.register(null));
        assertThat(exception.getCode()).isEqualTo(AuthException.CODE_INVALID_REQUEST);
        verifyNoInteractions(sysUserMapper);
    }

    @Test
    void rejectsExistingUsernameWithoutHashingOrInserting() {
        when(sysUserMapper.selectByUsernameForLogin("existing_user")).thenReturn(new SysUser());

        RegisterRequest request = request("existing_user", VALID_PASSWORD, 1);
        AuthException exception = expectAuthException(() -> authService.register(request));

        assertThat(exception.getCode()).isEqualTo(AuthException.CODE_USERNAME_ALREADY_EXISTS);
        assertThat(exception.getMessage()).isEqualTo("用户名已存在");
        verify(sysUserMapper).selectByUsernameForLogin("existing_user");
        verify(sysUserMapper, never()).insertSysUser(any(SysUser.class));
        verifyNoInteractions(passwordEncoder);
    }

    @Test
    void translatesDatabaseUniqueKeyConflictToStableBusinessError() {
        when(sysUserMapper.selectByUsernameForLogin("race_user")).thenReturn(null);
        doThrow(new DuplicateKeyException(
                "SENSITIVE_SQL_MARKER Duplicate entry 'race_user' for key uk_sys_user_username"))
                .when(sysUserMapper).insertSysUser(any(SysUser.class));

        RegisterRequest request = request("race_user", VALID_PASSWORD, 1);
        AuthException exception = expectAuthException(() -> authService.register(request));

        assertThat(exception.getCode()).isEqualTo(AuthException.CODE_USERNAME_ALREADY_EXISTS);
        assertThat(exception.getMessage()).isEqualTo("用户名已存在")
                .doesNotContain("SENSITIVE_SQL_MARKER")
                .doesNotContain("Duplicate")
                .doesNotContain("SQL");
        verify(sysUserMapper).insertSysUser(any(SysUser.class));
        verify(passwordEncoder).encode(VALID_PASSWORD);
    }

    @Test
    void registrationRequestHasNoClientControllableStatusOrInternalFields() {
        assertThat(Arrays.stream(RegisterRequest.class.getDeclaredFields()).map(Field::getName))
                .contains("username", "password", "realName", "role", "phone", "email")
                .doesNotContain("status", "avatar", "createTime", "updateTime", "id");
    }

    private RegisterRequest request(String username, String password, Integer role) {
        return new RegisterRequest(
                username, password, "测试用户", role, "13800000000", "new@example.com");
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
