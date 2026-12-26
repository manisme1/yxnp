package com.yxnp.security;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.yxnp.common.ApiResponse;
import com.yxnp.entity.SysUser;
import com.yxnp.mapper.SysUserMapper;
import java.io.IOException;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import javax.servlet.http.HttpSession;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.servlet.HandlerInterceptor;

/**
 * 登录认证与角色校验拦截器，执行顺序为 2。
 * 每次请求都根据 Session 中的用户 ID 重新读取数据库用户，重新构建不可变 LoginUser。
 * API 请求保持 JSON 错误响应，页面请求在未登录时跳转登录页、角色不符时进入提示页。
 */
@Component
public class AuthInterceptor implements HandlerInterceptor {

    private static final Logger LOGGER = LoggerFactory.getLogger(AuthInterceptor.class);

    private static final int ACTIVE_STATUS = 1;

    private final SysUserMapper sysUserMapper;

    private final ObjectMapper objectMapper;

    public AuthInterceptor(SysUserMapper sysUserMapper, ObjectMapper objectMapper) {
        this.sysUserMapper = sysUserMapper;
        this.objectMapper = objectMapper;
    }

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler)
            throws Exception {
        String path = resolvePath(request);
        if (isPublicApi(request.getMethod(), path)) {
            return true;
        }

        HttpSession session = request.getSession(false);
        Long userId = readUserId(session);
        if (userId == null) {
            LOGGER.warn("未认证访问被拒绝：{} {}", request.getMethod(), path);
            rejectRequest(request, response, path, HttpServletResponse.SC_UNAUTHORIZED,
                    "UNAUTHENTICATED", "未登录或登录状态已失效，请重新登录");
            return false;
        }

        SysUser user = sysUserMapper.selectCurrentUserById(userId);
        if (user == null) {
            invalidateQuietly(session);
            LOGGER.warn("登录用户不存在：userId={}", userId);
            rejectRequest(request, response, path, HttpServletResponse.SC_UNAUTHORIZED,
                    "UNAUTHENTICATED", "未登录或登录状态已失效，请重新登录");
            return false;
        }
        if (!Integer.valueOf(ACTIVE_STATUS).equals(user.getStatus())) {
            invalidateQuietly(session);
            LOGGER.warn("账号已禁用，拒绝访问：userId={}", userId);
            rejectRequest(request, response, path, HttpServletResponse.SC_FORBIDDEN,
                    "ACCOUNT_DISABLED", "账号已被禁用，无法继续访问");
            return false;
        }

        LoginUser loginUser = LoginUser.fromSysUser(user);
        request.setAttribute(AuthSessionConstants.LOGIN_USER_ATTRIBUTE, loginUser);

        RequireRole requireRole = resolveRequireRole(handler);
        if (requireRole != null && !hasAllowedRole(requireRole, loginUser.getRole())) {
            LOGGER.warn("角色权限不足：userId={}, path={}", userId, path);
            rejectRequest(request, response, path, HttpServletResponse.SC_FORBIDDEN,
                    "FORBIDDEN", "无权限访问该资源");
            return false;
        }
        return true;
    }

    private String resolvePath(HttpServletRequest request) {
        String path = request.getRequestURI();
        String contextPath = request.getContextPath();
        if (contextPath != null && !contextPath.isEmpty() && path.startsWith(contextPath)) {
            return path.substring(contextPath.length());
        }
        return path;
    }

    private boolean isPublicApi(String method, String path) {
        return ("GET".equals(method)
                && ("/api/auth/csrf".equals(path) || "/api/db/counts".equals(path)))
                || ("POST".equals(method)
                && ("/api/auth/login".equals(path)
                || "/api/auth/register".equals(path)
                || "/api/auth/password-reset/code".equals(path)
                || "/api/auth/password-reset".equals(path)));
    }

    private Long readUserId(HttpSession session) {
        if (session == null) {
            return null;
        }
        try {
            Object value = session.getAttribute(AuthSessionConstants.AUTH_USER_ID);
            if (value instanceof Long) {
                return (Long) value;
            }
            return null;
        } catch (IllegalStateException ex) {
            return null;
        }
    }

    private RequireRole resolveRequireRole(Object handler) {
        if (!(handler instanceof HandlerMethod)) {
            return null;
        }
        HandlerMethod handlerMethod = (HandlerMethod) handler;
        RequireRole methodRole = handlerMethod.getMethodAnnotation(RequireRole.class);
        if (methodRole != null) {
            return methodRole;
        }
        return handlerMethod.getBeanType().getAnnotation(RequireRole.class);
    }

    private boolean hasAllowedRole(RequireRole requireRole, Integer role) {
        if (role == null) {
            return false;
        }
        for (int allowedRole : requireRole.value()) {
            if (allowedRole == role.intValue()) {
                return true;
            }
        }
        return false;
    }

    private void invalidateQuietly(HttpSession session) {
        if (session == null) {
            return;
        }
        try {
            session.invalidate();
        } catch (IllegalStateException ignored) {
            // Session 已经失效时无需重复处理。
        }
    }

    private void writeError(HttpServletResponse response, int status, String code, String message)
            throws IOException {
        response.setStatus(status);
        response.setCharacterEncoding("UTF-8");
        response.setContentType("application/json;charset=UTF-8");
        objectMapper.writeValue(response.getWriter(), ApiResponse.fail(code, message));
    }

    private void rejectRequest(HttpServletRequest request, HttpServletResponse response, String path,
                               int status, String code, String message) throws IOException {
        if ("/api".equals(path) || path.startsWith("/api/")) {
            writeError(response, status, code, message);
            return;
        }
        String target = "FORBIDDEN".equals(code) ? "/forbidden" : "/login";
        response.sendRedirect(request.getContextPath() + target);
    }
}
