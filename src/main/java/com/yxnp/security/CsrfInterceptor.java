package com.yxnp.security;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.yxnp.common.ApiResponse;
import java.io.IOException;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import javax.servlet.http.HttpSession;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerInterceptor;

/**
 * CSRF 校验拦截器，执行顺序为 1，先于 AuthInterceptor。
 * GET、HEAD、OPTIONS 跳过校验；其余方法必须携带正确的 X-CSRF-Token 请求头。
 */
@Component
public class CsrfInterceptor implements HandlerInterceptor {

    private static final Logger LOGGER = LoggerFactory.getLogger(CsrfInterceptor.class);

    private final CsrfTokenManager csrfTokenManager;

    private final ObjectMapper objectMapper;

    public CsrfInterceptor(CsrfTokenManager csrfTokenManager, ObjectMapper objectMapper) {
        this.csrfTokenManager = csrfTokenManager;
        this.objectMapper = objectMapper;
    }

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler)
            throws Exception {
        if (isSafeMethod(request.getMethod())) {
            return true;
        }
        HttpSession session = request.getSession(false);
        if (session == null
                || !csrfTokenManager.matches(session, request.getHeader(CsrfTokenManager.CSRF_HEADER))) {
            LOGGER.warn("CSRF 校验失败：{} {}", request.getMethod(), request.getRequestURI());
            writeError(response, HttpServletResponse.SC_FORBIDDEN,
                    "CSRF_INVALID", "CSRF 校验失败，请刷新页面后重试");
            return false;
        }
        return true;
    }

    private boolean isSafeMethod(String method) {
        return "GET".equals(method) || "HEAD".equals(method) || "OPTIONS".equals(method);
    }

    private void writeError(HttpServletResponse response, int status, String code, String message)
            throws IOException {
        response.setStatus(status);
        response.setCharacterEncoding("UTF-8");
        response.setContentType("application/json;charset=UTF-8");
        objectMapper.writeValue(response.getWriter(), ApiResponse.fail(code, message));
    }
}
