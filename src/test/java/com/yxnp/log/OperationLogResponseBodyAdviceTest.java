package com.yxnp.log;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.yxnp.common.ApiResponse;
import com.yxnp.dto.UserProfileResponse;
import com.yxnp.entity.SysOperationLog;
import com.yxnp.security.AuthSessionConstants;
import com.yxnp.security.LoginUser;
import com.yxnp.service.OperationLogService;
import java.lang.reflect.Method;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.core.MethodParameter;
import org.springframework.http.MediaType;
import org.springframework.http.server.ServletServerHttpRequest;
import org.springframework.http.server.ServletServerHttpResponse;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

/**
 * 验证响应成功判断、身份快照、敏感信息防护以及日志失败隔离。
 */
class OperationLogResponseBodyAdviceTest {

    @Test
    void successfulOperationRecordsAllRequiredFields() throws Exception {
        OperationLogService service = mock(OperationLogService.class);
        OperationLogResponseBodyAdvice advice = new OperationLogResponseBodyAdvice(service);
        LoginUser loginUser = new LoginUser(7L, "farmer01", "农户甲", 1, 1);
        MockHttpServletRequest request = request("POST", "/api/farmer/supplies", "192.0.2.44");
        request.setAttribute(AuthSessionConstants.LOGIN_USER_ATTRIBUTE, loginUser);
        request.setQueryString("token=secret-token&password=plain-secret");
        ApiResponse<Object> body = ApiResponse.ok("操作成功", new Object());

        Object result = advice.beforeBodyWrite(body, parameter("success"), MediaType.APPLICATION_JSON,
                null, new ServletServerHttpRequest(request),
                response(201));

        assertThat(result).isSameAs(body);
        ArgumentCaptor<SysOperationLog> captor = ArgumentCaptor.forClass(SysOperationLog.class);
        verify(service).record(captor.capture());
        SysOperationLog log = captor.getValue();
        assertThat(log.getUserId()).isEqualTo(7L);
        assertThat(log.getUsername()).isEqualTo("farmer01");
        assertThat(log.getRole()).isEqualTo(1);
        assertThat(log.getOperationType()).isEqualTo("TEST_OPERATION");
        assertThat(log.getDescription()).isEqualTo("测试操作");
        assertThat(log.getRequestMethod()).isEqualTo("POST");
        assertThat(log.getRequestPath()).isEqualTo("/api/farmer/supplies");
        assertThat(log.getIp()).isEqualTo("192.0.2.44");
        assertThat(log.getCreateTime()).isNotNull();
    }

    @Test
    void logoutStillUsesIdentityCapturedOnRequestAfterSessionInvalidated() throws Exception {
        OperationLogService service = mock(OperationLogService.class);
        OperationLogResponseBodyAdvice advice = new OperationLogResponseBodyAdvice(service);
        LoginUser loginUser = new LoginUser(9L, "admin01", "管理员", 3, 1);
        MockHttpServletRequest request = request("POST", "/api/auth/logout", "192.0.2.45");
        request.getSession(true).setAttribute(AuthSessionConstants.AUTH_USER_ID, 9L);
        request.setAttribute(AuthSessionConstants.LOGIN_USER_ATTRIBUTE, loginUser);
        request.getSession(false).invalidate();

        advice.beforeBodyWrite(ApiResponse.ok("退出成功"), parameter("success"),
                MediaType.APPLICATION_JSON, null, new ServletServerHttpRequest(request),
                response(200));

        ArgumentCaptor<SysOperationLog> captor = ArgumentCaptor.forClass(SysOperationLog.class);
        verify(service).record(captor.capture());
        SysOperationLog log = captor.getValue();
        assertThat(log.getUserId()).isEqualTo(9L);
        assertThat(log.getUsername()).isEqualTo("admin01");
        assertThat(log.getRole()).isEqualTo(3);
    }

    @Test
    void failedBusinessResponseIsNotRecordedEvenWhenHttpStatusIsOk() throws Exception {
        OperationLogService service = mock(OperationLogService.class);
        OperationLogResponseBodyAdvice advice = new OperationLogResponseBodyAdvice(service);

        advice.beforeBodyWrite(ApiResponse.fail("FAILED", "业务失败"), parameter("success"),
                MediaType.APPLICATION_JSON, null,
                new ServletServerHttpRequest(request("POST", "/api/test", "127.0.0.1")),
                response(200));

        verifyNoInteractions(service);
    }

    @Test
    void successfulBodyWithNonSuccessHttpStatusIsNotRecorded() throws Exception {
        OperationLogService service = mock(OperationLogService.class);
        OperationLogResponseBodyAdvice advice = new OperationLogResponseBodyAdvice(service);

        advice.beforeBodyWrite(ApiResponse.ok("ok"), parameter("success"),
                MediaType.APPLICATION_JSON, null,
                new ServletServerHttpRequest(request("POST", "/api/test", "127.0.0.1")),
                response(400));

        verifyNoInteractions(service);
    }

    @Test
    void successfulBodyWithNonOkCodeIsNotRecorded() throws Exception {
        OperationLogService service = mock(OperationLogService.class);
        OperationLogResponseBodyAdvice advice = new OperationLogResponseBodyAdvice(service);
        @SuppressWarnings("unchecked")
        ApiResponse<Object> body = mock(ApiResponse.class);
        when(body.isSuccess()).thenReturn(true);
        when(body.getCode()).thenReturn("NOT_OK");

        advice.beforeBodyWrite(body, parameter("success"), MediaType.APPLICATION_JSON, null,
                new ServletServerHttpRequest(request("POST", "/api/test", "127.0.0.1")),
                response(200));

        verifyNoInteractions(service);
    }

