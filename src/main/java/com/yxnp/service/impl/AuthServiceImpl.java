package com.yxnp.service.impl;

import com.yxnp.dto.LoginRequest;
import com.yxnp.entity.SysUser;
import com.yxnp.exception.AuthException;
import com.yxnp.mapper.SysUserMapper;
import com.yxnp.security.LoginUser;
import com.yxnp.service.AuthService;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

/**
 * 登录认证服务实现。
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
