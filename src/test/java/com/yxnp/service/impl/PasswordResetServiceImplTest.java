package com.yxnp.service.impl;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.yxnp.common.MobilePhoneValidator;
import com.yxnp.dto.PasswordResetCodeRequest;
import com.yxnp.dto.PasswordResetCodeResponse;
import com.yxnp.dto.PasswordResetRequest;
import com.yxnp.entity.SysUser;
import com.yxnp.exception.AuthException;
import com.yxnp.mapper.SysUserMapper;
import com.yxnp.security.AuthSessionConstants;
import java.security.SecureRandom;
import java.util.concurrent.atomic.AtomicLong;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.crypto.password.PasswordEncoder;

@ExtendWith(MockitoExtension.class)
class PasswordResetServiceImplTest {

    @Mock
    private SysUserMapper sysUserMapper;

    @Mock
    private PasswordEncoder passwordEncoder;

    private final AtomicLong now = new AtomicLong(1_800_000_000_000L);

    private ControllableSecureRandom secureRandom;

    private MockHttpSession session;

    private PasswordResetServiceImpl service;

    @BeforeEach
    void setUp() {
        secureRandom = new ControllableSecureRandom(123456);
        session = new MockHttpSession();
        service = new PasswordResetServiceImpl(
                sysUserMapper, passwordEncoder, secureRandom, now::get);
    }

    @Test
    void issueCodeGeneratesSixDigitsWithLeadingZerosAndStoresState() {
        matchedUser();
        secureRandom.nextValue(7);

        PasswordResetCodeResponse response = service.issueCode(codeRequest(), session);

        assertThat(response.getCode()).isEqualTo("000007");
        assertThat(response.getExpiresInSeconds()).isEqualTo(300);
        assertThat(response.getResendAfterSeconds()).isEqualTo(60);
        assertThat(session.getAttribute(AuthSessionConstants.PASSWORD_RESET_TICKET)).isNotNull();
        assertThat(secureRandom.lastBound).isEqualTo(1_000_000);
        verify(sysUserMapper).selectByUsernameForLogin("buyer01");
    }

    @Test
    void issueCodeRejectsBlankPhoneBeforeLookingUpUser() {
        AuthException exception = catchAuthException(
                () -> service.issueCode(new PasswordResetCodeRequest("buyer01", "  "), session));

        assertThat(exception.getMessage()).isEqualTo("手机号不能为空");
        verifyNoInteractions(sysUserMapper, passwordEncoder);
        assertThat(session.getAttribute(AuthSessionConstants.PASSWORD_RESET_TICKET)).isNull();
    }

    @Test
    void issueCodeRejectsInvalidPhoneFormatBeforeLookingUpUser() {
        AuthException exception = catchAuthException(
                () -> service.issueCode(new PasswordResetCodeRequest("buyer01", "12345"), session));

        assertThat(exception.getMessage()).isEqualTo(MobilePhoneValidator.INVALID_MESSAGE);
        verifyNoInteractions(sysUserMapper, passwordEncoder);
        assertThat(session.getAttribute(AuthSessionConstants.PASSWORD_RESET_TICKET)).isNull();
    }

    @Test
    void issueCodeUsesSameMessageForUnknownUserAndPhoneMismatch() {
        when(sysUserMapper.selectByUsernameForLogin("buyer01")).thenReturn(null);
        AuthException unknown = catchAuthException(
                () -> service.issueCode(codeRequest(), session));

        SysUser wrongPhoneUser = user(4L, "buyer01", "13800000004");
        wrongPhoneUser.setPhone("13900000000");
        when(sysUserMapper.selectByUsernameForLogin("buyer01")).thenReturn(wrongPhoneUser);
        AuthException mismatched = catchAuthException(
                () -> service.issueCode(codeRequest(), session));

        assertThat(unknown.getMessage()).isEqualTo("用户名或手机号不匹配");
        assertThat(mismatched.getMessage()).isEqualTo(unknown.getMessage());
        assertThat(session.getAttribute(AuthSessionConstants.PASSWORD_RESET_TICKET)).isNull();
        verifyNoInteractions(passwordEncoder);
    }

