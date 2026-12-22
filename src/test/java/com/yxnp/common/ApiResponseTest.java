package com.yxnp.common;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class ApiResponseTest {

    @Test
    void okResponseCarriesDataAndSuccessCode() {
        ApiResponse<String> response = ApiResponse.ok("payload");

        assertThat(response.isSuccess()).isTrue();
        assertThat(response.getCode()).isEqualTo("OK");
        assertThat(response.getMessage()).isEqualTo("操作成功");
        assertThat(response.getData()).isEqualTo("payload");
    }

    @Test
    void failResponseCarriesErrorCodeAndNullData() {
        ApiResponse<String> response = ApiResponse.fail("INVALID_CREDENTIALS", "用户名或密码错误");

        assertThat(response.isSuccess()).isFalse();
        assertThat(response.getCode()).isEqualTo("INVALID_CREDENTIALS");
        assertThat(response.getMessage()).isEqualTo("用户名或密码错误");
        assertThat(response.getData()).isNull();
    }
}
