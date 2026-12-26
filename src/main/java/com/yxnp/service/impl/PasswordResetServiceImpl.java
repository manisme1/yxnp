package com.yxnp.service.impl;

import com.yxnp.common.MobilePhoneValidator;
import com.yxnp.dto.PasswordResetCodeRequest;
import com.yxnp.dto.PasswordResetCodeResponse;
import com.yxnp.dto.PasswordResetRequest;
import com.yxnp.entity.SysUser;
import com.yxnp.exception.AuthException;
import com.yxnp.mapper.SysUserMapper;
import com.yxnp.security.AuthSessionConstants;
import com.yxnp.service.PasswordResetService;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Locale;
import java.util.function.LongSupplier;
import javax.servlet.http.HttpSession;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 找回密码演示验证码服务。
 *
 * 验证码只保存在当前 HttpSession 中，不写数据库、不发送短信。
 * 每次请求都重新匹配用户名与手机号，不记录验证码、密码或密码哈希。
 */
@Service
public class PasswordResetServiceImpl implements PasswordResetService {

    private static final int CODE_TTL_SECONDS = 300;

    private static final int RESEND_AFTER_SECONDS = 60;

    private static final long RESEND_AFTER_MILLIS = RESEND_AFTER_SECONDS * 1000L;

    private static final long CODE_TTL_MILLIS = CODE_TTL_SECONDS * 1000L;

    private static final int CODE_SPACE = 1_000_000;

    private static final int MAX_FAILED_ATTEMPTS = 5;

    private static final int MAX_USERNAME_LENGTH = 50;

    private static final int MIN_PASSWORD_LENGTH = 8;

    private static final int MAX_PASSWORD_LENGTH = 50;

    private final SysUserMapper sysUserMapper;

    private final PasswordEncoder passwordEncoder;

    private final SecureRandom secureRandom;

    private final LongSupplier currentTimeMillis;

    @Autowired
    public PasswordResetServiceImpl(SysUserMapper sysUserMapper, PasswordEncoder passwordEncoder) {
        this(sysUserMapper, passwordEncoder, new SecureRandom(), System::currentTimeMillis);
    }

    /**
     * 测试可替换随机数源和时间源；生产环境使用公开构造方法中的安全随机数。
     */
    PasswordResetServiceImpl(SysUserMapper sysUserMapper, PasswordEncoder passwordEncoder,
                             SecureRandom secureRandom, LongSupplier currentTimeMillis) {
        this.sysUserMapper = sysUserMapper;
        this.passwordEncoder = passwordEncoder;
        this.secureRandom = secureRandom;
        this.currentTimeMillis = currentTimeMillis;
    }

    @Override
    public PasswordResetCodeResponse issueCode(PasswordResetCodeRequest request,
                                               HttpSession session) {
        if (request == null) {
            throw AuthException.invalidRequest("找回密码请求不能为空");
        }
        Identity identity = validateIdentity(request.getUsername(), request.getPhone());
        if (session == null) {
            throw AuthException.invalidRequest("当前会话已失效，请刷新页面后重试");
        }
        SysUser user = findMatchingUser(identity);

        long now = currentTimeMillis.getAsLong();
        ResetTicket existing = readTicket(session);
        if (existing != null && now - existing.issuedAt < RESEND_AFTER_MILLIS) {
            throw AuthException.invalidRequest("验证码获取过于频繁，请 60 秒后再试");
        }

        String code = String.format(Locale.ROOT, "%06d", secureRandom.nextInt(CODE_SPACE));
        ResetTicket ticket = new ResetTicket(user.getId(), identity.username, identity.phone,
                code, now, now + CODE_TTL_MILLIS);
        session.setAttribute(AuthSessionConstants.PASSWORD_RESET_TICKET, ticket);
        return new PasswordResetCodeResponse(code, CODE_TTL_SECONDS, RESEND_AFTER_SECONDS);
    }