    @Test
    void resendInsideCooldownDoesNotReplaceCodeOrResetFailedAttempts() {
        matchedUser();
        secureRandom.nextValue(111111);
        service.issueCode(codeRequest(), session);
        now.addAndGet(10_000L);

        wrongReset("999999");
        wrongReset("999999");
        AuthException cooldown = catchAuthException(
                () -> service.issueCode(codeRequest(), session));

        assertThat(cooldown.getMessage()).contains("60 秒");
        assertThat(secureRandom.calls).isEqualTo(1);

        wrongReset("999999");
        wrongReset("999999");
        AuthException fifth = wrongReset("999999");
        assertThat(fifth.getMessage()).contains("错误次数过多");

        AuthException afterLock = catchAuthException(
                () -> service.resetPassword(resetRequest("111111", "NewPass#2026"), session));
        assertThat(afterLock.getMessage()).contains("错误次数过多");
    }

    @Test
    void afterCooldownNewCodeReplacesOldCodeUntilOldCodeNoLongerWorks() {
        matchedUser();
        secureRandom.nextValue(111111);
        service.issueCode(codeRequest(), session);
        now.addAndGet(60_000L);
        secureRandom.nextValue(222222);

        PasswordResetCodeResponse second = service.issueCode(codeRequest(), session);

        assertThat(second.getCode()).isEqualTo("222222");
        assertThat(catchAuthException(() -> service.resetPassword(
                resetRequest("111111", "NewPass#2026"), session)).getMessage())
                .contains("验证码错误");

        stubPasswordUpdate();
        service.resetPassword(resetRequest("222222", "NewPass#2026"), session);
        verify(sysUserMapper).updatePasswordById(4L, "encoded");
        assertThat(session.getAttribute(AuthSessionConstants.PASSWORD_RESET_TICKET)).isNull();
    }

    @Test
    void expiryAtFiveMinutesAndNewCodeCanBeIssuedAfterCooldown() {
        matchedUser();
        secureRandom.nextValue(111111);
        service.issueCode(codeRequest(), session);
        now.addAndGet(300_000L);

        AuthException expired = catchAuthException(
                () -> service.resetPassword(resetRequest("111111", "NewPass#2026"), session));
        assertThat(expired.getMessage()).contains("已过期");

        secureRandom.nextValue(222222);
        assertThat(service.issueCode(codeRequest(), session).getCode()).isEqualTo("222222");
        stubPasswordUpdate();
        service.resetPassword(resetRequest("222222", "NewPass#2026"), session);
        verify(sysUserMapper).updatePasswordById(4L, "encoded");
    }

    @Test
    void resetWithCorrectCodeUpdatesBcryptHashAndDoesNotTrimPassword() {
        matchedUser();
        secureRandom.nextValue(123456);
        service.issueCode(codeRequest(), session);
        when(passwordEncoder.encode(" NewPass#2026 ")).thenReturn("encoded-with-spaces");
        when(sysUserMapper.updatePasswordById(4L, "encoded-with-spaces")).thenReturn(1);

        service.resetPassword(
                resetRequest("123456", " NewPass#2026 "), session);

        verify(passwordEncoder).encode(" NewPass#2026 ");
        verify(sysUserMapper).updatePasswordById(4L, "encoded-with-spaces");
        assertThat(session.getAttribute(AuthSessionConstants.PASSWORD_RESET_TICKET)).isNull();
    }

    @Test
    void invalidNewPasswordDoesNotConsumeVerificationCode() {
        matchedUser();
        secureRandom.nextValue(123456);
        service.issueCode(codeRequest(), session);

        assertThat(catchAuthException(() -> service.resetPassword(
                resetRequest("123456", "short"), session)).getMessage()).contains("8 至 50");
        assertThat(catchAuthException(() -> service.resetPassword(
                resetRequest("123456", repeat('a', 51)), session)).getMessage()).contains("8 至 50");
        assertThat(catchAuthException(() -> service.resetPassword(
                new PasswordResetRequest("buyer01", "13800000004", "123456",
                        "NewPass#2026", "OtherPass#2026"), session)).getMessage())
                .contains("不一致");

        verify(passwordEncoder, never()).encode(anyString());
        verify(sysUserMapper, never()).updatePasswordById(org.mockito.ArgumentMatchers.anyLong(),
                anyString());
        assertThat(session.getAttribute(AuthSessionConstants.PASSWORD_RESET_TICKET)).isNotNull();

        stubPasswordUpdate();
        service.resetPassword(resetRequest("123456", "NewPass#2026"), session);
        assertThat(session.getAttribute(AuthSessionConstants.PASSWORD_RESET_TICKET)).isNull();
    }