    @Test
    void loginAndRegisterIdentityCanComeFromTrustedSuccessProfile() throws Exception {
        OperationLogService service = mock(OperationLogService.class);
        OperationLogResponseBodyAdvice advice = new OperationLogResponseBodyAdvice(service);
        UserProfileResponse profile = new UserProfileResponse(8L, "buyer02", "采购商乙",
                2, "采购商", 1, null, null);
        ApiResponse<UserProfileResponse> body = ApiResponse.ok("登录成功", profile);

        advice.beforeBodyWrite(body, parameter("loginSuccess"), MediaType.APPLICATION_JSON, null,
                new ServletServerHttpRequest(request("POST", "/api/auth/login", "10.0.0.8")),
                response(200));

        ArgumentCaptor<SysOperationLog> captor = ArgumentCaptor.forClass(SysOperationLog.class);
        verify(service).record(captor.capture());
        assertThat(captor.getValue().getUserId()).isEqualTo(8L);
        assertThat(captor.getValue().getUsername()).isEqualTo("buyer02");
        assertThat(captor.getValue().getRole()).isEqualTo(2);
    }

    @Test
    void operationWithoutIdentityIsRecordedAsAnonymous() throws Exception {
        OperationLogService service = mock(OperationLogService.class);
        OperationLogResponseBodyAdvice advice = new OperationLogResponseBodyAdvice(service);

        advice.beforeBodyWrite(ApiResponse.ok("ok"), parameter("success"), MediaType.APPLICATION_JSON,
                null, new ServletServerHttpRequest(request("POST", "/api/test", "127.0.0.1")),
                response(200));

        ArgumentCaptor<SysOperationLog> captor = ArgumentCaptor.forClass(SysOperationLog.class);
        verify(service).record(captor.capture());
        assertThat(captor.getValue().getUserId()).isNull();
        assertThat(captor.getValue().getUsername()).isNull();
        assertThat(captor.getValue().getRole()).isNull();
    }

    @Test
    void logWriteFailureIsCaughtAndOriginalBusinessBodyIsReturned() throws Exception {
        OperationLogService service = mock(OperationLogService.class);
        doThrow(new IllegalStateException("日志库不可用")).when(service).record(any(SysOperationLog.class));
        OperationLogResponseBodyAdvice advice = new OperationLogResponseBodyAdvice(service);
        ApiResponse<Object> body = ApiResponse.ok("业务成功");

        Object result = advice.beforeBodyWrite(body, parameter("success"), MediaType.APPLICATION_JSON,
                null, new ServletServerHttpRequest(request("POST", "/api/test", "127.0.0.1")),
                response(200));

        assertThat(result).isSameAs(body);
        verify(service).record(any(SysOperationLog.class));
    }

    @Test
    void sensitiveRequestDataIsNotCopiedIntoOperationLog() throws Exception {
        OperationLogService service = mock(OperationLogService.class);
        OperationLogResponseBodyAdvice advice = new OperationLogResponseBodyAdvice(service);
        MockHttpServletRequest request = request("POST", "/api/test", "127.0.0.1");
        request.setQueryString("password=plain-secret&token=secret-token&csrfToken=csrf-secret");
        request.addHeader("Cookie", "JSESSIONID=session-secret");
        request.addHeader("X-CSRF-Token", "header-csrf-secret");
        request.addParameter("password", "plain-secret");
        request.setContent("{\"password\":\"plain-secret\"}".getBytes("UTF-8"));

        advice.beforeBodyWrite(ApiResponse.ok("ok"), parameter("success"), MediaType.APPLICATION_JSON,
                null, new ServletServerHttpRequest(request), response(200));

        ArgumentCaptor<SysOperationLog> captor = ArgumentCaptor.forClass(SysOperationLog.class);
        verify(service).record(captor.capture());
        SysOperationLog log = captor.getValue();
        assertThat(log.getDescription()).isEqualTo("测试操作");
        assertThat(log.getRequestPath()).isEqualTo("/api/test");
        assertThat(log.getRequestPath()).doesNotContain("secret-token", "plain-secret");
        assertThat(log.getUsername()).isNull();
        assertThat(log.getIp()).isEqualTo("127.0.0.1");
    }

    @Test
    void onlyMethodsAnnotatedWithOperationLogAreSupported() throws Exception {
        OperationLogResponseBodyAdvice advice =
                new OperationLogResponseBodyAdvice(mock(OperationLogService.class));

        assertThat(advice.supports(parameter("success"), null)).isTrue();
        assertThat(advice.supports(parameter("queryOnly"), null)).isFalse();
    }

    private static MockHttpServletRequest request(String method, String path, String remoteAddr) {
        MockHttpServletRequest request = new MockHttpServletRequest(method, path);
        request.setRemoteAddr(remoteAddr);
        return request;
    }

    private static ServletServerHttpResponse response(int status) {
        MockHttpServletResponse response = new MockHttpServletResponse();
        response.setStatus(status);
        return new ServletServerHttpResponse(response);
    }

    private static MethodParameter parameter(String methodName) throws Exception {
        Method method = TestController.class.getDeclaredMethod(methodName);
        return new MethodParameter(method, -1);
    }

    static class TestController {

        @OperationLog(operationType = "TEST_OPERATION", description = "测试操作")
        public ApiResponse<Object> success() {
            return ApiResponse.ok("ok");
        }

        public ApiResponse<Object> queryOnly() {
            return ApiResponse.ok("query");
        }

        @OperationLog(operationType = "TEST_LOGIN", description = "测试登录")
        public ApiResponse<UserProfileResponse> loginSuccess() {
            return ApiResponse.ok(null);
        }
    }
}