    @Override
    @Transactional
    public void resetPassword(PasswordResetRequest request, HttpSession session) {
        if (request == null) {
            throw AuthException.invalidRequest("找回密码请求不能为空");
        }
        Identity identity = validateIdentity(request.getUsername(), request.getPhone());
        validateNewPassword(request.getNewPassword(), request.getConfirmPassword());
        if (session == null) {
            throw AuthException.invalidRequest("验证码错误或已过期，请重新获取");
        }

        SysUser user = findMatchingUser(identity);
        ResetTicket ticket = readTicket(session);
        if (ticket == null || !ticket.belongsTo(user, identity)) {
            throw invalidVerificationCode();
        }

        long now = currentTimeMillis.getAsLong();
        if (now >= ticket.expiresAt) {
            throw AuthException.invalidRequest("验证码已过期，请重新获取");
        }
        if (ticket.failedAttempts >= MAX_FAILED_ATTEMPTS) {
            throw tooManyVerificationAttempts();
        }
        if (!verificationCodeMatches(ticket.code, request.getVerificationCode())) {
            ticket.failedAttempts++;
            session.setAttribute(AuthSessionConstants.PASSWORD_RESET_TICKET, ticket);
            if (ticket.failedAttempts >= MAX_FAILED_ATTEMPTS) {
                throw tooManyVerificationAttempts();
            }
            throw invalidVerificationCode();
        }

        String encodedPassword = passwordEncoder.encode(request.getNewPassword());
        int updatedRows = sysUserMapper.updatePasswordById(user.getId(), encodedPassword);
        if (updatedRows != 1) {
            throw new IllegalStateException("密码更新影响行数异常");
        }
        session.removeAttribute(AuthSessionConstants.PASSWORD_RESET_TICKET);
    }

    private Identity validateIdentity(String rawUsername, String rawPhone) {
        if (rawUsername == null || rawUsername.trim().isEmpty()) {
            throw AuthException.invalidRequest("用户名不能为空");
        }
        String username = rawUsername.trim();
        if (username.length() > MAX_USERNAME_LENGTH) {
            throw AuthException.invalidRequest("用户名长度不能超过 50 个字符");
        }
        if (rawPhone == null || rawPhone.trim().isEmpty()) {
            throw AuthException.invalidRequest("手机号不能为空");
        }
        String phone = rawPhone.trim();
        if (!MobilePhoneValidator.isValid(phone)) {
            throw AuthException.invalidRequest(MobilePhoneValidator.INVALID_MESSAGE);
        }
        return new Identity(username, phone);
    }

    private SysUser findMatchingUser(Identity identity) {
        SysUser user = sysUserMapper.selectByUsernameForLogin(identity.username);
        if (user == null
                || user.getUsername() == null
                || !identity.username.equals(user.getUsername())
                || user.getPhone() == null
                || !identity.phone.equals(user.getPhone().trim())) {
            throw AuthException.invalidRequest("用户名或手机号不匹配");
        }
        return user;
    }

    private void validateNewPassword(String newPassword, String confirmPassword) {
        if (newPassword == null || newPassword.isEmpty()) {
            throw AuthException.invalidRequest("新密码不能为空");
        }
        if (newPassword.length() < MIN_PASSWORD_LENGTH
                || newPassword.length() > MAX_PASSWORD_LENGTH) {
            throw AuthException.invalidRequest("新密码长度必须为 8 至 50 个字符");
        }
        if (!newPassword.equals(confirmPassword)) {
            throw AuthException.invalidRequest("两次输入的新密码不一致");
        }
    }

    private boolean verificationCodeMatches(String expected, String actual) {
        if (actual == null) {
            return false;
        }
        return MessageDigest.isEqual(
                expected.getBytes(StandardCharsets.UTF_8),
                actual.trim().getBytes(StandardCharsets.UTF_8));
    }

    private ResetTicket readTicket(HttpSession session) {
        Object value = session.getAttribute(AuthSessionConstants.PASSWORD_RESET_TICKET);
        if (value instanceof ResetTicket) {
            return (ResetTicket) value;
        }
        return null;
    }

    private AuthException invalidVerificationCode() {
        return AuthException.invalidRequest("验证码错误或已过期，请重新获取");
    }

    private AuthException tooManyVerificationAttempts() {
        return AuthException.invalidRequest("验证码错误次数过多，请重新获取验证码");
    }

    private static final class Identity {

        private final String username;

        private final String phone;

        private Identity(String username, String phone) {
            this.username = username;
            this.phone = phone;
        }
    }

    /**
     * 单次获取的验证码状态。失败次数和最近生成时间在验证码失效后仍留在 Session，
     * 因此重新获取不能绕过 60 秒冷却。
     */
    private static final class ResetTicket {

        private final Long userId;

        private final String username;

        private final String phone;

        private final String code;

        private final long issuedAt;

        private final long expiresAt;

        private int failedAttempts;

        private ResetTicket(Long userId, String username, String phone, String code,
                            long issuedAt, long expiresAt) {
            this.userId = userId;
            this.username = username;
            this.phone = phone;
            this.code = code;
            this.issuedAt = issuedAt;
            this.expiresAt = expiresAt;
        }

        private boolean belongsTo(SysUser user, Identity identity) {
            return user.getId() != null
                    && user.getId().equals(userId)
                    && identity.username.equals(username)
                    && identity.phone.equals(phone);
        }
    }
}