    @Test
    void codeIsBoundToOriginalUserIdAndMustBeRevalidatedOnReset() {
        matchedUser();
        secureRandom.nextValue(123456);
        service.issueCode(codeRequest(), session);

        when(sysUserMapper.selectByUsernameForLogin("buyer01"))
                .thenReturn(user(99L, "buyer01", "13800000004"));
        AuthException exception = catchAuthException(
                () -> service.resetPassword(resetRequest("123456", "NewPass#2026"), session));

        assertThat(exception.getMessage()).contains("验证码错误或已过期");
        verify(passwordEncoder, never()).encode(anyString());
        verify(sysUserMapper, never()).updatePasswordById(org.mockito.ArgumentMatchers.anyLong(),
                anyString());
    }

    @Test
    void databaseUpdateFailureKeepsVerificationStateForRetry() {
        matchedUser();
        secureRandom.nextValue(123456);
        service.issueCode(codeRequest(), session);
        when(passwordEncoder.encode("NewPass#2026")).thenReturn("encoded");
        when(sysUserMapper.updatePasswordById(4L, "encoded")).thenReturn(0, 1);

        assertThatThrownBy(() -> service.resetPassword(
                resetRequest("123456", "NewPass#2026"), session))
                .isInstanceOf(IllegalStateException.class)
                .hasMessage("密码更新影响行数异常");
        assertThat(session.getAttribute(AuthSessionConstants.PASSWORD_RESET_TICKET)).isNotNull();

        service.resetPassword(resetRequest("123456", "NewPass#2026"), session);
        verify(sysUserMapper, org.mockito.Mockito.times(2))
                .updatePasswordById(4L, "encoded");
        assertThat(session.getAttribute(AuthSessionConstants.PASSWORD_RESET_TICKET)).isNull();
    }

    @Test
    void resendAfterFiveAttemptsStillObservesOriginalCooldown() {
        matchedUser();
        secureRandom.nextValue(111111);
        service.issueCode(codeRequest(), session);
        now.addAndGet(10_000L);
        for (int i = 0; i < 4; i++) {
            wrongReset("999999");
        }
        assertThat(wrongReset("999999").getMessage()).contains("错误次数过多");

        AuthException cooldown = catchAuthException(
                () -> service.issueCode(codeRequest(), session));
        assertThat(cooldown.getMessage()).contains("60 秒");

        now.addAndGet(50_000L);
        secureRandom.nextValue(222222);
        assertThat(service.issueCode(codeRequest(), session).getCode()).isEqualTo("222222");
    }

    private void matchedUser() {
        SysUser user = user(4L, "buyer01", "13800000004");
        lenient().when(sysUserMapper.selectByUsernameForLogin("buyer01")).thenReturn(user);
    }

    private void stubPasswordUpdate() {
        when(passwordEncoder.encode("NewPass#2026")).thenReturn("encoded");
        when(sysUserMapper.updatePasswordById(4L, "encoded")).thenReturn(1);
    }

    private PasswordResetCodeRequest codeRequest() {
        return new PasswordResetCodeRequest("buyer01", "13800000004");
    }

    private PasswordResetRequest resetRequest(String code, String newPassword) {
        return new PasswordResetRequest("buyer01", "13800000004", code,
                newPassword, newPassword);
    }

    private AuthException wrongReset(String code) {
        return catchAuthException(
                () -> service.resetPassword(resetRequest(code, "NewPass#2026"), session));
    }

    private AuthException catchAuthException(ThrowingAction action) {
        try {
            action.run();
        } catch (AuthException exception) {
            return exception;
        }
        throw new AssertionError("Expected AuthException");
    }

    private static String repeat(char value, int count) {
        StringBuilder builder = new StringBuilder(count);
        for (int i = 0; i < count; i++) {
            builder.append(value);
        }
        return builder.toString();
    }

    private static SysUser user(Long id, String username, String phone) {
        SysUser user = new SysUser();
        user.setId(id);
        user.setUsername(username);
        user.setPhone(phone);
        user.setRole(2);
        user.setStatus(1);
        return user;
    }

    @FunctionalInterface
    private interface ThrowingAction {

        void run();
    }

    private static final class ControllableSecureRandom extends SecureRandom {

        private static final long serialVersionUID = 1L;

        private int nextValue;

        private int lastBound;

        private int calls;

        private ControllableSecureRandom(int nextValue) {
            this.nextValue = nextValue;
        }

        private void nextValue(int value) {
            this.nextValue = value;
        }

        @Override
        public int nextInt(int bound) {
            this.lastBound = bound;
            this.calls++;
            return nextValue;
        }
    }
}
