package com.yxnp.integration;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.yxnp.YxnpApplication;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.math.BigDecimal;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.regex.Pattern;
import javax.sql.DataSource;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.MethodOrderer;
import org.junit.jupiter.api.Order;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.junit.jupiter.api.TestMethodOrder;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.fail;

/**
 * 第四阶段第4项：使用真实 Spring Boot、真实 MyBatis、真实 MySQL 5.7.33
 * 和独立测试库 yxnp_order_test 执行订单创建接口验收。
 *
 * 本类不是 Mock 测试：应用数据源固定为 yxnp_order_tester + yxnp_order_test，
 * 每次创建订单都经过真实 HTTP -> 拦截器 -> Controller -> Service -> MyBatis -> MySQL。
 * 仅故障注入测试通过另一个只在测试中使用的 root JDBC 连接管理临时触发器；
 * 应用数据源始终只使用专用测试账号。
 */
@SpringBootTest(classes = YxnpApplication.class,
        webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("test")
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
@Tag("mysql-integration")
@Import(OrderMySqlIT.IsolationGuardConfig.class)
public class OrderMySqlIT {

    private static final String TEST_DB = "yxnp_order_test";
    private static final String TESTER = "yxnp_order_tester";
    private static final String TEST_PREFIX = "TEST_ORDER_";
    private static final String BUYER_USERNAME = "TEST_ORDER_buyer";
    private static final String FARMER_USERNAME = "TEST_ORDER_farmer";
    private static final String ADMIN_USERNAME = "TEST_ORDER_admin";
    private static final long BUYER_ID = 20001L;
    private static final long FARMER_ID = 20002L;
    private static final long NORMAL_SUPPLY_ID = 20001L;
    private static final String NORMAL_SUPPLY_NAME = "TEST_ORDER_红富士苹果";
    private static final String NORMAL_SUPPLY_PRICE = "10.00";
    private static final String NORMAL_SUPPLY_UNIT = "箱";
    private static final String CONTACT_NAME = "TEST_ORDER_测试联系人";
    private static final String CONTACT_PHONE = "19900002001";
    private static final String SHIPPING_ADDRESS = "TEST_ORDER_测试收货地址 100 号";
    private static final String TRIGGER_NAME = "TEST_ORDER_trg_fail_item_insert";
    private static final Pattern ORDER_NO_PATTERN = Pattern.compile("^YXNP[0-9A-F]{28}$");
    private static final String ADMIN_URL =
            "jdbc:mysql://127.0.0.1:3306/yxnp_order_test?useUnicode=true&characterEncoding=UTF-8"
                    + "&serverTimezone=Asia/Shanghai&useSSL=false&allowPublicKeyRetrieval=true";

    @Value("${local.server.port}")
    private int port;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private DataSource dataSource;

    @Autowired
    private ObjectMapper objectMapper;

    private String baseUrl;

    private String loginPassword;

    private String adminPassword;

    private int baselineOrderCount;

    private int baselineItemCount;

    private int baselineMaxOrderId;

    /**
     * 在 Spring 上下文启动阶段、任何测试方法运行之前执行数据库身份断言。
     * 使用专用测试账号后再读取 CURRENT_USER() / DATABASE()，不使用 root 作为应用账号。
     */
    @TestConfiguration
    static class IsolationGuardConfig {

        @Bean
        ApplicationRunner orderMySqlIsolationGuard(JdbcTemplate jdbcTemplate) {
            return args -> {
                String database = jdbcTemplate.queryForObject("SELECT DATABASE()", String.class);
                String currentUser = jdbcTemplate.queryForObject("SELECT CURRENT_USER()", String.class);
                if (!TEST_DB.equals(database)
                        || currentUser == null
                        || !currentUser.startsWith(TESTER + "@")) {
                    throw new IllegalStateException(
                            "拒绝启动订单 MySQL 集成测试：要求 " + TEST_DB + " / " + TESTER
                                    + "，实际 database=" + database + "，current_user=" + currentUser);
                }
                System.out.println("ORDER_IT_STARTUP_GUARD database=" + database
                        + " current_user=" + currentUser);
            };
        }
    }

    @BeforeAll
    void beforeAll() {
        loginPassword = requiredEnv("YXNP_TEST_LOGIN_PASSWORD");
        adminPassword = requiredEnv("YXNP_TEST_ADMIN_PASSWORD");
        baseUrl = "http://127.0.0.1:" + port;

        String database = jdbcTemplate.queryForObject("SELECT DATABASE()", String.class);
        String currentUser = jdbcTemplate.queryForObject("SELECT CURRENT_USER()", String.class);
        assertThat(database).isEqualTo(TEST_DB);
        assertThat(currentUser).isNotNull().startsWith(TESTER + "@");
        System.out.println("ORDER_IT_PRECONDITION database=" + database
                + " current_user=" + currentUser
                + " port=" + port
                + " order_count=" + countOrders()
                + " item_count=" + countItems());
        baselineOrderCount = countOrders();
        baselineItemCount = countItems();
        baselineMaxOrderId = jdbcTemplate.queryForObject(
                "SELECT COALESCE(MAX(id), 0) FROM virtual_order", Integer.class);
        System.out.println("ORDER_IT_BASELINE orders=" + baselineOrderCount
                + " items=" + baselineItemCount + " maxId=" + baselineMaxOrderId);
    }

    @AfterAll
    void afterAll() throws Exception {
        assertThat(adminTriggerCount()).as("临时故障注入触发器必须已经清理").isZero();
        Integer testerConnectionsToOtherDatabases = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM information_schema.PROCESSLIST "
                        + "WHERE USER = ? AND DB IS NOT NULL AND DB <> ?",
                Integer.class, TESTER, TEST_DB);
        System.out.println("ORDER_IT_AFTER_ALL tester_connections_other_db="
                + testerConnectionsToOtherDatabases
                + " tester_connections_total="
                + jdbcTemplate.queryForObject(
                        "SELECT COUNT(*) FROM information_schema.PROCESSLIST WHERE USER = ?",
                        Integer.class, TESTER));
        assertThat(testerConnectionsToOtherDatabases).as("测试账号不得连接到其他数据库").isZero();
        System.out.println("ORDER_IT_AFTER_ALL triggers=" + adminTriggerCount()
                + " orders=" + countOrders()
                + " items=" + countItems());
    }

    // ------------------------------------------------------------------
    // 1. 隔离与结构基线
    // ------------------------------------------------------------------

    @Test
    @Order(1)
    void test01_isolationGrantsAndSchemaAreVerified() throws Exception {
        String database = jdbcTemplate.queryForObject("SELECT DATABASE()", String.class);
        String currentUser = jdbcTemplate.queryForObject("SELECT CURRENT_USER()", String.class);
        String sessionUser = jdbcTemplate.queryForObject("SELECT USER()", String.class);
        System.out.println("ORDER_IT_ISOLATION database=" + database
                + " current_user=" + currentUser
                + " session_user=" + sessionUser);
        assertThat(database).isEqualTo(TEST_DB);
        assertThat(currentUser).isNotNull().startsWith(TESTER + "@");
        assertThat(sessionUser).isNotNull().startsWith(TESTER + "@");

        List<String> grants = jdbcTemplate.queryForList("SHOW GRANTS", String.class);
        boolean permissionGrantSeen = false;
        for (String grant : grants) {
            System.out.println("ORDER_IT_GRANT " + grant);
            assertThat(grant).doesNotContain("GRANT OPTION");
            assertThat(grant).doesNotContain("ON `yxnp`.");
            if (!grant.contains("GRANT USAGE ON *.*")) {
                permissionGrantSeen = true;
                assertThat(grant).contains("ON `yxnp_order_test`");
            }
        }
        assertThat(permissionGrantSeen).isTrue();

        boolean readDemoDatabaseDenied = false;
        try (Connection connection = dataSource.getConnection();
             Statement statement = connection.createStatement();
             ResultSet resultSet = statement.executeQuery("SELECT COUNT(*) FROM yxnp.sys_user")) {
            resultSet.next();
            fail("yxnp_order_tester 意外读取了 yxnp.sys_user，隔离失效");
        } catch (SQLException expected) {
            readDemoDatabaseDenied = true;
            System.out.println("ORDER_IT_READ_YXNP_DENIED errorCode=" + expected.getErrorCode()
                    + " sqlState=" + expected.getSQLState());
        }
        assertThat(readDemoDatabaseDenied).isTrue();

        List<String> tables = jdbcTemplate.queryForList(
                "SELECT TABLE_NAME FROM information_schema.TABLES "
                        + "WHERE TABLE_SCHEMA = ? AND TABLE_TYPE = 'BASE TABLE' ORDER BY TABLE_NAME",
                String.class, TEST_DB);
        assertThat(tables).containsExactly("consult_message", "product_category", "purchase_demand",
                "supply_info", "sys_user", "virtual_order", "virtual_order_item");

        List<Map<String, Object>> tableMeta = jdbcTemplate.queryForList(
                "SELECT TABLE_NAME, ENGINE, TABLE_COLLATION FROM information_schema.TABLES "
                        + "WHERE TABLE_SCHEMA = ? ORDER BY TABLE_NAME", TEST_DB);
        for (Map<String, Object> row : tableMeta) {
            assertThat(row.get("ENGINE")).isEqualTo("InnoDB");
            assertThat(row.get("TABLE_COLLATION")).isEqualTo("utf8mb4_general_ci");
        }
        assertThat(scalar("SELECT COUNT(*) FROM information_schema.COLUMNS WHERE TABLE_SCHEMA = ?",
                TEST_DB)).isEqualTo(81);
        assertThat(scalar("SELECT COUNT(*) FROM information_schema.TABLE_CONSTRAINTS "
                + "WHERE CONSTRAINT_SCHEMA = ? AND CONSTRAINT_TYPE = 'FOREIGN KEY'", TEST_DB)).isEqualTo(12);
        assertThat(scalar("SELECT COUNT(DISTINCT INDEX_NAME) FROM information_schema.STATISTICS "
                + "WHERE TABLE_SCHEMA = ? AND NON_UNIQUE = 0 AND INDEX_NAME <> 'PRIMARY'",
                TEST_DB)).isEqualTo(4);
        assertThat(adminTriggerCount()).isZero();

        assertThat(count("sys_user")).isEqualTo(6);
        assertThat(count("product_category")).isEqualTo(1);
        assertThat(count("supply_info")).isEqualTo(7);
        assertThat(count("purchase_demand")).isZero();
        assertThat(count("consult_message")).isZero();
        System.out.println("ORDER_IT_SCHEMA tables=" + tables.size()
                + " columns=81 foreign_keys=12 unique_indexes=4 triggers=0");
        System.out.println("ORDER_IT_COUNTS sys_user=" + count("sys_user")
                + " product_category=" + count("product_category")
                + " supply_info=" + count("supply_info")
                + " purchase_demand=" + count("purchase_demand")
                + " consult_message=" + count("consult_message")
                + " virtual_order=" + countOrders()
                + " virtual_order_item=" + countItems());
    }

    // ------------------------------------------------------------------
    // 2. 正常创建
    // ------------------------------------------------------------------

    @Test
    @Order(2)
    void test02_normalCreatePersistsOrderAndSingleItem() throws Exception {
        TestSession buyer = login(BUYER_USERNAME);
        int ordersBefore = countOrders();
        int itemsBefore = countItems();
        String key = UUID.randomUUID().toString();

        HttpResult result = http(buyer, "POST", "/api/orders",
                validBody(NORMAL_SUPPLY_ID, "3"), key);
        assertThat(result.status).isEqualTo(201);
        assertThat(result.json.path("success").asBoolean()).isTrue();
        assertThat(result.json.path("code").asText()).isEqualTo("OK");
        assertThat(result.json.path("message").asText()).isEqualTo("订单创建成功");

        JsonNode data = result.json.path("data");
        assertThat(data.path("orderId").asLong()).isPositive();
        assertThat(data.path("orderNo").asText())
                .isEqualTo(expectedOrderNo(BUYER_ID, key))
                .matches(ORDER_NO_PATTERN);
        assertThat(data.path("supplyInfoId").asLong()).isEqualTo(NORMAL_SUPPLY_ID);
        assertThat(data.path("buyerId").asLong()).isEqualTo(BUYER_ID);
        assertThat(data.path("farmerId").asLong()).isEqualTo(FARMER_ID);
        assertThat(data.path("orderAmount").decimalValue()).isEqualByComparingTo("30.00");
        assertThat(data.path("orderStatus").asInt()).isZero();
        assertThat(data.path("payStatus").asInt()).isZero();
        assertThat(data.path("payMethod").asText()).isEqualTo("SIMULATED");
        assertThat(data.path("payTime").isNull()).isTrue();
        assertThat(data.path("contactName").asText()).isEqualTo(CONTACT_NAME);
        assertThat(data.path("contactPhone").asText()).isEqualTo(CONTACT_PHONE);
        assertThat(data.path("shippingAddress").asText()).isEqualTo(SHIPPING_ADDRESS);

        JsonNode item = data.path("item");
        assertThat(item.path("orderId").asLong()).isEqualTo(data.path("orderId").asLong());
        assertThat(item.path("productName").asText()).isEqualTo(NORMAL_SUPPLY_NAME);
        assertThat(item.path("productPrice").decimalValue()).isEqualByComparingTo(NORMAL_SUPPLY_PRICE);
        assertThat(item.path("quantity").decimalValue()).isEqualByComparingTo("3.00");
        assertThat(item.path("unit").asText()).isEqualTo(NORMAL_SUPPLY_UNIT);
        assertThat(item.path("subtotal").decimalValue()).isEqualByComparingTo("30.00");

        assertThat(countOrders()).isEqualTo(ordersBefore + 1);
        assertThat(countItems()).isEqualTo(itemsBefore + 1);
        assertOrderPersisted(data, "3.00");
        System.out.println("ORDER_IT_NORMAL_CREATED orderId=" + data.path("orderId").asLong()
                + " orderNo=" + data.path("orderNo").asText()
                + " quantity=3.00 amount=30.00");
    }

    // ------------------------------------------------------------------
    // 3. 商品有效性
    // ------------------------------------------------------------------

    @Test
    @Order(3)
    void test03_invalidSupplyStatesAreRejectedWithoutWrites() throws Exception {
        TestSession buyer = login(BUYER_USERNAME);
        int ordersBefore = countOrders();
        int itemsBefore = countItems();

        expectCreateFailure(buyer, UUID.randomUUID().toString(),
                validBody(999999L, "2"), 404, "SUPPLY_NOT_FOUND");
        expectCreateFailure(buyer, UUID.randomUUID().toString(),
                validBody(20002L, "2"), 409, "SUPPLY_NOT_AVAILABLE");
        expectCreateFailure(buyer, UUID.randomUUID().toString(),
                validBody(20003L, "2"), 409, "SUPPLY_NOT_AVAILABLE");
        expectCreateFailure(buyer, UUID.randomUUID().toString(),
                validBody(20004L, "2"), 409, "SUPPLY_NOT_AVAILABLE");
        expectCreateFailure(buyer, UUID.randomUUID().toString(),
                validBody(0L, "2"), 400, "INVALID_REQUEST");

        assertThat(countOrders()).isEqualTo(ordersBefore);
        assertThat(countItems()).isEqualTo(itemsBefore);
        System.out.println("ORDER_IT_SUPPLY_REJECTIONS noRowsAdded supplies="
                + "999999/20002/20003/20004/0");
    }

    // ------------------------------------------------------------------
    // 4. 身份、权限与 CSRF
    // ------------------------------------------------------------------

    @Test
    @Order(4)
    void test04_onlyLoggedInBuyerCanCreateAndCsrfIsRequired() throws Exception {
        int ordersBefore = countOrders();
        int itemsBefore = countItems();
        String body = validBody(NORMAL_SUPPLY_ID, "2");

        HttpResult noSession = http(new TestSession(), "POST", "/api/orders", body,
                UUID.randomUUID().toString());
        assertThat(noSession.status).isEqualTo(403);
        assertThat(noSession.json.path("success").asBoolean()).isFalse();
        assertThat(noSession.json.path("code").asText()).isEqualTo("CSRF_INVALID");

        TestSession anonymous = new TestSession();
        getCsrf(anonymous);
        HttpResult anonymousWithCsrf = http(anonymous, "POST", "/api/orders", body,
                UUID.randomUUID().toString());
        assertThat(anonymousWithCsrf.status).isEqualTo(401);
        System.out.println("ORDER_IT_ANON_RESPONSE status=" + anonymousWithCsrf.status
                + " body=" + anonymousWithCsrf.body);
        assertThat(anonymousWithCsrf.json.path("code").asText()).isEqualTo("UNAUTHENTICATED");

        TestSession farmer = login(FARMER_USERNAME);
        HttpResult farmerResult = http(farmer, "POST", "/api/orders",
                validBody(20001L, "2"), UUID.randomUUID().toString());
        assertThat(farmerResult.status).isEqualTo(403);
        assertThat(farmerResult.json.path("code").asText()).isEqualTo("FORBIDDEN");

        TestSession admin = login(ADMIN_USERNAME);
        HttpResult adminResult = http(admin, "POST", "/api/orders",
                validBody(20001L, "2"), UUID.randomUUID().toString());
        assertThat(adminResult.status).isEqualTo(403);
        assertThat(adminResult.json.path("code").asText()).isEqualTo("FORBIDDEN");

        assertThat(countOrders()).isEqualTo(ordersBefore);
        assertThat(countItems()).isEqualTo(itemsBefore);

        TestSession buyer = login(BUYER_USERNAME);
        String savedToken = buyer.csrf;
        buyer.csrf = "invalid-token-for-test";
        HttpResult badCsrf = http(buyer, "POST", "/api/orders", validBody(20001L, "2"),
                UUID.randomUUID().toString());
        assertThat(badCsrf.status).isEqualTo(403);
        assertThat(badCsrf.json.path("code").asText()).isEqualTo("CSRF_INVALID");
        buyer.csrf = savedToken;
        assertThat(countOrders()).isEqualTo(ordersBefore);

        HttpResult buyerResult = http(buyer, "POST", "/api/orders", validBody(20001L, "2"),
                UUID.randomUUID().toString());
        assertThat(buyerResult.status).isEqualTo(201);
        assertThat(buyerResult.json.path("data").path("buyerId").asLong()).isEqualTo(BUYER_ID);
        assertThat(countOrders()).isEqualTo(ordersBefore + 1);
        assertThat(countItems()).isEqualTo(itemsBefore + 1);
        System.out.println("ORDER_IT_AUTH noSession=403 anonymous=401 farmer=403 admin=403 "
                + "badCsrf=403 buyer=201");
    }

    // ------------------------------------------------------------------
    // 5. 数量、精度与金额
    // ------------------------------------------------------------------

    @Test
    @Order(5)
    void test05_quantityValidationAndApprovedDecimalRule() throws Exception {
        TestSession buyer = login(BUYER_USERNAME);
        int ordersBefore = countOrders();
        int itemsBefore = countItems();

        expectCreateFailure(buyer, UUID.randomUUID().toString(),
                validBody(NORMAL_SUPPLY_ID, "0"), 400, "INVALID_REQUEST");
        expectCreateFailure(buyer, UUID.randomUUID().toString(),
                validBody(NORMAL_SUPPLY_ID, "-1"), 400, "INVALID_REQUEST");
        expectCreateFailure(buyer, UUID.randomUUID().toString(),
                validBody(NORMAL_SUPPLY_ID, "1.234"), 400, "INVALID_REQUEST");
        expectCreateFailure(buyer, UUID.randomUUID().toString(),
                validBody(NORMAL_SUPPLY_ID, "100000000.00"), 400, "INVALID_REQUEST");

        ObjectNode nullQuantity = (ObjectNode) objectMapper.readTree(
                validBody(NORMAL_SUPPLY_ID, "1"));
        nullQuantity.putNull("quantity");
        expectCreateFailure(buyer, UUID.randomUUID().toString(),
                objectMapper.writeValueAsString(nullQuantity), 400, "INVALID_REQUEST");

        ObjectNode textQuantity = (ObjectNode) objectMapper.readTree(
                validBody(NORMAL_SUPPLY_ID, "1"));
        textQuantity.put("quantity", "not-a-number");
        expectCreateFailure(buyer, UUID.randomUUID().toString(),
                objectMapper.writeValueAsString(textQuantity), 400, "INVALID_REQUEST");

        assertThat(countOrders()).isEqualTo(ordersBefore);
        assertThat(countItems()).isEqualTo(itemsBefore);

        // 已审核通过的实现允许最多两位小数（quantity DECIMAL(12,2)）。
        // 因此 1.5 是合法业务数量；1.234 才是小数位非法。
        HttpResult fractional = http(buyer, "POST", "/api/orders",
                validBody(NORMAL_SUPPLY_ID, "1.5"), UUID.randomUUID().toString());
        assertThat(fractional.status).isEqualTo(201);
        assertThat(fractional.json.path("data").path("orderAmount").decimalValue())
                .isEqualByComparingTo("15.00");
        assertThat(fractional.json.path("data").path("item").path("quantity").decimalValue())
                .isEqualByComparingTo("1.50");
        assertThat(countOrders()).isEqualTo(ordersBefore + 1);
        assertThat(countItems()).isEqualTo(itemsBefore + 1);
        assertOrderPersisted(fractional.json.path("data"), "1.50");
        System.out.println("ORDER_IT_QUANTITY zero/negative/threeDecimals/tooLarge/null/text=400 "
                + "fractional_1.5=201 amount=15.00");
    }

    @Test
    @Order(6)
    void test06_forgedClientFieldsAreIgnoredAndServerValuesWin() throws Exception {
        TestSession buyer = login(BUYER_USERNAME);
        int ordersBefore = countOrders();
        int itemsBefore = countItems();
        ObjectNode request = (ObjectNode) objectMapper.readTree(
                validBody(NORMAL_SUPPLY_ID, "2"));
        request.put("buyerId", 20003L);
        request.put("farmerId", 20003L);
        request.put("role", 3);
        request.put("status", 1);
        request.put("productName", "FORGED_PRODUCT_NAME");
        request.put("productPrice", new BigDecimal("0.01"));
        request.put("unit", "克");
        request.put("orderAmount", new BigDecimal("0.01"));
        request.put("subtotal", new BigDecimal("0.01"));
        request.put("orderNo", "YXNPFORGED");
        request.put("orderStatus", 4);
        request.put("payStatus", 1);
        request.put("payMethod", "CASH");

        HttpResult result = http(buyer, "POST", "/api/orders",
                objectMapper.writeValueAsString(request), UUID.randomUUID().toString());
        assertThat(result.status).isEqualTo(201);
        JsonNode data = result.json.path("data");
        assertThat(data.path("buyerId").asLong()).isEqualTo(BUYER_ID);
        assertThat(data.path("farmerId").asLong()).isEqualTo(FARMER_ID);
        assertThat(data.path("orderAmount").decimalValue()).isEqualByComparingTo("20.00");
        assertThat(data.path("orderStatus").asInt()).isZero();
        assertThat(data.path("payStatus").asInt()).isZero();
        assertThat(data.path("payMethod").asText()).isEqualTo("SIMULATED");
        assertThat(data.path("orderNo").asText()).matches(ORDER_NO_PATTERN);
        assertThat(data.path("orderNo").asText()).isNotEqualTo("YXNPFORGED");
        assertThat(data.path("item").path("productName").asText()).isEqualTo(NORMAL_SUPPLY_NAME);
        assertThat(data.path("item").path("productPrice").decimalValue()).isEqualByComparingTo("10.00");
        assertThat(data.path("item").path("unit").asText()).isEqualTo("箱");
        assertThat(data.path("item").path("subtotal").decimalValue()).isEqualByComparingTo("20.00");
        assertThat(countOrders()).isEqualTo(ordersBefore + 1);
        assertThat(countItems()).isEqualTo(itemsBefore + 1);
        assertOrderPersisted(data, "2.00");
        System.out.println("ORDER_IT_FORGED_FIELDS ignored buyerId/farmerId/role/status/price/name/total; "
                + "stored buyer=20001 farmer=20002 amount=20.00");
    }

    // ------------------------------------------------------------------
    // 6. 真实 MySQL 触发器故障注入与事务回滚
    // ------------------------------------------------------------------

    @Test
    @Order(7)
    void test07_itemInsertFailureRollsBackWholeOrderTransaction() throws Exception {
        TestSession buyer = login(BUYER_USERNAME);
        int ordersBefore = countOrders();
        int itemsBefore = countItems();
        String key = UUID.randomUUID().toString();
        String expectedOrderNo = expectedOrderNo(BUYER_ID, key);

        try (Connection admin = DriverManager.getConnection(ADMIN_URL, "root", adminPassword)) {
            String adminIdentity = querySingleString(admin, "SELECT CURRENT_USER()");
            System.out.println("ORDER_IT_TRIGGER_ADMIN_IDENTITY " + adminIdentity);
            try (Statement statement = admin.createStatement()) {
                statement.execute("DROP TRIGGER IF EXISTS `" + TRIGGER_NAME + "`");
                statement.execute("CREATE TRIGGER `" + TRIGGER_NAME + "` "
                        + "BEFORE INSERT ON `virtual_order_item` FOR EACH ROW "
                        + "SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'TEST_ORDER_fault_injection'");
            }
            try {
                assertThat(triggerCount(admin)).isEqualTo(1);
                HttpResult result = http(buyer, "POST", "/api/orders",
                        validBody(20005L, "2"), key);
                System.out.println("ORDER_IT_TRIGGER_RESPONSE status=" + result.status
                        + " body=" + result.body);
                assertThat(result.status).isEqualTo(500);
                assertThat(result.json.path("success").asBoolean()).isFalse();
                assertThat(result.json.path("code").asText()).isEqualTo("INTERNAL_ERROR");
                assertThat(result.body).doesNotContain("TEST_ORDER_fault_injection");
                assertThat(result.body).doesNotContain("SQLSTATE");
                assertThat(countOrders()).isEqualTo(ordersBefore);
                assertThat(countItems()).isEqualTo(itemsBefore);
                assertThat(scalar("SELECT COUNT(*) FROM virtual_order WHERE order_no = ?",
                        expectedOrderNo)).isZero();
            } finally {
                try (Statement statement = admin.createStatement()) {
                    statement.execute("DROP TRIGGER IF EXISTS `" + TRIGGER_NAME + "`");
                }
                assertThat(triggerCount(admin)).isZero();
            }
        }
        assertThat(adminTriggerCount()).isZero();
        System.out.println("ORDER_IT_TRIGGER_ROLLBACK orderRowsAdded=0 itemRowsAdded=0 triggerRemoved=true");
    }

    // ------------------------------------------------------------------
    // 7. 幂等
    // ------------------------------------------------------------------

    @Test
    @Order(8)
    void test08_idempotentReplayConflictAndDifferentKey() throws Exception {
        TestSession buyer = login(BUYER_USERNAME);
        int ordersBefore = countOrders();
        int itemsBefore = countItems();
        String key = UUID.randomUUID().toString();
        String body = validBody(NORMAL_SUPPLY_ID, "4");

        HttpResult first = http(buyer, "POST", "/api/orders", body, key);
        assertThat(first.status).isEqualTo(201);
        String orderNo = first.json.path("data").path("orderNo").asText();
        long orderId = first.json.path("data").path("orderId").asLong();
        assertThat(orderNo).isEqualTo(expectedOrderNo(BUYER_ID, key));
        assertThat(countOrders()).isEqualTo(ordersBefore + 1);
        assertThat(countItems()).isEqualTo(itemsBefore + 1);

        HttpResult replay = http(buyer, "POST", "/api/orders", body, key);
        assertThat(replay.status).isEqualTo(200);
        assertThat(replay.json.path("success").asBoolean()).isTrue();
        assertThat(replay.json.path("message").asText()).isEqualTo("订单已创建，返回原订单");
        assertThat(replay.json.path("data").path("orderId").asLong()).isEqualTo(orderId);
        assertThat(replay.json.path("data").path("orderNo").asText()).isEqualTo(orderNo);
        assertThat(countOrders()).isEqualTo(ordersBefore + 1);
        assertThat(countItems()).isEqualTo(itemsBefore + 1);

        HttpResult conflict = http(buyer, "POST", "/api/orders",
                validBody(NORMAL_SUPPLY_ID, "5"), key);
        assertThat(conflict.status).isEqualTo(409);
        assertThat(conflict.json.path("success").asBoolean()).isFalse();
        assertThat(conflict.json.path("code").asText()).isEqualTo("IDEMPOTENCY_CONFLICT");
        assertThat(countOrders()).isEqualTo(ordersBefore + 1);
        assertThat(countItems()).isEqualTo(itemsBefore + 1);

        HttpResult differentKey = http(buyer, "POST", "/api/orders", body,
                UUID.randomUUID().toString());
        assertThat(differentKey.status).isEqualTo(201);
        assertThat(differentKey.json.path("data").path("orderId").asLong()).isNotEqualTo(orderId);
        assertThat(differentKey.json.path("data").path("orderNo").asText()).isNotEqualTo(orderNo);
        assertThat(countOrders()).isEqualTo(ordersBefore + 2);
        assertThat(countItems()).isEqualTo(itemsBefore + 2);
        assertOrderPersisted(first.json.path("data"), "4.00");
        System.out.println("ORDER_IT_IDEMPOTENCY first=201 replay=200 sameOrderId conflict=409 "
                + "differentKey=201");
    }

    @Test
    @Order(9)
    void test09_missingAndMalformedIdempotencyKeysAreRejected() throws Exception {
        TestSession buyer = login(BUYER_USERNAME);
        int ordersBefore = countOrders();
        int itemsBefore = countItems();
        String body = validBody(NORMAL_SUPPLY_ID, "1");

        expectCreateFailure(buyer, null, body, 400, "IDEMPOTENCY_KEY_REQUIRED");
        expectCreateFailure(buyer, "", body, 400, "IDEMPOTENCY_KEY_REQUIRED");
        expectCreateFailure(buyer, "not-a-uuid", body, 400, "IDEMPOTENCY_KEY_REQUIRED");
        expectCreateFailure(buyer, "12345678-1234-1234-1234-12345678901",
                body, 400, "IDEMPOTENCY_KEY_REQUIRED");

        assertThat(countOrders()).isEqualTo(ordersBefore);
        assertThat(countItems()).isEqualTo(itemsBefore);
        System.out.println("ORDER_IT_IDEMPOTENCY_KEY missing/empty/malformed=400 noRowsAdded");
    }

    // ------------------------------------------------------------------
    // 8. 并发
    // ------------------------------------------------------------------

    @Test
    @Order(10)
    void test10_concurrentSameIdempotencyKeyCreatesExactlyOneOrder() throws Exception {
        TestSession buyer = login(BUYER_USERNAME);
        int ordersBefore = countOrders();
        int itemsBefore = countItems();
        String key = UUID.randomUUID().toString();
        String body = validBody(NORMAL_SUPPLY_ID, "6");
        String expectedOrderNo = expectedOrderNo(BUYER_ID, key);

        ExecutorService pool = Executors.newFixedThreadPool(2);
        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);
        List<Future<HttpResult>> futures = new ArrayList<>();
        try {
            for (int i = 0; i < 2; i++) {
                futures.add(pool.submit(() -> {
                    ready.countDown();
                    start.await(20, TimeUnit.SECONDS);
                    return http(buyer, "POST", "/api/orders", body, key);
                }));
            }
            assertThat(ready.await(20, TimeUnit.SECONDS)).isTrue();
            start.countDown();
            List<HttpResult> results = new ArrayList<>();
            for (Future<HttpResult> future : futures) {
                results.add(future.get(60, TimeUnit.SECONDS));
            }
            List<Integer> statuses = new ArrayList<>();
            for (HttpResult result : results) {
                statuses.add(result.status);
                assertThat(result.json.path("success").asBoolean()).isTrue();
                assertThat(result.json.path("data").path("orderNo").asText())
                        .isEqualTo(expectedOrderNo);
                System.out.println("ORDER_IT_CONCURRENT_SAME status=" + result.status
                        + " orderNo=" + result.json.path("data").path("orderNo").asText());
            }
            assertThat(statuses).containsExactlyInAnyOrder(200, 201);
            assertThat(results.get(0).json.path("data").path("orderId").asLong())
                    .isEqualTo(results.get(1).json.path("data").path("orderId").asLong());
            assertThat(countOrders()).isEqualTo(ordersBefore + 1);
            assertThat(countItems()).isEqualTo(itemsBefore + 1);
            assertThat(scalar("SELECT COUNT(*) FROM virtual_order WHERE order_no = ?",
                    expectedOrderNo)).isEqualTo(1);
            assertThat(scalar("SELECT COUNT(*) FROM virtual_order_item i "
                    + "JOIN virtual_order o ON o.id = i.order_id WHERE o.order_no = ?",
                    expectedOrderNo)).isEqualTo(1);
            System.out.println("ORDER_IT_CONCURRENT_SAME_RESULT ordersAdded="
                    + (countOrders() - ordersBefore) + " itemRows="
                    + scalar("SELECT COUNT(*) FROM virtual_order_item i "
                    + "JOIN virtual_order o ON o.id = i.order_id WHERE o.order_no = ?",
                    expectedOrderNo));
        } finally {
            pool.shutdownNow();
        }
    }

    @Test
    @Order(11)
    void test11_concurrentDifferentIdempotencyKeysCreateDistinctOrders() throws Exception {
        TestSession buyer = login(BUYER_USERNAME);
        int ordersBefore = countOrders();
        int itemsBefore = countItems();
        int concurrency = 4;
        List<String> keys = new ArrayList<>();
        for (int i = 0; i < concurrency; i++) {
            keys.add(UUID.randomUUID().toString());
        }
        String body = validBody(NORMAL_SUPPLY_ID, "1");

        ExecutorService pool = Executors.newFixedThreadPool(concurrency);
        CountDownLatch ready = new CountDownLatch(concurrency);
        CountDownLatch start = new CountDownLatch(1);
        List<Future<HttpResult>> futures = new ArrayList<>();
        try {
            for (int i = 0; i < concurrency; i++) {
                final String key = keys.get(i);
                futures.add(pool.submit(() -> {
                    ready.countDown();
                    start.await(20, TimeUnit.SECONDS);
                    return http(buyer, "POST", "/api/orders", body, key);
                }));
            }
            assertThat(ready.await(20, TimeUnit.SECONDS)).isTrue();
            start.countDown();
            Set<String> orderNos = new HashSet<>();
            Set<Long> orderIds = new HashSet<>();
            for (Future<HttpResult> future : futures) {
                HttpResult result = future.get(60, TimeUnit.SECONDS);
                assertThat(result.status).isEqualTo(201);
                assertThat(result.json.path("success").asBoolean()).isTrue();
                String orderNo = result.json.path("data").path("orderNo").asText();
                orderNos.add(orderNo);
                orderIds.add(result.json.path("data").path("orderId").asLong());
                System.out.println("ORDER_IT_CONCURRENT_DIFFERENT status=" + result.status
                        + " orderNo=" + orderNo);
            }
            assertThat(orderNos).hasSize(concurrency);
            assertThat(orderIds).hasSize(concurrency);
            for (String orderNo : orderNos) {
                assertThat(scalar("SELECT COUNT(*) FROM virtual_order WHERE order_no = ?",
                        orderNo)).isEqualTo(1);
            }
            assertThat(countOrders()).isEqualTo(ordersBefore + concurrency);
            assertThat(countItems()).isEqualTo(itemsBefore + concurrency);
            System.out.println("ORDER_IT_CONCURRENT_DIFFERENT_RESULT ordersAdded="
                    + (countOrders() - ordersBefore) + " distinct=" + orderNos.size());
        } finally {
            pool.shutdownNow();
        }
    }

    // ------------------------------------------------------------------
    // 9. 数据完整性
    // ------------------------------------------------------------------

    @Test
    @Order(12)
    void test12_finalDataIntegrityAndDemoSchemaBaseline() throws Exception {
        assertThat(adminTriggerCount()).isZero();
        assertThat(count("sys_user")).isEqualTo(6);
        assertThat(count("product_category")).isEqualTo(1);
        assertThat(count("supply_info")).isEqualTo(7);
        assertThat(count("purchase_demand")).isZero();
        assertThat(count("consult_message")).isZero();
        assertThat(countOrders()).isEqualTo(countItems());

        assertThat(scalar("SELECT COUNT(*) FROM virtual_order o "
                + "LEFT JOIN virtual_order_item i ON i.order_id = o.id WHERE i.id IS NULL")).isZero();
        assertThat(scalar("SELECT COUNT(*) FROM virtual_order_item i "
                + "LEFT JOIN virtual_order o ON o.id = i.order_id WHERE o.id IS NULL")).isZero();
        assertThat(scalar("SELECT COUNT(*) FROM (SELECT order_id FROM virtual_order_item "
                + "GROUP BY order_id HAVING COUNT(*) <> 1) x")).isZero();
        assertThat(scalar("SELECT COUNT(*) FROM virtual_order WHERE id > ? AND (order_status <> 0 "
                + "OR pay_status <> 0 OR pay_method <> 'SIMULATED' OR pay_time IS NOT NULL "
                + "OR buyer_id <> ? OR farmer_id <> ? OR contact_name NOT LIKE ? "
                + "OR contact_phone <> ? OR shipping_address <> ?)",
                baselineMaxOrderId, BUYER_ID, FARMER_ID, TEST_PREFIX + "%", CONTACT_PHONE,
                SHIPPING_ADDRESS)).isZero();
        assertThat(scalar("SELECT COUNT(*) FROM virtual_order o "
                + "JOIN virtual_order_item i ON i.order_id = o.id "
                + "JOIN supply_info s ON s.id = i.supply_info_id "
                + "WHERE o.order_amount <> i.subtotal "
                + "OR i.subtotal <> ROUND(i.product_price * i.quantity, 2) "
                + "OR i.product_name <> s.product_name OR i.unit <> s.unit "
                + "OR i.product_price <> s.price OR i.supply_info_id <> o.supply_info_id "
                + "OR i.quantity <= 0 ")).isZero();
        assertThat(scalar("SELECT COUNT(*) FROM virtual_order WHERE order_no NOT REGEXP ?",
                "^YXNP[0-9A-F]{28}$")).isZero();
        assertThat(scalar("SELECT COUNT(*) FROM virtual_order WHERE CHAR_LENGTH(order_no) <> 32")).isZero();
        assertThat(scalar("SELECT COUNT(*) FROM virtual_order WHERE id > ? "
                        + "AND (buyer_id <> ? OR farmer_id <> ?)",
                baselineMaxOrderId, BUYER_ID, FARMER_ID)).isZero();

        List<String> orderNos = jdbcTemplate.queryForList(
                "SELECT order_no FROM virtual_order ORDER BY id", String.class);
        for (String orderNo : orderNos) {
            assertThat(orderNo).matches(ORDER_NO_PATTERN);
        }

        Integer totalAmount = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM virtual_order WHERE order_amount <= 0", Integer.class);
        assertThat(totalAmount).isZero();
        System.out.println("ORDER_IT_FINAL_INTEGRITY orders=" + countOrders()
                + " items=" + countItems()
                + " orphanOrders=0 orphanItems=0 oneItemPerOrder=true amountMismatch=0 "
                + "snapshotMismatch=0 triggers=0");
    }

    // ------------------------------------------------------------------
    // HTTP / 会话工具
    // ------------------------------------------------------------------

    private TestSession login(String username) throws Exception {
        TestSession session = new TestSession();
        getCsrf(session);
        ObjectNode loginBody = objectMapper.createObjectNode();
        loginBody.put("username", username);
        loginBody.put("password", loginPassword);
        String oldCookie = session.cookie;
        HttpResult login = http(session, "POST", "/api/auth/login",
                objectMapper.writeValueAsString(loginBody), null);
        assertThat(login.status).as("login " + username).isEqualTo(200);
        assertThat(login.json.path("success").asBoolean()).isTrue();
        assertThat(session.cookie).as("登录成功后应轮换 JSESSIONID").isNotNull().isNotEqualTo(oldCookie);
        // 登录成功会轮换 CSRF Token；重新取得登录后的新 Token。
        getCsrf(session);
        return session;
    }

    private void getCsrf(TestSession session) throws Exception {
        HttpResult result = http(session, "GET", "/api/auth/csrf", null, null);
        assertThat(result.status).isEqualTo(200);
        String token = result.json.path("data").path("token").asText();
        assertThat(token).hasSize(43);
        session.csrf = token;
    }

    private HttpResult http(TestSession session, String method, String path,
                            String body, String idempotencyKey) throws Exception {
        HttpURLConnection connection = (HttpURLConnection) new URL(baseUrl + path).openConnection();
        connection.setConnectTimeout(10000);
        connection.setReadTimeout(30000);
        connection.setRequestMethod(method);
        connection.setInstanceFollowRedirects(false);
        connection.setUseCaches(false);
        connection.setRequestProperty("Accept", "application/json");
        if (session != null && session.cookie != null) {
            connection.setRequestProperty("Cookie", session.cookie);
        }
        if (session != null && session.csrf != null) {
            connection.setRequestProperty("X-CSRF-Token", session.csrf);
        }
        if (idempotencyKey != null) {
            connection.setRequestProperty("Idempotency-Key", idempotencyKey);
        }
        if ("POST".equals(method) || body != null) {
            connection.setDoOutput(true);
            connection.setRequestProperty("Content-Type", "application/json;charset=UTF-8");
            byte[] bytes = body == null ? new byte[0] : body.getBytes(StandardCharsets.UTF_8);
            // 不要使用 setFixedLengthStreamingMode：JDK8 HttpURLConnection 在该模式下
            // 遇到 401 时 getErrorStream() 为 null（真实响应体仍由 Spring 正常输出），
            // 导致测试客户端误读成空响应。
            try (OutputStream output = connection.getOutputStream()) {
                output.write(bytes);
            }
        }
        int status = connection.getResponseCode();
        InputStream input = status >= 400 ? connection.getErrorStream() : connection.getInputStream();
        String responseBody = readAll(input);
        if (session != null) {
            for (Map.Entry<String, List<String>> header : connection.getHeaderFields().entrySet()) {
                if (header.getKey() != null && "Set-Cookie".equalsIgnoreCase(header.getKey())) {
                    for (String value : header.getValue()) {
                        session.acceptSetCookie(value);
                    }
                }
            }
        }
        connection.disconnect();

        JsonNode json;
        if (responseBody == null || responseBody.trim().isEmpty()) {
            json = objectMapper.nullNode();
        } else {
            try {
                json = objectMapper.readTree(responseBody);
            } catch (Exception parseError) {
                throw new AssertionError("HTTP 响应不是 JSON，status=" + status
                        + " body=" + responseBody, parseError);
            }
        }
        return new HttpResult(status, responseBody, json);
    }

    private String validBody(long supplyInfoId, String quantity) throws Exception {
        ObjectNode node = objectMapper.createObjectNode();
        node.put("supplyInfoId", supplyInfoId);
        node.put("quantity", new BigDecimal(quantity));
        node.put("contactName", CONTACT_NAME);
        node.put("contactPhone", CONTACT_PHONE);
        node.put("shippingAddress", SHIPPING_ADDRESS);
        return objectMapper.writeValueAsString(node);
    }

    private HttpResult expectCreateFailure(TestSession session, String key, String body,
                                           int expectedStatus, String expectedCode) throws Exception {
        HttpResult result = http(session, "POST", "/api/orders", body, key);
        assertThat(result.status).as("POST /api/orders status").isEqualTo(expectedStatus);
        assertThat(result.json.path("success").asBoolean()).isFalse();
        assertThat(result.json.path("code").asText()).isEqualTo(expectedCode);
        return result;
    }

    private void assertOrderPersisted(JsonNode data, String expectedQuantity) {
        long orderId = data.path("orderId").asLong();
        List<Map<String, Object>> orderRows = jdbcTemplate.queryForList(
                "SELECT * FROM virtual_order WHERE id = ?", orderId);
        assertThat(orderRows).hasSize(1);
        Map<String, Object> order = orderRows.get(0);
        assertThat(order.get("order_no")).isEqualTo(data.path("orderNo").asText());
        assertThat(longValue(order.get("supply_info_id"))).isEqualTo(NORMAL_SUPPLY_ID);
        assertThat(longValue(order.get("buyer_id"))).isEqualTo(BUYER_ID);
        assertThat(longValue(order.get("farmer_id"))).isEqualTo(FARMER_ID);
        assertThat(decimal(order.get("order_amount")))
                .isEqualByComparingTo(decimal(data.path("orderAmount").decimalValue()));
        assertThat(intValue(order.get("order_status"))).isZero();
        assertThat(intValue(order.get("pay_status"))).isZero();
        assertThat(order.get("pay_method")).isEqualTo("SIMULATED");
        assertThat(order.get("pay_time")).isNull();
        assertThat(order.get("ship_time")).isNull();
        assertThat(order.get("receive_time")).isNull();
        assertThat(order.get("contact_name")).isEqualTo(CONTACT_NAME);
        assertThat(order.get("contact_phone")).isEqualTo(CONTACT_PHONE);
        assertThat(order.get("shipping_address")).isEqualTo(SHIPPING_ADDRESS);
        assertThat(order.get("create_time")).isNotNull();
        assertThat(order.get("update_time")).isNotNull();

        List<Map<String, Object>> itemRows = jdbcTemplate.queryForList(
                "SELECT * FROM virtual_order_item WHERE order_id = ?", orderId);
        assertThat(itemRows).hasSize(1);
        Map<String, Object> item = itemRows.get(0);
        assertThat(longValue(item.get("order_id"))).isEqualTo(orderId);
        assertThat(longValue(item.get("supply_info_id"))).isEqualTo(NORMAL_SUPPLY_ID);
        assertThat(item.get("product_name")).isEqualTo(NORMAL_SUPPLY_NAME);
        assertThat(decimal(item.get("product_price"))).isEqualByComparingTo(NORMAL_SUPPLY_PRICE);
        assertThat(decimal(item.get("quantity"))).isEqualByComparingTo(expectedQuantity);
        assertThat(item.get("unit")).isEqualTo(NORMAL_SUPPLY_UNIT);
        BigDecimal productPrice = decimal(item.get("product_price"));
        BigDecimal quantity = decimal(item.get("quantity"));
        BigDecimal subtotal = decimal(item.get("subtotal"));
        assertThat(subtotal).isEqualByComparingTo(productPrice.multiply(quantity));
        assertThat(decimal(order.get("order_amount"))).isEqualByComparingTo(subtotal);
        assertThat(item.get("create_time")).isNotNull();
    }

    private String expectedOrderNo(long buyerId, String key) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(
                    (buyerId + ":" + key.toLowerCase(Locale.ROOT)).getBytes(StandardCharsets.UTF_8));
            StringBuilder builder = new StringBuilder("YXNP");
            char[] hex = "0123456789ABCDEF".toCharArray();
            for (int i = 0; i < 14; i++) {
                int value = digest[i] & 0xFF;
                builder.append(hex[value >>> 4]).append(hex[value & 0x0F]);
            }
            return builder.toString();
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("当前 JDK 不支持 SHA-256", ex);
        }
    }

    private int count(String table) {
        return scalar("SELECT COUNT(*) FROM `" + table + "`");
    }

    private int countOrders() {
        return count("virtual_order");
    }

    private int countItems() {
        return count("virtual_order_item");
    }

    private int triggerCount() {
        return scalar("SELECT COUNT(*) FROM information_schema.TRIGGERS "
                + "WHERE TRIGGER_SCHEMA = ?", TEST_DB);
    }

    private int triggerCount(Connection admin) throws SQLException {
        try (Statement statement = admin.createStatement();
             ResultSet resultSet = statement.executeQuery(
                     "SELECT COUNT(*) FROM information_schema.TRIGGERS "
                             + "WHERE TRIGGER_SCHEMA = 'yxnp_order_test'")) {
            resultSet.next();
            return resultSet.getInt(1);
        }
    }

    private int adminTriggerCount() throws Exception {
        try (Connection admin = DriverManager.getConnection(ADMIN_URL, "root", adminPassword)) {
            return triggerCount(admin);
        }
    }

    private int scalar(String sql, Object... args) {
        Integer value = jdbcTemplate.queryForObject(sql, Integer.class, args);
        return value == null ? 0 : value;
    }

    private static long longValue(Object value) {
        return ((Number) value).longValue();
    }

    private static int intValue(Object value) {
        return ((Number) value).intValue();
    }

    private static BigDecimal decimal(Object value) {
        return value instanceof BigDecimal ? (BigDecimal) value : new BigDecimal(String.valueOf(value));
    }

    private static String requiredEnv(String name) {
        String value = System.getenv(name);
        if (value == null || value.trim().isEmpty()) {
            throw new IllegalStateException("集成测试缺少环境变量 " + name);
        }
        return value;
    }

    private static String readAll(InputStream input) throws Exception {
        if (input == null) {
            return "";
        }
        try (InputStream in = input;
             ByteArrayOutputStream output = new ByteArrayOutputStream()) {
            byte[] buffer = new byte[4096];
            int length;
            while ((length = in.read(buffer)) != -1) {
                output.write(buffer, 0, length);
            }
            return output.toString(StandardCharsets.UTF_8.name());
        }
    }

    private static String querySingleString(Connection connection, String sql) throws SQLException {
        try (Statement statement = connection.createStatement();
             ResultSet resultSet = statement.executeQuery(sql)) {
            resultSet.next();
            return resultSet.getString(1);
        }
    }

    private static final class TestSession {

        private String cookie;

        private String csrf;

        private void acceptSetCookie(String setCookie) {
            String pair = setCookie.split(";", 2)[0].trim();
            if (pair.startsWith("JSESSIONID=")) {
                String value = pair.substring("JSESSIONID=".length());
                cookie = value.isEmpty() ? null : pair;
            }
        }
    }

    private static final class HttpResult {

        private final int status;

        private final String body;

        private final JsonNode json;

        private HttpResult(int status, String body, JsonNode json) {
            this.status = status;
            this.body = body;
            this.json = json;
        }
    }
}
