package com.yxnp.dto;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.yxnp.common.ApiResponse;
import com.yxnp.security.LoginUser;
import java.lang.reflect.Field;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;

/**
 * 校验对外用户 DTO 和 LoginUser 不包含密码字段。
 */
class UserProfileResponseTest {

    private final ObjectMapper objectMapper = new ObjectMapper();

    @Test
    void fromLoginUserCopiesOnlySafeFieldsAndRoleName() {
        UserProfileResponse response = UserProfileResponse.from(
                new LoginUser(4L, "buyer01", "林海", 2, 1,
                        "13800138000", "buyer01@example.com"));

        assertThat(response.getUserId()).isEqualTo(4L);
        assertThat(response.getUsername()).isEqualTo("buyer01");
        assertThat(response.getRealName()).isEqualTo("林海");
        assertThat(response.getRole()).isEqualTo(2);
        assertThat(response.getRoleName()).isEqualTo("采购商");
        assertThat(response.getStatus()).isEqualTo(1);
        assertThat(response.getPhone()).isEqualTo("13800138000");
        assertThat(response.getEmail()).isEqualTo("buyer01@example.com");
    }

    @Test
    void serializedResponsesNeverContainPasswordOrBcryptHash() throws Exception {
        LoginUser loginUser = new LoginUser(4L, "buyer01", "林海", 2, 1,
                "13800138000", "buyer01@example.com");
        UserProfileResponse profile = UserProfileResponse.from(loginUser);

        String profileJson = objectMapper.writeValueAsString(ApiResponse.ok(profile));
        String loginUserJson = objectMapper.writeValueAsString(loginUser);

        assertThat(profileJson.toLowerCase(Locale.ROOT)).doesNotContain("password");
        assertThat(loginUserJson.toLowerCase(Locale.ROOT)).doesNotContain("password");
        assertThat(profileJson).doesNotContain("$2a$").doesNotContain("$2b$").doesNotContain("$2y$");
        assertThat(loginUserJson).doesNotContain("$2a$").doesNotContain("$2b$").doesNotContain("$2y$");
        assertThat(profileJson).contains("\"phone\":\"13800138000\"")
                .contains("\"email\":\"buyer01@example.com\"");
    }

    @Test
    void loginUserAndResponseHaveNoDeclaredPasswordFields() {
        List<String> loginUserFields = Arrays.stream(LoginUser.class.getDeclaredFields())
                .map(Field::getName)
                .collect(Collectors.toList());
        List<String> responseFields = Arrays.stream(UserProfileResponse.class.getDeclaredFields())
                .map(Field::getName)
                .collect(Collectors.toList());

        assertThat(loginUserFields).doesNotContain("password", "passwordHash");
        assertThat(responseFields).doesNotContain("password", "passwordHash");
        assertThat(loginUserFields).contains("phone", "email");
        assertThat(responseFields).contains("phone", "email");
    }
}
