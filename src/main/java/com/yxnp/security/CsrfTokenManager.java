package com.yxnp.security;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Base64;
import javax.servlet.http.HttpSession;
import org.springframework.stereotype.Component;

/**
 * CSRF Token 的生成、保存与常量时间比较。
 */
@Component
public class CsrfTokenManager {

    public static final String CSRF_HEADER = "X-CSRF-Token";

    private static final int TOKEN_BYTE_LENGTH = 32;

    private final SecureRandom secureRandom = new SecureRandom();

    /**
     * 获取 Session 中已有 Token；不存在时创建新的 Token。
     *
     * @param session 当前 Session
     * @return CSRF Token
     */
    public String getOrCreateToken(HttpSession session) {
        Object existing = session.getAttribute(AuthSessionConstants.AUTH_CSRF_TOKEN);
        if (existing instanceof String && !((String) existing).isEmpty()) {
            return (String) existing;
        }
        return rotateToken(session);
    }

    /**
     * 生成新的 Token 并覆盖 Session 中的旧 Token。
     *
     * @param session 当前 Session
     * @return 新的 CSRF Token
     */
    public String rotateToken(HttpSession session) {
        byte[] randomBytes = new byte[TOKEN_BYTE_LENGTH];
        secureRandom.nextBytes(randomBytes);
        String token = Base64.getUrlEncoder().withoutPadding().encodeToString(randomBytes);
        session.setAttribute(AuthSessionConstants.AUTH_CSRF_TOKEN, token);
        return token;
    }

    /**
     * 使用常量时间比较 Session 中的 Token 与请求头 Token。
     *
     * @param session 当前 Session
     * @param submittedToken 请求头中的 Token
     * @return 是否匹配
     */
    public boolean matches(HttpSession session, String submittedToken) {
        if (session == null || submittedToken == null) {
            return false;
        }
        Object stored;
        try {
            stored = session.getAttribute(AuthSessionConstants.AUTH_CSRF_TOKEN);
        } catch (IllegalStateException ex) {
            return false;
        }
        if (!(stored instanceof String)) {
            return false;
        }
        String storedToken = (String) stored;
        if (storedToken.isEmpty()) {
            return false;
        }
        return MessageDigest.isEqual(
                storedToken.getBytes(StandardCharsets.UTF_8),
                submittedToken.getBytes(StandardCharsets.UTF_8));
    }
}
