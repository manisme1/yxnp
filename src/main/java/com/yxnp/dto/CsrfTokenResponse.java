package com.yxnp.dto;

/**
 * CSRF Token 响应 DTO，只返回 Token，不包含 Session ID。
 */
public class CsrfTokenResponse {

    private final String token;

    public CsrfTokenResponse(String token) {
        this.token = token;
    }

    public String getToken() {
        return token;
    }
}
