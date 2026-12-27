package com.yxnp.log;

import com.yxnp.common.ApiResponse;
import com.yxnp.dto.UserProfileResponse;
import com.yxnp.entity.SysOperationLog;
import com.yxnp.security.AuthSessionConstants;
import com.yxnp.security.LoginUser;
import com.yxnp.service.OperationLogService;
import java.time.LocalDateTime;
import javax.servlet.http.HttpServletRequest;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.MethodParameter;
import org.springframework.http.MediaType;
import org.springframework.http.converter.HttpMessageConverter;
import org.springframework.http.server.ServerHttpRequest;
import org.springframework.http.server.ServerHttpResponse;
import org.springframework.http.server.ServletServerHttpRequest;
import org.springframework.http.server.ServletServerHttpResponse;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.servlet.mvc.method.annotation.ResponseBodyAdvice;

/**
 * 在控制器成功返回统一响应后写入被 {@link OperationLog} 标记的操作日志。
 * 日志服务是独立 Bean，写入失败会被单独捕获，不会影响原业务响应。
 */
@ControllerAdvice(basePackages = "com.yxnp.controller")
public class OperationLogResponseBodyAdvice implements ResponseBodyAdvice<Object> {

    private static final Logger LOGGER =
            LoggerFactory.getLogger(OperationLogResponseBodyAdvice.class);

    private static final String SUCCESS_CODE = "OK";

    private final OperationLogService operationLogService;

    public OperationLogResponseBodyAdvice(OperationLogService operationLogService) {
        this.operationLogService = operationLogService;
    }

    @Override
    public boolean supports(MethodParameter returnType,
                            Class<? extends HttpMessageConverter<?>> converterType) {
        return returnType.getMethodAnnotation(OperationLog.class) != null;
    }

    @Override
    public Object beforeBodyWrite(Object body, MethodParameter returnType,
                                  MediaType selectedContentType,
                                  Class<? extends HttpMessageConverter<?>> selectedConverterType,
                                  ServerHttpRequest request, ServerHttpResponse response) {
        OperationLog annotation = returnType.getMethodAnnotation(OperationLog.class);
        if (annotation == null
                || !isSuccessfulBusinessResponse(body)
                || !isSuccessfulHttpResponse(response)
                || !(request instanceof ServletServerHttpRequest)) {
            return body;
        }

        HttpServletRequest servletRequest =
                ((ServletServerHttpRequest) request).getServletRequest();
        try {
            SysOperationLog operationLog = buildLog(annotation, body, servletRequest);
            operationLogService.record(operationLog);
        } catch (Exception ex) {
            LOGGER.error("操作日志记录失败，不影响业务响应｜类型={}｜路径={}",
                    annotation.operationType(), servletRequest.getRequestURI(), ex);
        }
        return body;
    }

    private boolean isSuccessfulBusinessResponse(Object body) {
        if (!(body instanceof ApiResponse)) {
            return false;
        }
        ApiResponse<?> response = (ApiResponse<?>) body;
        return response.isSuccess() && SUCCESS_CODE.equals(response.getCode());
    }

    private boolean isSuccessfulHttpResponse(ServerHttpResponse response) {
        if (!(response instanceof ServletServerHttpResponse)) {
            return false;
        }
        int status = ((ServletServerHttpResponse) response).getServletResponse().getStatus();
        return status >= 200 && status < 300;
    }

    private SysOperationLog buildLog(OperationLog annotation, Object body,
                                     HttpServletRequest request) {
        SysOperationLog operationLog = new SysOperationLog();
        applyIdentity(operationLog, body, request);
        operationLog.setOperationType(annotation.operationType());
        operationLog.setDescription(annotation.description());
        operationLog.setRequestMethod(request.getMethod());
        operationLog.setRequestPath(request.getRequestURI());
        operationLog.setIp(request.getRemoteAddr());
        operationLog.setCreateTime(LocalDateTime.now());
        return operationLog;
    }

    /**
     * 普通接口从认证拦截器放入 request 的 LoginUser 取得身份；
     * 登录、注册接口不经过认证注入，成功响应中的 UserProfileResponse 是服务端生成的账号快照，
     * 可用于记录本次操作身份。无可用身份时保留为空，按匿名操作记录。
     */
    private void applyIdentity(SysOperationLog operationLog, Object body,
                               HttpServletRequest request) {
        Object loginAttribute = request.getAttribute(AuthSessionConstants.LOGIN_USER_ATTRIBUTE);
        if (loginAttribute instanceof LoginUser) {
            LoginUser loginUser = (LoginUser) loginAttribute;
            operationLog.setUserId(loginUser.getUserId());
            operationLog.setUsername(loginUser.getUsername());
            operationLog.setRole(loginUser.getRole());
            return;
        }

        if (body instanceof ApiResponse) {
            Object data = ((ApiResponse<?>) body).getData();
            if (data instanceof UserProfileResponse) {
                UserProfileResponse profile = (UserProfileResponse) data;
                operationLog.setUserId(profile.getUserId());
                operationLog.setUsername(profile.getUsername());
                operationLog.setRole(profile.getRole());
            }
        }
    }
}
