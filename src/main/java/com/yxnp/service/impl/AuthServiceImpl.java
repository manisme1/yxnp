package com.yxnp.service.impl;

import com.yxnp.common.MobilePhoneValidator;
import com.yxnp.dto.LoginRequest;
import com.yxnp.dto.RegisterRequest;
import com.yxnp.dto.UpdateProfileRequest;
import com.yxnp.dto.ChangePasswordRequest;
import com.yxnp.entity.SysUser;
import com.yxnp.exception.AuthException;
import com.yxnp.mapper.SysUserMapper;
import com.yxnp.security.LoginUser;
import com.yxnp.service.AuthService;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 登录认证与用户注册服务实现。
 * 使用 BCrypt 校验密码；用户不存在时仍执行一次 dummy BCrypt 校验，
 * 不区分用户不存在和密码错误，也不记录明文密码或哈希。
 */
@Service
public class AuthServiceImpl implements AuthService {

    /**
     * 固定的 dummy BCrypt 哈希，仅用于用户不存在时的等时校验，不代表任何可登录账号。
     */
    private static final String DUMMY_PASSWORD_HASH =
            "$2a$10$53aySLW2DpdvO0JKDLTbAuaiaakZJb0AupyElXwdVDZL5GAkV/3ey";

    private static final int MAX_USERNAME_LENGTH = 50;

    private static final int ACTIVE_STATUS = 1;

    private static final int ROLE_FARMER = 1;

    private static final int ROLE_BUYER = 2;

    private static final int MIN_PASSWORD_LENGTH = 8;

    private static final int MAX_PASSWORD_LENGTH = 50;

    private static final int MAX_REAL_NAME_LENGTH = 50;

    private static final int MAX_EMAIL_LENGTH = 100;

    private final SysUserMapper sysUserMapper;

    private final PasswordEncoder passwordEncoder;

    /**
     * 注入用户查询 Mapper 和 BCrypt 密码编码器。
     *
     * @param sysUserMapper 系统用户 Mapper
     * @param passwordEncoder BCrypt 密码编码器
     */
    public AuthServiceImpl(SysUserMapper sysUserMapper, PasswordEncoder passwordEncoder) {
        this.sysUserMapper = sysUserMapper;
        this.passwordEncoder = passwordEncoder;
    }

    /**
     * 校验用户名和密码，成功后返回不含密码的服务端用户身份。
     *
     * @param loginRequest 登录请求
     * @return 登录用户身份
     */
    @Override
    public LoginUser authenticate(LoginRequest loginRequest) {
        validateRequest(loginRequest);
        String username = loginRequest.getUsername().trim();
        String rawPassword = loginRequest.getPassword();

        SysUser user = sysUserMapper.selectByUsernameForLogin(username);
        if (user == null) {
            passwordEncoder.matches(rawPassword, DUMMY_PASSWORD_HASH);
            throw AuthException.invalidCredentials();
        }

        String storedHash = user.getPassword();
        boolean hasStoredHash = storedHash != null && !storedHash.trim().isEmpty();
        boolean passwordMatches = passwordEncoder.matches(
                rawPassword, hasStoredHash ? storedHash : DUMMY_PASSWORD_HASH);
        if (!hasStoredHash || !passwordMatches) {
            throw AuthException.invalidCredentials();
        }
        if (!Integer.valueOf(ACTIVE_STATUS).equals(user.getStatus())) {
            throw AuthException.accountDisabled();
        }
        return LoginUser.fromSysUser(user);
    }

