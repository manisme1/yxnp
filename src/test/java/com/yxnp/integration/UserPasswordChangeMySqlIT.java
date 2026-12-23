package com.yxnp.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.yxnp.YxnpApplication;
import com.yxnp.security.AuthSessionConstants;
import com.yxnp.security.CsrfTokenManager;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.transaction.TestTransaction;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.transaction.annotation.Transactional;

/**
 * 第五阶段第4项修改密码的真实 MySQL 集成测试。
 * 使用真实 Spring Boot、真实 MyBatis、真实 MySQL 5.7.33，数据源固定为
 * 隔离库 yxnp_order_test + yxnp_order_tester（由 @ActiveProfiles("test") 决定）。
 * 每个测试由 Spring Test 事务包裹并回滚；新建的 TEST_PWD_ 用户不会残留。
 */
@SpringBootTest(classes = YxnpApplication.class)
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
public class UserPasswordChangeMySqlIT {

    private static final String TEST_DB = "yxnp_order_test";
    private static final String TESTER = "yxnp_order_tester";
    private static final String USER_PREFIX = "TEST_PWD_";
    private static final String OLD_PASSWORD = "BeforePass#2026";
    private static final String NEW_PASSWORD = "  After Pass#2026  ";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Test
    void changesPasswordPersistsNewBcryptHashAndOldLoginNoLongerWorks() throws Exception {
        assertTestDatabaseIdentity();
        int usersBefore = userCount();
        String username = uniqueUsername("success");
        long userId = insertUser(username, 2);
        Map<String, Object> before = userRow(userId);
        String oldHash = (String) before.get("password");
        assertThat(passwordEncoder.matches(OLD_PASSWORD, oldHash)).isTrue();

        MockHttpSession session = loginAs(username, OLD_PASSWORD);
        MvcResult result = mockMvc.perform(put("/api/auth/password")
                        .session(session)
                        .header(CsrfTokenManager.CSRF_HEADER, csrfOf(session))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                passwordChangeBody(OLD_PASSWORD, NEW_PASSWORD, NEW_PASSWORD))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.code").value("OK"))
                .andExpect(jsonPath("$.message").value("密码修改成功，请重新登录"))
                .andReturn();

        assertThat(session.isInvalid()).isTrue();
        String setCookie = result.getResponse().getHeader("Set-Cookie");
        assertThat(setCookie).isNotNull()
                .contains("JSESSIONID=")
                .contains("Max-Age=0")
                .contains("Path=/")
                .contains("HttpOnly")
                .contains("SameSite=Lax")
                .doesNotContain("Secure");
        assertThat(result.getResponse().getContentAsString(StandardCharsets.UTF_8))
                .doesNotContain(NEW_PASSWORD).doesNotContain("$2a$");

        Map<String, Object> after = userRow(userId);
        String newHash = (String) after.get("password");
        assertThat(newHash).isNotEqualTo(oldHash).isNotEqualTo(NEW_PASSWORD)
                .startsWith("$2a$10$").hasSize(60);
        assertThat(passwordEncoder.matches(NEW_PASSWORD, newHash)).isTrue();
        assertThat(passwordEncoder.matches(NEW_PASSWORD.trim(), newHash)).isFalse();
        assertThat(passwordEncoder.matches(OLD_PASSWORD, newHash)).isFalse();
        assertOnlyFieldsChanged(before, after, "password", "update_time");

        MockHttpSession oldLoginSession = newCsrfSession();
        mockMvc.perform(post("/api/auth/login")
                        .session(oldLoginSession)
                        .header(CsrfTokenManager.CSRF_HEADER, csrfOf(oldLoginSession))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(loginJson(username, OLD_PASSWORD)))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("INVALID_CREDENTIALS"));
        assertThat(oldLoginSession.getAttribute(AuthSessionConstants.AUTH_USER_ID)).isNull();

        MockHttpSession newLoginSession = loginAs(username, NEW_PASSWORD);
        assertThat(newLoginSession.getAttribute(AuthSessionConstants.AUTH_USER_ID))
                .isEqualTo(userId);
        mockMvc.perform(get("/api/auth/me").session(newLoginSession))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.userId").value(userId))
                .andExpect(jsonPath("$.data.username").value(username));

