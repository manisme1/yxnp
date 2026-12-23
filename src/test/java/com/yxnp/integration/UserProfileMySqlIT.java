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
import java.sql.Timestamp;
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
 * 第五阶段第3项个人资料修改的真实 MySQL 集成测试。
 * 使用真实 Spring Boot、真实 MyBatis、真实 MySQL 5.7.33，数据源固定为
 * 隔离库 yxnp_order_test + yxnp_order_tester（由 @ActiveProfiles("test") 决定）。
 * 每个测试由 Spring Test 事务包裹并回滚；新建的 TEST_PROFILE_ 用户不会残留。
 */
@SpringBootTest(classes = YxnpApplication.class)
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
public class UserProfileMySqlIT {

    private static final String TEST_DB = "yxnp_order_test";
    private static final String TESTER = "yxnp_order_tester";
    private static final String USER_PREFIX = "TEST_PROFILE_";
    private static final String RAW_PASSWORD = "Profile#2026";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Test
    void updatesOwnProfilePersistsTrimmedValuesAndMeReturnsLatest() throws Exception {
        assertTestDatabaseIdentity();
        int usersBefore = userCount();
        String username = uniqueUsername("success");
        long userId = insertUser(username, 2, "原姓名", "13800000000", "old@example.com");
        jdbcTemplate.update(
                "UPDATE sys_user SET update_time = '2021-01-02 03:04:05' WHERE id = ?", userId);
        Map<String, Object> before = profileRow(userId);

        MockHttpSession session = loginAs(username);
        ObjectNode body = profileBody("  新姓名  ");
        body.put("phone", " 13900001111 ");
        body.put("email", "  new@example.com  ");

        mockMvc.perform(put("/api/auth/profile")
                        .session(session)
                        .header(CsrfTokenManager.CSRF_HEADER, csrfOf(session))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(body)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.message").value("个人资料修改成功"))
                .andExpect(jsonPath("$.data.userId").value(userId))
                .andExpect(jsonPath("$.data.realName").value("新姓名"))
                .andExpect(jsonPath("$.data.phone").value("13900001111"))
                .andExpect(jsonPath("$.data.email").value("new@example.com"));

        Map<String, Object> after = profileRow(userId);
        assertThat(after.get("real_name")).isEqualTo("新姓名");
        assertThat(after.get("phone")).isEqualTo("13900001111");
        assertThat(after.get("email")).isEqualTo("new@example.com");
        assertThat(after.get("update_time")).isNotEqualTo(before.get("update_time"));
        assertThat(after.get("update_time")).isNotEqualTo(
                Timestamp.valueOf("2021-01-02 03:04:05"));
        assertOnlyFieldsChanged(before, after, "real_name", "phone", "email", "update_time");

        mockMvc.perform(get("/api/auth/me").session(session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.userId").value(userId))
                .andExpect(jsonPath("$.data.realName").value("新姓名"))
                .andExpect(jsonPath("$.data.phone").value("13900001111"))
                .andExpect(jsonPath("$.data.email").value("new@example.com"));

        TestTransaction.end();
        assertThat(userCount()).isEqualTo(usersBefore);
        assertThat(jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM sys_user WHERE id = ?", Integer.class, userId)).isZero();
    }

    @Test
    void missingNullOrBlankPhoneAndEmailAreStoredAsNull() throws Exception {
        assertTestDatabaseIdentity();
        String[] modes = {"missing", "null", "empty", "blank"};
        for (String mode : modes) {
            String username = uniqueUsername("clear_" + mode);
            long userId = insertUser(username, 1, "清空测试", "13800000001", "clear@example.com");
            MockHttpSession session = loginAs(username);
            ObjectNode body = profileBody("清空后的姓名");
            if ("missing".equals(mode)) {
                body.remove("phone");
                body.remove("email");
            } else if ("null".equals(mode)) {
                body.putNull("phone");
                body.putNull("email");
            } else if ("empty".equals(mode)) {
                body.put("phone", "");
                body.put("email", "");
            } else {
                body.put("phone", "   ");
                body.put("email", "\t ");
            }

            mockMvc.perform(put("/api/auth/profile")
                            .session(session)
                            .header(CsrfTokenManager.CSRF_HEADER, csrfOf(session))
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(body)))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.success").value(true))
                    .andExpect(jsonPath("$.data.realName").value("清空后的姓名"));

            Map<String, Object> saved = jdbcTemplate.queryForMap(
                    "SELECT phone, email, status FROM sys_user WHERE id = ?", userId);
            assertThat(saved.get("phone")).as("phone mode=" + mode).isNull();
            assertThat(saved.get("email")).as("email mode=" + mode).isNull();
            assertThat(((Number) saved.get("status")).intValue()).isEqualTo(1);
        }
    }

    @Test
    void bodyUserIdCannotModifyAnotherUsersProfile() throws Exception {
        assertTestDatabaseIdentity();
        String usernameA = uniqueUsername("self");
        String usernameB = uniqueUsername("other");
        long userIdA = insertUser(usernameA, 2, "用户A原名", "13800000011", "a@example.com");
        long userIdB = insertUser(usernameB, 2, "用户B原名", "13800000022", "b@example.com");
        Map<String, Object> beforeB = profileRow(userIdB);
        MockHttpSession sessionA = loginAs(usernameA);

        ObjectNode body = profileBody("用户A新名");
        body.put("phone", "13900001111");
        body.put("email", "newa@example.com");
        body.put("userId", userIdB);
        body.put("id", userIdB);
        body.put("username", usernameB);
        body.put("password", "hack");
        body.put("role", 3);
        body.put("status", 0);
        body.put("avatar", "hack");

        mockMvc.perform(put("/api/auth/profile")
                        .session(sessionA)
                        .header(CsrfTokenManager.CSRF_HEADER, csrfOf(sessionA))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(body)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.userId").value(userIdA))
                .andExpect(jsonPath("$.data.username").value(usernameA))
                .andExpect(jsonPath("$.data.realName").value("用户A新名"));

        Map<String, Object> afterA = profileRow(userIdA);
        assertThat(afterA.get("real_name")).isEqualTo("用户A新名");
        assertThat(afterA.get("phone")).isEqualTo("13900001111");
        assertThat(afterA.get("email")).isEqualTo("newa@example.com");
        Map<String, Object> afterB = profileRow(userIdB);
        assertThat(afterB).isEqualTo(beforeB);
    }

    @Test
    void allThreeRolesCanUpdateTheirOwnProfile() throws Exception {
        assertTestDatabaseIdentity();
        for (int role = 1; role <= 3; role++) {
            String username = uniqueUsername("role" + role);
            long userId = insertUser(username, role, "原角色姓名", "13800000033", "role@example.com");
            MockHttpSession session = loginAs(username);
            ObjectNode body = profileBody("角色" + role + "新姓名");
            body.put("phone", "1390000222" + role);
            body.put("email", "role" + role + "_new@example.com");

            mockMvc.perform(put("/api/auth/profile")
                            .session(session)
                            .header(CsrfTokenManager.CSRF_HEADER, csrfOf(session))
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(body)))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.data.userId").value(userId))
                    .andExpect(jsonPath("$.data.role").value(role))
                    .andExpect(jsonPath("$.data.realName").value("角色" + role + "新姓名"));

            Map<String, Object> saved = jdbcTemplate.queryForMap(
                    "SELECT real_name, phone, email, role, status FROM sys_user WHERE id = ?",
                    userId);
            assertThat(saved.get("real_name")).isEqualTo("角色" + role + "新姓名");
            assertThat(((Number) saved.get("role")).intValue()).isEqualTo(role);
            assertThat(((Number) saved.get("status")).intValue()).isEqualTo(1);
        }
    }

    @Test
    void loginAndCsrfAreRequiredAndRejectedRequestsDoNotModifyDatabase() throws Exception {
        assertTestDatabaseIdentity();
        String username = uniqueUsername("guard");
        long userId = insertUser(username, 2, "受保护姓名", "13800000044", "guard@example.com");
        Map<String, Object> before = profileRow(userId);
        ObjectNode body = profileBody("非法修改姓名");

        MockHttpSession anonymousSession = newCsrfSession();
        mockMvc.perform(put("/api/auth/profile")
                        .session(anonymousSession)
                        .header(CsrfTokenManager.CSRF_HEADER, csrfOf(anonymousSession))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(body)))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHENTICATED"));

        MockHttpSession loggedIn = loginAs(username);
        mockMvc.perform(put("/api/auth/profile")
                        .session(loggedIn)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(body)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("CSRF_INVALID"));

        mockMvc.perform(put("/api/auth/profile")
                        .session(loggedIn)
                        .header(CsrfTokenManager.CSRF_HEADER, csrfOf(loggedIn) + "x")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(body)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("CSRF_INVALID"));

        assertThat(profileRow(userId)).isEqualTo(before);
    }

    private void assertTestDatabaseIdentity() {
        String database = jdbcTemplate.queryForObject("SELECT DATABASE()", String.class);
        String currentUser = jdbcTemplate.queryForObject("SELECT CURRENT_USER()", String.class);
        assertThat(database).isEqualTo(TEST_DB);
        assertThat(currentUser).isNotNull().startsWith(TESTER + "@");
    }

    private long insertUser(String username, int role, String realName,
                            String phone, String email) {
        jdbcTemplate.update(
                "INSERT INTO sys_user (username, password, real_name, role, phone, email, status) "
                        + "VALUES (?, ?, ?, ?, ?, ?, 1)",
                username, passwordEncoder.encode(RAW_PASSWORD), realName, role, phone, email);
        Long id = jdbcTemplate.queryForObject(
                "SELECT id FROM sys_user WHERE username = ?", Long.class, username);
        assertThat(id).isNotNull();
        return id.longValue();
    }

    private Map<String, Object> profileRow(long userId) {
        return jdbcTemplate.queryForMap(
                "SELECT username, password, real_name, role, phone, email, avatar, status, "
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

    private int userCount() {
        Integer count = jdbcTemplate.queryForObject("SELECT COUNT(*) FROM sys_user", Integer.class);
        return count == null ? -1 : count;
    }

    private ObjectNode profileBody(String realName) {
        ObjectNode body = objectMapper.createObjectNode();
        body.put("realName", realName);
        return body;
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

    private MockHttpSession loginAs(String username) throws Exception {
        MockHttpSession session = newCsrfSession();
        String oldToken = csrfOf(session);
        ObjectNode loginBody = objectMapper.createObjectNode();
        loginBody.put("username", username);
        loginBody.put("password", RAW_PASSWORD);
        mockMvc.perform(post("/api/auth/login")
                        .session(session)
                        .header(CsrfTokenManager.CSRF_HEADER, oldToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(loginBody)))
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