    /**
     * 按传入的当前登录用户 ID 更新 real_name、phone、email 三个白名单字段。
     * 严格 PUT：phone/email 缺省、null、空串或纯空白均写成 NULL；
     * 更新后重新查询最新资料，仅返回非敏感 LoginUser。
     *
     * @param currentUserId 当前登录用户 ID
     * @param updateProfileRequest 个人资料修改请求
     * @return 更新后的用户身份
     */
    @Override
    @Transactional
    public LoginUser updateProfile(Long currentUserId, UpdateProfileRequest updateProfileRequest) {
        if (currentUserId == null) {
            throw AuthException.invalidRequest("当前用户 ID 不能为空");
        }
        if (updateProfileRequest == null) {
            throw AuthException.invalidRequest("个人资料修改请求不能为空");
        }

        String realName = updateProfileRequest.getRealName();
        if (realName == null || realName.trim().isEmpty()) {
            throw AuthException.invalidRequest("真实姓名不能为空");
        }
        realName = realName.trim();
        if (realName.length() > MAX_REAL_NAME_LENGTH) {
            throw AuthException.invalidRequest("真实姓名长度不能超过 50 个字符");
        }

        String phone = normalizeOptional(updateProfileRequest.getPhone());
        if (!MobilePhoneValidator.isValid(phone)) {
            throw AuthException.invalidRequest(MobilePhoneValidator.INVALID_MESSAGE);
        }

        String email = normalizeOptional(updateProfileRequest.getEmail());
        if (email != null && email.length() > MAX_EMAIL_LENGTH) {
            throw AuthException.invalidRequest("电子邮箱长度不能超过 100 个字符");
        }

        sysUserMapper.updateProfileById(currentUserId, realName, phone, email);
        SysUser updated = sysUserMapper.selectCurrentUserById(currentUserId);
        if (updated == null) {
            throw AuthException.invalidRequest("当前用户不存在");
        }
        return LoginUser.fromSysUser(updated);
    }

