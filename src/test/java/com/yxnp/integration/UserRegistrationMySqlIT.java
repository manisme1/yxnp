package com.yxnp.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.yxnp.YxnpApplication;
import com.yxnp.security.AuthSessionConstants;
import com.yxnp.security.CsrfTokenManager;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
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
 * 第五阶段第2项用户注册的真实 MySQL 集成测试。
 * 使用真实 Spring Boot、真实 MyBatis、真实 MySQL 5.7.33，数据源固定为
 * 隔离库 yxnp_order_test + yxnp_order_tester（由 @ActiveProfiles("test") 决定）。
 * 每个测试方法由 Spring Test 事务包裹，结束后回滚；不留下注册测试用户。
 */
@SpringBootTest(classes = YxnpApplication.class)
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Import(OrderMySqlIT.IsolationGuardConfig.class)
@Transactional
public class UserRegistrationMySqlIT {

    private static final String TEST_DB = "yxnp_order_test";
    private static final String TESTER = "yxnp_order_tester";
    private static final String USER_PREFIX = "TEST_REG_";
    private static final String RAW_PASSWORD = "Register#2026";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Test
    void registerValidFarmerPersistsBcryptUserAndExistingLoginWorks() throws Exception {
        assertTestDatabaseIdentity();
        int usersBefore = userCount();
        MockHttpSession session = newCsrfSession();
        String username = uniqueUsername("farmer");

        ObjectNode body = registrationBody("  " + username + "  ", RAW_PASSWORD,
                "  测试注册农户  ", 1);
        body.put("phone", " 13900001234 ");
        body.put("email", "  " + username + "@example.com ");

        MvcResult result = mockMvc.perform(post("/api/auth/register")
                        .session(session)
                        .header(CsrfTokenManager.CSRF_HEADER, csrfOf(session))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(body)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.code").value("OK"))
                .andExpect(jsonPath("$.message").value("注册成功"))
                .andExpect(jsonPath("$.data.username").value(username))
                .andExpect(jsonPath("$.data.realName").value("测试注册农户"))
                .andExpect(jsonPath("$.data.role").value(1))
                .andExpect(jsonPath("$.data.roleName").value("农户"))
                .andExpect(jsonPath("$.data.status").value(1))
                .andExpect(jsonPath("$.data.password").doesNotExist())
                .andExpect(jsonPath("$.data.passwordHash").doesNotExist())
                .andReturn();

        JsonNode json = objectMapper.readTree(
                result.getResponse().getContentAsString(StandardCharsets.UTF_8));
        long userId = json.path("data").path("userId").asLong();
        assertThat(userId).isPositive();
        assertThat(result.getResponse().getContentAsString(StandardCharsets.UTF_8))
                .doesNotContain(RAW_PASSWORD)
                .doesNotContain("$2a$");

        Map<String, Object> saved = jdbcTemplate.queryForMap(
                "SELECT username, password, real_name, role, phone, email, status, avatar, "
                        + "create_time, update_time FROM sys_user WHERE id = ?", userId);
        assertThat(saved.get("username")).isEqualTo(username);
        assertThat(saved.get("real_name")).isEqualTo("测试注册农户");
        assertThat(((Number) saved.get("role")).intValue()).isEqualTo(1);
        assertThat(saved.get("phone")).isEqualTo("13900001234");
        assertThat(saved.get("email")).isEqualTo(username + "@example.com");
        assertThat(((Number) saved.get("status")).intValue()).isEqualTo(1);
        assertThat(saved.get("avatar")).isNull();
        assertThat(saved.get("create_time")).isNotNull();
        assertThat(saved.get("update_time")).isNotNull();
        String storedPassword = (String) saved.get("password");
        assertThat(storedPassword).isNotEqualTo(RAW_PASSWORD)
                .startsWith("$2a$10$").hasSize(60);
        assertThat(passwordEncoder.matches(RAW_PASSWORD, storedPassword)).isTrue();
        assertThat(userCount()).isEqualTo(usersBefore + 1);

        assertThat(session.getAttribute(AuthSessionConstants.AUTH_USER_ID)).isNull();
        assertThat(session.getAttribute(AuthSessionConstants.AUTH_LOGIN_TIME)).isNull();
        mockMvc.perform(get("/api/auth/me").session(session))
                .andExpect(status().isUnauthorized());

        ObjectNode loginBody = objectMapper.createObjectNode();
        loginBody.put("username", username);
        loginBody.put("password", RAW_PASSWORD);
        MvcResult loginResult = mockMvc.perform(post("/api/auth/login")
                        .session(session)
                        .header(CsrfTokenManager.CSRF_HEADER, csrfOf(session))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(loginBody)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.userId").value(userId))
                .andExpect(jsonPath("$.data.username").value(username))
                .andExpect(jsonPath("$.data.role").value(1))
                .andReturn();
        assertThat(loginResult.getResponse().getContentAsString(StandardCharsets.UTF_8))
                .doesNotContain(RAW_PASSWORD)
                .doesNotContain("$2a$");
        assertThat(session.getAttribute(AuthSessionConstants.AUTH_USER_ID))
                .isEqualTo(userId);

        // 主动结束测试事务（Spring 默认回滚），确认注册与登录查询所用的真实数据已回滚消失。
        TestTransaction.end();
        assertThat(userCount()).isEqualTo(usersBefore);
        assertThat(jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM sys_user WHERE username = ?", Integer.class, username))
                .isZero();
        assertThat(jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM sys_user WHERE id = ?", Integer.class, userId)).isZero();
    }

    @Test
    void registerBuyerAllowsMissingOptionalFieldsAndIgnoresClientSuppliedStatus() throws Exception {
        assertTestDatabaseIdentity();
        MockHttpSession session = newCsrfSession();
        String username = uniqueUsername("buyer");
        ObjectNode body = registrationBody(username, RAW_PASSWORD, "测试注册采购商", 2);
        body.put("status", 0);
        body.put("id", 99999999L);
        body.remove("phone");
        body.remove("email");

        MvcResult result = mockMvc.perform(post("/api/auth/register")
                        .session(session)
                        .header(CsrfTokenManager.CSRF_HEADER, csrfOf(session))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(body)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.role").value(2))
                .andExpect(jsonPath("$.data.roleName").value("采购商"))
                .andExpect(jsonPath("$.data.status").value(1))
                .andReturn();

        JsonNode json = objectMapper.readTree(
                result.getResponse().getContentAsString(StandardCharsets.UTF_8));
        long userId = json.path("data").path("userId").asLong();
        assertThat(userId).isPositive().isNotEqualTo(99999999L);
        Map<String, Object> saved = jdbcTemplate.queryForMap(
                "SELECT role, phone, email, status FROM sys_user WHERE id = ?", userId);
        assertThat(((Number) saved.get("role")).intValue()).isEqualTo(2);
        assertThat(saved.get("phone")).isNull();
        assertThat(saved.get("email")).isNull();
        assertThat(((Number) saved.get("status")).intValue()).isEqualTo(1);
    }

    @Test
    void duplicateUsernameReturns409AndLeavesExactlyOneRow() throws Exception {
        assertTestDatabaseIdentity();
        MockHttpSession firstSession = newCsrfSession();
        String username = uniqueUsername("duplicate");
        ObjectNode body = registrationBody(username, RAW_PASSWORD, "测试注册重复用户", 1);
        mockMvc.perform(post("/api/auth/register")
                        .session(firstSession)
                        .header(CsrfTokenManager.CSRF_HEADER, csrfOf(firstSession))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(body)))
                .andExpect(status().isCreated());

        MockHttpSession secondSession = newCsrfSession();
        ObjectNode duplicateBody = registrationBody(
                "  " + username.toUpperCase() + "  ", RAW_PASSWORD, "测试注册重复用户", 1);
        MvcResult duplicateResult = mockMvc.perform(post("/api/auth/register")
                        .session(secondSession)
                        .header(CsrfTokenManager.CSRF_HEADER, csrfOf(secondSession))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(duplicateBody)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.code").value("USERNAME_ALREADY_EXISTS"))
                .andExpect(jsonPath("$.message").value("用户名已存在"))
                .andReturn();

        assertThat(jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM sys_user WHERE username = ?", Integer.class, username))
                .isEqualTo(1);
        assertThat(duplicateResult.getResponse().getContentAsString(StandardCharsets.UTF_8))
                .doesNotContain("Duplicate entry")
                .doesNotContain("SQLException");
    }

    @Test
    void adminRoleRegistrationIsRejectedThroughRealHttp() throws Exception {
        assertTestDatabaseIdentity();
        MockHttpSession session = newCsrfSession();
        String username = uniqueUsername("admin");
        ObjectNode body = registrationBody(username, RAW_PASSWORD, "测试注册管理员", 3);

        mockMvc.perform(post("/api/auth/register")
                        .session(session)
                        .header(CsrfTokenManager.CSRF_HEADER, csrfOf(session))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(body)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.code").value("INVALID_REQUEST"))
                .andExpect(jsonPath("$.message").value(
                        "注册角色仅支持 1（农户）或 2（采购商）"));

        assertThat(jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM sys_user WHERE username = ?", Integer.class, username))
                .isZero();
    }

    @Test
    void registrationWithoutCsrfIsRejectedAndCreatesNoUser() throws Exception {
        assertTestDatabaseIdentity();
        MockHttpSession session = newCsrfSession();
        String username = uniqueUsername("nocsrf");
        ObjectNode body = registrationBody(username, RAW_PASSWORD, "测试注册无CSRF", 1);

        mockMvc.perform(post("/api/auth/register")
                        .session(session)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(body)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.code").value("CSRF_INVALID"));

        assertThat(jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM sys_user WHERE username = ?", Integer.class, username))
                .isZero();
    }

    private void assertTestDatabaseIdentity() {
        String database = jdbcTemplate.queryForObject("SELECT DATABASE()", String.class);
        String currentUser = jdbcTemplate.queryForObject("SELECT CURRENT_USER()", String.class);
        assertThat(database).isEqualTo(TEST_DB);
        assertThat(currentUser).isNotNull().startsWith(TESTER + "@");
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

    private String csrfOf(MockHttpSession session) {
        return (String) session.getAttribute(AuthSessionConstants.AUTH_CSRF_TOKEN);
    }

    private ObjectNode registrationBody(String username, String password,
                                         String realName, int role) {
        ObjectNode body = objectMapper.createObjectNode();
        body.put("username", username);
        body.put("password", password);
        body.put("realName", realName);
        body.put("role", role);
        body.put("phone", "13900000000");
        body.put("email", username.trim() + "@example.com");
        return body;
    }

    private String uniqueUsername(String suffix) {
        return USER_PREFIX + suffix + "_"
                + UUID.randomUUID().toString().replace("-", "").substring(0, 12);
    }
}