        TestTransaction.end();
        assertThat(userCount()).isEqualTo(usersBefore);
        assertThat(jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM sys_user WHERE id = ?", Integer.class, userId)).isZero();
    }

    @Test
    void wrongOldPasswordReturnsExplicitCodeKeepsSessionAndLeavesHashUnchanged()
            throws Exception {
        assertTestDatabaseIdentity();
        String username = uniqueUsername("wrongold");
        long userId = insertUser(username, 1);
        Map<String, Object> before = userRow(userId);
        MockHttpSession session = loginAs(username, OLD_PASSWORD);
        String oldToken = csrfOf(session);

        MvcResult result = mockMvc.perform(put("/api/auth/password")
                        .session(session)
                        .header(CsrfTokenManager.CSRF_HEADER, oldToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                passwordChangeBody("WrongOldPass#2026",
                                        NEW_PASSWORD, NEW_PASSWORD))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.code").value("INVALID_OLD_PASSWORD"))
                .andExpect(jsonPath("$.message").value("旧密码错误"))
                .andReturn();

        assertThat(session.isInvalid()).isFalse();
        assertThat(session.getAttribute(AuthSessionConstants.AUTH_USER_ID)).isEqualTo(userId);
        assertThat(csrfOf(session)).isEqualTo(oldToken);
        assertThat(result.getResponse().getHeader("Set-Cookie")).isNull();
        assertThat(result.getResponse().getContentAsString(StandardCharsets.UTF_8))
                .doesNotContain("WrongOldPass#2026").doesNotContain("$2a$");
        assertThat(userRow(userId)).isEqualTo(before);

        mockMvc.perform(get("/api/auth/me").session(session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.userId").value(userId));
    }

    @Test
    void mismatchedConfirmationReturns400KeepsSessionAndDoesNotUpdateDatabase()
            throws Exception {
        assertTestDatabaseIdentity();
        String username = uniqueUsername("mismatch");
        long userId = insertUser(username, 2);
        Map<String, Object> before = userRow(userId);
        MockHttpSession session = loginAs(username, OLD_PASSWORD);
        String oldToken = csrfOf(session);

        mockMvc.perform(put("/api/auth/password")
                        .session(session)
                        .header(CsrfTokenManager.CSRF_HEADER, oldToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                passwordChangeBody(OLD_PASSWORD,
                                        NEW_PASSWORD, "DifferentPass#2026"))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.code").value("INVALID_REQUEST"))
                .andExpect(jsonPath("$.message").value("两次输入的新密码不一致"));

        assertThat(session.isInvalid()).isFalse();
        assertThat(session.getAttribute(AuthSessionConstants.AUTH_USER_ID)).isEqualTo(userId);
        assertThat(csrfOf(session)).isEqualTo(oldToken);
        assertThat(userRow(userId)).isEqualTo(before);
    }

    @Test
    void bodyUserIdCannotModifyAnotherUsersPassword() throws Exception {
        assertTestDatabaseIdentity();
        String usernameA = uniqueUsername("self");
        String usernameB = uniqueUsername("other");
        long userIdA = insertUser(usernameA, 2);
        long userIdB = insertUser(usernameB, 1);
        Map<String, Object> beforeA = userRow(userIdA);
        Map<String, Object> beforeB = userRow(userIdB);
        MockHttpSession sessionA = loginAs(usernameA, OLD_PASSWORD);

        ObjectNode body = passwordChangeBody(OLD_PASSWORD, NEW_PASSWORD, NEW_PASSWORD);
        body.put("userId", userIdB);
        body.put("id", userIdB);
        body.put("username", usernameB);
        body.put("password", "hack");
        body.put("role", 3);
        body.put("status", 0);
        body.put("avatar", "hack");

        mockMvc.perform(put("/api/auth/password")
                        .session(sessionA)
                        .header(CsrfTokenManager.CSRF_HEADER, csrfOf(sessionA))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(body)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true));
        assertThat(sessionA.isInvalid()).isTrue();

        Map<String, Object> afterA = userRow(userIdA);
        assertThat(passwordEncoder.matches(NEW_PASSWORD, (String) afterA.get("password")))
                .isTrue();
        assertOnlyFieldsChanged(beforeA, afterA, "password", "update_time");
        assertThat(userRow(userIdB)).isEqualTo(beforeB);
        assertThat(passwordEncoder.matches(OLD_PASSWORD, (String) beforeB.get("password")))
                .isTrue();

        MockHttpSession sessionB = loginAs(usernameB, OLD_PASSWORD);
        assertThat(sessionB.getAttribute(AuthSessionConstants.AUTH_USER_ID)).isEqualTo(userIdB);
    }

    private void assertTestDatabaseIdentity() {
        String database = jdbcTemplate.queryForObject("SELECT DATABASE()", String.class);
        String currentUser = jdbcTemplate.queryForObject("SELECT CURRENT_USER()", String.class);
        assertThat(database).isEqualTo(TEST_DB);
        assertThat(currentUser).isNotNull().startsWith(TESTER + "@");
    }

    private long insertUser(String username, int role) {
        jdbcTemplate.update(
                "INSERT INTO sys_user (username, password, real_name, role, phone, email, status) "
                        + "VALUES (?, ?, ?, ?, ?, ?, 1)",
                username, passwordEncoder.encode(OLD_PASSWORD), "改密测试用户" + role, role,
                "13800000088", username + "@example.com");
        Long id = jdbcTemplate.queryForObject(
                "SELECT id FROM sys_user WHERE username = ?", Long.class, username);
        assertThat(id).isNotNull();
        return id.longValue();
    }

    private Map<String, Object> userRow(long userId) {
        return jdbcTemplate.queryForMap(
                "SELECT id, username, password, real_name, role, phone, email, avatar, status, "
                        + "create_time, update_time FROM sys_user WHERE id = ?", userId);
    }

    private void assertOnlyFieldsChanged(Map<String, Object> before,
                                         Map<String, Object> after,
                                         String... allowed) {
        Set<String> allowedSet = new HashSet<String>(Arrays.asList(allowed));
        assertThat(after.keySet()).isEqualTo(before.keySet());
        for (String key : before.keySet()) {
            if (!allowedSet.contains(key)) {
                assertThat(after.get(key)).as("字段未预期变化: " + key).isEqualTo(before.get(key));
            }
        }
    }

    private ObjectNode passwordChangeBody(String oldPassword, String newPassword,
                                          String confirmPassword) {
        ObjectNode body = objectMapper.createObjectNode();
        body.put("oldPassword", oldPassword);
        body.put("newPassword", newPassword);
        body.put("confirmPassword", confirmPassword);
        return body;
    }

    private String loginJson(String username, String password) throws Exception {
        ObjectNode body = objectMapper.createObjectNode();
        body.put("username", username);
        body.put("password", password);
        return objectMapper.writeValueAsString(body);
    }

    private int userCount() {
        Integer count = jdbcTemplate.queryForObject("SELECT COUNT(*) FROM sys_user", Integer.class);
        return count == null ? -1 : count;
    }

    private MockHttpSession newCsrfSession() throws Exception {
        MvcResult result = mockMvc.perform(get("/api/auth/csrf"))
                .andExpect(status().isOk())
                .andReturn();
        MockHttpSession session = (MockHttpSession) result.getRequest().getSession(false);
        assertThat(session).isNotNull();
        assertThat(csrfOf(session)).isNotBlank();
        return session;
    }

    private MockHttpSession loginAs(String username, String password) throws Exception {
        MockHttpSession session = newCsrfSession();
        String oldToken = csrfOf(session);
        mockMvc.perform(post("/api/auth/login")
                        .session(session)
                        .header(CsrfTokenManager.CSRF_HEADER, oldToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(loginJson(username, password)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true));
        assertThat(session.getAttribute(AuthSessionConstants.AUTH_USER_ID)).isNotNull();
        assertThat(csrfOf(session)).isNotBlank().isNotEqualTo(oldToken);
        return session;
    }

    private String csrfOf(MockHttpSession session) {
        return (String) session.getAttribute(AuthSessionConstants.AUTH_CSRF_TOKEN);
    }

    private String uniqueUsername(String suffix) {
        return USER_PREFIX + suffix + "_"
                + UUID.randomUUID().toString().replace("-", "").substring(0, 8);
    }
}