    private String normalizeOptional(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    /**
     * 校验当前登录用户的旧密码，并将通过 BCrypt 编码的新密码哈希保存到该用户。
     * 只更新当前用户 ID 对应的 password 字段；不修改密码规则中的任何空白字符。
     *
     * @param currentUserId 当前登录用户 ID
     * @param changePasswordRequest 修改密码请求
     */
    @Override
    @Transactional
    public void changePassword(Long currentUserId, ChangePasswordRequest changePasswordRequest) {
        if (currentUserId == null) {
            throw AuthException.invalidRequest("当前用户 ID 不能为空");
        }
        if (changePasswordRequest == null) {
            throw AuthException.invalidRequest("修改密码请求不能为空");
        }

        String oldPassword = changePasswordRequest.getOldPassword();
        if (oldPassword == null || oldPassword.isEmpty()) {
            throw AuthException.invalidRequest("旧密码不能为空");
        }

        String newPassword = changePasswordRequest.getNewPassword();
        if (newPassword == null || newPassword.isEmpty()) {
            throw AuthException.invalidRequest("新密码不能为空");
        }
        if (newPassword.length() < MIN_PASSWORD_LENGTH
                || newPassword.length() > MAX_PASSWORD_LENGTH) {
            throw AuthException.invalidRequest("新密码长度必须为 8 至 50 个字符");
        }
        if (!newPassword.equals(changePasswordRequest.getConfirmPassword())) {
            throw AuthException.invalidRequest("两次输入的新密码不一致");
        }

        String storedHash = sysUserMapper.selectPasswordHashById(currentUserId);
        if (storedHash == null || storedHash.trim().isEmpty()
                || !passwordEncoder.matches(oldPassword, storedHash)) {
            throw AuthException.invalidOldPassword();
        }

        String encodedPassword = passwordEncoder.encode(newPassword);
        int updatedRows = sysUserMapper.updatePasswordById(currentUserId, encodedPassword);
        if (updatedRows != 1) {
            throw new IllegalStateException("密码更新影响行数异常");
        }
    }

    /**
     * 校验注册请求、检查用户名是否已存在，使用 BCrypt 编码密码后插入用户。
     * 预查之后仍可能发生并发唯一键冲突，此类异常转换为统一的用户名已存在错误。
     *
     * @param registerRequest 注册请求
     * @return 不含密码的用户资料
     */
    @Override
    @Transactional
    public LoginUser register(RegisterRequest registerRequest) {
        if (registerRequest == null) {
            throw AuthException.invalidRequest("注册请求不能为空");
        }

        String username = registerRequest.getUsername();
        if (username == null || username.trim().isEmpty()) {
            throw AuthException.invalidRequest("用户名不能为空");
        }
        username = username.trim();
        if (username.length() > MAX_USERNAME_LENGTH) {
            throw AuthException.invalidRequest("用户名长度不能超过 50 个字符");
        }

        String rawPassword = registerRequest.getPassword();
        if (rawPassword == null || rawPassword.isEmpty()) {
            throw AuthException.invalidRequest("密码不能为空");
        }
        if (rawPassword.length() < MIN_PASSWORD_LENGTH
                || rawPassword.length() > MAX_PASSWORD_LENGTH) {
            throw AuthException.invalidRequest("密码长度必须为 8 至 50 个字符");
        }

        String realName = registerRequest.getRealName();
        if (realName == null || realName.trim().isEmpty()) {
            throw AuthException.invalidRequest("真实姓名不能为空");
        }
        realName = realName.trim();
        if (realName.length() > MAX_REAL_NAME_LENGTH) {
            throw AuthException.invalidRequest("真实姓名长度不能超过 50 个字符");
        }

        Integer role = registerRequest.getRole();
        if (role == null || (role.intValue() != ROLE_FARMER
                && role.intValue() != ROLE_BUYER)) {
            throw AuthException.invalidRequest("注册角色仅支持 1（农户）或 2（采购商）");
        }

        String phone = registerRequest.getPhone() == null
                ? null : registerRequest.getPhone().trim();
        if (phone != null && phone.isEmpty()) {
            phone = null;
        }
        if (!MobilePhoneValidator.isValid(phone)) {
            throw AuthException.invalidRequest(MobilePhoneValidator.INVALID_MESSAGE);
        }

        String email = registerRequest.getEmail() == null
                ? null : registerRequest.getEmail().trim();
        if (email != null && email.isEmpty()) {
            email = null;
        }
        if (email != null && email.length() > MAX_EMAIL_LENGTH) {
            throw AuthException.invalidRequest("电子邮箱长度不能超过 100 个字符");
        }

        if (sysUserMapper.selectByUsernameForLogin(username) != null) {
            throw AuthException.usernameAlreadyExists();
        }

        SysUser user = new SysUser();
        user.setUsername(username);
        user.setPassword(passwordEncoder.encode(rawPassword));
        user.setRealName(realName);
        user.setRole(role);
        user.setPhone(phone);
        user.setEmail(email);
        user.setStatus(ACTIVE_STATUS);

        try {
            int insertedRows = sysUserMapper.insertSysUser(user);
            if (insertedRows != 1) {
                throw new IllegalStateException("注册用户写入行数异常");
            }
            if (user.getId() == null) {
                throw new IllegalStateException("注册用户ID回填失败");
            }
        } catch (DuplicateKeyException ex) {
            throw AuthException.usernameAlreadyExists();
        }
        return LoginUser.fromSysUser(user);
    }

    /**
     * 校验登录请求的基础字段，避免空用户名或空密码进入认证流程。
     *
     * @param loginRequest 登录请求
     */
    private void validateRequest(LoginRequest loginRequest) {
        if (loginRequest == null) {
            throw AuthException.invalidRequest("登录请求不能为空");
        }
        String username = loginRequest.getUsername();
        if (username == null || username.trim().isEmpty()) {
            throw AuthException.invalidRequest("用户名不能为空");
        }
        if (username.trim().length() > MAX_USERNAME_LENGTH) {
            throw AuthException.invalidRequest("用户名长度不能超过 50 个字符");
        }
        String password = loginRequest.getPassword();
        if (password == null || password.isEmpty()) {
            throw AuthException.invalidRequest("密码不能为空");
        }
    }
}
