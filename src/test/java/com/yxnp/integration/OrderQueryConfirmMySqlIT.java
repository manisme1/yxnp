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
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.regex.Pattern;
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
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 第四阶段第5项：订单查询、详情、农户确认真实 MySQL 集成验收。
 *
 * 全部业务请求都经过真实 Spring Boot + Session 鉴权 + CSRF + Controller + Service
 * + MyBatis + MySQL 5.7.33。应用数据源只能是 yxnp_order_tester / yxnp_order_test。
 * 本类只通过现有订单创建接口准备新的测试订单，不接触原始 62 条历史订单，
 * 也不对 yxnp 执行写操作。禁用用户场景的 status=0 只在 test06 中临时作用于
 * 专用测试用户 TEST_ORDER_farmer_disable，并在 finally 中恢复为 1。
 */
@SpringBootTest(classes = YxnpApplication.class,
        webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("test")
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
@Tag("mysql-integration")
@Import(OrderMySqlIT.IsolationGuardConfig.class)
public class OrderQueryConfirmMySqlIT {

    private static final String TEST_DB = "yxnp_order_test";
    private static final String TESTER = "yxnp_order_tester";

    private static final String BUYER1_USERNAME = "TEST_ORDER_buyer";
    private static final String BUYER2_USERNAME = "TEST_ORDER_buyer2";
    private static final String FARMER1_USERNAME = "TEST_ORDER_farmer";
    private static final String FARMER2_USERNAME = "TEST_ORDER_farmer2";
    private static final String ADMIN_USERNAME = "TEST_ORDER_admin";
    private static final String DISABLED_FARMER_USERNAME = "TEST_ORDER_farmer_disable";

    private static final long BUYER1_ID = 20001L;
    private static final long FARMER1_ID = 20002L;
    private static final long ADMIN_ID = 20003L;
    private static final long BUYER2_ID = 20004L;
    private static final long FARMER2_ID = 20005L;
    private static final long DISABLED_FARMER_ID = 20006L;

    private static final long SUPPLY_FARMER1_ID = 20001L;
    private static final long SUPPLY_FARMER2_ID = 20006L;
    private static final long SUPPLY_DISABLED_FARMER_ID = 20007L;
    private static final String SUPPLY_FARMER2_NAME = "TEST_ORDER_二号农户商品";
    private static final String SUPPLY_FARMER2_UNIT = "箱";
    private static final String SUPPLY_DISABLED_FARMER_NAME = "TEST_ORDER_禁用场景商品";

    private static final String CONTACT_NAME = "TEST_ORDER_查询确认联系人";
    private static final String CONTACT_PHONE = "19900002002";
    private static final String SHIPPING_ADDRESS = "TEST_ORDER_查询确认收货地址 200 号";
    private static final Pattern ORDER_NO_PATTERN = Pattern.compile("^YXNP[0-9A-F]{28}$");
    private static final BigDecimal HISTORICAL_62_AMOUNT = new BigDecimal("1510.00");
    private static final BigDecimal NEW_ORDERS_AMOUNT = new BigDecimal("127.00");
    private static final int HISTORICAL_62_MAX_ID = 70;

    @Value("${local.server.port}")
    private int port;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private ObjectMapper objectMapper;

    private String baseUrl;
    private String loginPassword;

    private int baselineOrderCount;
    private int baselineItemCount;
    private int baselineMaxOrderId;
    private BigDecimal baselineOrderAmount;

    private List<Map<String, Object>> baselineOrderRows;

    private List<Map<String, Object>> baselineItemRows;

    private final List<Long> newOrderIds = new ArrayList<>();
    private long buyer2Order1Id;
    private long buyer2Order2Id;
    private long farmer1OrderId;
    private long confirmTargetId;
    private long nonPendingOrderId;
    private long disabledOrderId;
    private long concurrentSameId;
    private long concurrentDiff1Id;
    private long concurrentDiff2Id;

    @BeforeAll
    void beforeAll() {
        loginPassword = requiredEnv("YXNP_TEST_LOGIN_PASSWORD");
        baseUrl = "http://127.0.0.1:" + port;

        String database = jdbcTemplate.queryForObject("SELECT DATABASE()", String.class);
        String currentUser = jdbcTemplate.queryForObject("SELECT CURRENT_USER()", String.class);
        assertThat(database).isEqualTo(TEST_DB);
        assertThat(currentUser).isNotNull().startsWith(TESTER + "@");

        baselineOrderCount = countOrders();
        baselineItemCount = countItems();
        baselineMaxOrderId = jdbcTemplate.queryForObject(
                "SELECT COALESCE(MAX(id), 0) FROM virtual_order", Integer.class);
        baselineOrderAmount = sumAllOrderAmounts();
        assertThat(scalar("SELECT COUNT(*) FROM virtual_order WHERE id <= ?",
                baselineMaxOrderId)).isEqualTo(baselineOrderCount);
        baselineOrderRows = jdbcTemplate.queryForList(
                "SELECT * FROM virtual_order WHERE id <= ? ORDER BY id", baselineMaxOrderId);
        baselineItemRows = jdbcTemplate.queryForList(
                "SELECT * FROM virtual_order_item WHERE order_id <= ? ORDER BY id",
                baselineMaxOrderId);
        System.out.println("ORDER_QCI_PRECONDITION database=" + database
                + " current_user=" + currentUser + " port=" + port
                + " baselineOrders=" + baselineOrderCount
                + " baselineItems=" + baselineItemCount
                + " baselineMaxId=" + baselineMaxOrderId
                + " baselineAmount=" + baselineOrderAmount);
    }

    @AfterAll
    void afterAll() {
        assertThat(scalar("SELECT COUNT(*) FROM information_schema.TRIGGERS "
                + "WHERE TRIGGER_SCHEMA = ?", TEST_DB))
                .as("测试库不得遗留临时故障注入触发器").isZero();
        Integer testerConnectionsToOtherDatabases = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM information_schema.PROCESSLIST "
                        + "WHERE USER = ? AND DB IS NOT NULL AND DB <> ?",
                Integer.class, TESTER, TEST_DB);
        assertThat(testerConnectionsToOtherDatabases).as("测试账号不得连接其他数据库").isZero();
        System.out.println("ORDER_QCI_AFTER_ALL triggers=0 tester_connections_other_db=0"
                + " orders=" + countOrders() + " items=" + countItems()
                + " amount=" + sumAllOrderAmounts());
    }

    // ------------------------------------------------------------------
    // 1. 环境、权限隔离与夹具
    // ------------------------------------------------------------------

    @Test
    @Order(1)
    void test01_isolationAndFixturesAreVerified() {
        String database = jdbcTemplate.queryForObject("SELECT DATABASE()", String.class);
        String currentUser = jdbcTemplate.queryForObject("SELECT CURRENT_USER()", String.class);
        String sessionUser = jdbcTemplate.queryForObject("SELECT USER()", String.class);
        assertThat(database).isEqualTo(TEST_DB);
        assertThat(currentUser).isNotNull().startsWith(TESTER + "@");
        assertThat(sessionUser).isNotNull().startsWith(TESTER + "@");

        List<String> grants = jdbcTemplate.queryForList("SHOW GRANTS", String.class);
        String joinedGrants = String.join("\n", grants);
        assertThat(joinedGrants).contains("yxnp_order_test");
        assertThat(joinedGrants).doesNotContain("`yxnp`.*");
        assertThat(joinedGrants).doesNotContainIgnoringCase("GRANT OPTION");

        boolean yxnpReadDenied = false;
        try {
            jdbcTemplate.queryForObject("SELECT COUNT(*) FROM yxnp.sys_user", Integer.class);
        } catch (DataAccessException expected) {
            yxnpReadDenied = true;
            assertThat(String.valueOf(expected.getMostSpecificCause().getMessage()))
                    .containsIgnoringCase("denied");
        }
        assertThat(yxnpReadDenied).as("专用测试账号必须无法读取 yxnp").isTrue();

        assertThat(count("sys_user")).isEqualTo(6);
        assertThat(count("product_category")).isEqualTo(1);
        assertThat(count("supply_info")).isEqualTo(7);
        assertThat(count("virtual_order")).isEqualTo(baselineOrderCount);
        assertThat(count("virtual_order_item")).isEqualTo(baselineItemCount);

        assertThat(scalar("SELECT COUNT(*) FROM sys_user WHERE id = ? AND username = ? "
                + "AND role = 2 AND status = 1", BUYER2_ID, BUYER2_USERNAME)).isEqualTo(1);
        assertThat(scalar("SELECT COUNT(*) FROM sys_user WHERE id = ? AND username = ? "
                + "AND role = 1 AND status = 1", FARMER2_ID, FARMER2_USERNAME)).isEqualTo(1);
        assertThat(scalar("SELECT COUNT(*) FROM sys_user WHERE id = ? AND username = ? "
                + "AND role = 1 AND status = 1", DISABLED_FARMER_ID, DISABLED_FARMER_USERNAME)).isEqualTo(1);
        assertThat(scalar("SELECT COUNT(*) FROM supply_info WHERE id = ? AND product_name = ? "
                        + "AND price = ? AND unit = ? AND farmer_id = ? AND audit_status = 1 AND shelf_status = 1",
                SUPPLY_FARMER2_ID, SUPPLY_FARMER2_NAME, new BigDecimal("12.00"),
                SUPPLY_FARMER2_UNIT, FARMER2_ID)).isEqualTo(1);
        assertThat(scalar("SELECT COUNT(*) FROM supply_info WHERE id = ? AND product_name = ? "
                        + "AND price = ? AND unit = '袋' AND farmer_id = ? AND audit_status = 1 AND shelf_status = 1",
                SUPPLY_DISABLED_FARMER_ID, SUPPLY_DISABLED_FARMER_NAME,
                new BigDecimal("7.00"), DISABLED_FARMER_ID)).isEqualTo(1);

        assertThat(scalar("SELECT COUNT(*) FROM virtual_order WHERE id <= ?",
                HISTORICAL_62_MAX_ID)).isEqualTo(62);
        assertThat(jdbcTemplate.queryForObject("SELECT COALESCE(SUM(order_amount), 0) FROM virtual_order "
                + "WHERE id <= ?", BigDecimal.class, HISTORICAL_62_MAX_ID))
                .isEqualByComparingTo(HISTORICAL_62_AMOUNT);
        assertThat(scalar("SELECT COUNT(*) FROM virtual_order WHERE id <= ? "
                + "AND (order_status <> 0 OR pay_status <> 0 OR pay_time IS NOT NULL)",
                HISTORICAL_62_MAX_ID)).isZero();
        assertThat(scalar("SELECT COUNT(*) FROM virtual_order WHERE id <= ? "
                + "AND (buyer_id <> ? OR farmer_id <> ?)", HISTORICAL_62_MAX_ID,
                BUYER1_ID, FARMER1_ID)).isZero();

        System.out.println("ORDER_QCI_ISOLATION database=" + database
                + " current_user=" + currentUser + " session_user=" + sessionUser
                + " yxnp_read_denied=true yxnp_grant_absent=true"
                + " sys_user=6 supply_info=7 original62=62 original62_amount=1510.00");
    }

    @Test
    @Order(2)
    void test02_testOrdersAreCreatedThroughTheRealCreateApi() throws Exception {
        int beforeOrders = countOrders();
        int beforeItems = countItems();
        TestSession buyer1 = login(BUYER1_USERNAME);
        TestSession buyer2 = login(BUYER2_USERNAME);

        buyer2Order1Id = createOrder(buyer2, SUPPLY_FARMER2_ID, "2");
        buyer2Order2Id = createOrder(buyer2, SUPPLY_FARMER2_ID, "3");
        farmer1OrderId = createOrder(buyer1, SUPPLY_FARMER1_ID, "1");
        confirmTargetId = createOrder(buyer1, SUPPLY_FARMER1_ID, "1");
        nonPendingOrderId = createOrder(buyer1, SUPPLY_FARMER1_ID, "1");
        disabledOrderId = createOrder(buyer1, SUPPLY_DISABLED_FARMER_ID, "1");
        concurrentSameId = createOrder(buyer1, SUPPLY_FARMER1_ID, "1");
        concurrentDiff1Id = createOrder(buyer1, SUPPLY_FARMER1_ID, "1");
        concurrentDiff2Id = createOrder(buyer1, SUPPLY_FARMER1_ID, "1");

        assertThat(newOrderIds).hasSize(9);
        assertThat(new HashSet<Long>(newOrderIds)).hasSize(9);
        assertThat(countOrders()).isEqualTo(beforeOrders + 9);
        assertThat(countItems()).isEqualTo(beforeItems + 9);

        assertThat(scalar("SELECT COUNT(*) FROM virtual_order WHERE id = ? AND buyer_id = ? "
                        + "AND farmer_id = ? AND supply_info_id = ? AND order_amount = ? "
                        + "AND order_status = 0 AND pay_status = 0",
                buyer2Order1Id, BUYER2_ID, FARMER2_ID, SUPPLY_FARMER2_ID,
                new BigDecimal("24.00"))).isEqualTo(1);
        assertThat(scalar("SELECT COUNT(*) FROM virtual_order WHERE id = ? AND buyer_id = ? "
                        + "AND farmer_id = ? AND order_amount = ? AND order_status = 0 AND pay_status = 0",
                buyer2Order2Id, BUYER2_ID, FARMER2_ID, new BigDecimal("36.00"))).isEqualTo(1);
        assertThat(scalar("SELECT COUNT(*) FROM virtual_order WHERE id = ? AND buyer_id = ? "
                        + "AND farmer_id = ? AND order_amount = ?",
                disabledOrderId, BUYER1_ID, DISABLED_FARMER_ID, new BigDecimal("7.00"))).isEqualTo(1);
        assertThat(scalar("SELECT COUNT(*) FROM virtual_order WHERE id > ?", baselineMaxOrderId))
                .isEqualTo(9);
        assertThat(jdbcTemplate.queryForObject("SELECT COALESCE(SUM(order_amount), 0) "
                + "FROM virtual_order WHERE id > ?", BigDecimal.class, baselineMaxOrderId))
                .isEqualByComparingTo(NEW_ORDERS_AMOUNT);

        System.out.println("ORDER_QCI_FIXTURES_CREATED count=9 buyer2Order1=" + buyer2Order1Id
                + " buyer2Order2=" + buyer2Order2Id + " farmer1Order=" + farmer1OrderId
                + " confirmTarget=" + confirmTargetId + " nonPending=" + nonPendingOrderId
                + " disabledOrder=" + disabledOrderId + " concurrentSame=" + concurrentSameId
                + " diff1=" + concurrentDiff1Id + " diff2=" + concurrentDiff2Id
                + " ordersBefore=" + beforeOrders + " ordersAfter=" + countOrders()
                + " amountAdded=127.00");
    }

    // ------------------------------------------------------------------
    // 2. 列表/详情/分页/权限
    // ------------------------------------------------------------------

    @Test
    @Order(3)
    void test03_queryPermissionsFiltersSortingAndPaginationAreVerified() throws Exception {
        TestSession buyer1 = login(BUYER1_USERNAME);
        TestSession buyer2 = login(BUYER2_USERNAME);
        TestSession farmer1 = login(FARMER1_USERNAME);
        TestSession farmer2 = login(FARMER2_USERNAME);
        TestSession admin = login(ADMIN_USERNAME);

        for (String path : Arrays.asList("/api/orders/my", "/api/orders/farmer",
                "/api/orders/admin", "/api/orders/" + confirmTargetId)) {
            assertBusinessError(get(null, path), 401, "UNAUTHENTICATED");
        }
        assertBusinessError(get(buyer1, "/api/orders/farmer"), 403, "FORBIDDEN");
        assertBusinessError(get(buyer1, "/api/orders/admin"), 403, "FORBIDDEN");
        assertBusinessError(get(farmer1, "/api/orders/my"), 403, "FORBIDDEN");
        assertBusinessError(get(farmer1, "/api/orders/admin"), 403, "FORBIDDEN");
        assertBusinessError(get(admin, "/api/orders/my"), 403, "FORBIDDEN");
        assertBusinessError(get(admin, "/api/orders/farmer"), 403, "FORBIDDEN");

        long buyer1Total = scalarLong("SELECT COUNT(*) FROM virtual_order WHERE buyer_id = ?", BUYER1_ID);
        JsonNode buyer1Page = assertSuccess(get(buyer1, "/api/orders/my?page=1&pageSize=100"));
        assertThat(buyer1Page.path("total").asLong()).isEqualTo(buyer1Total);
        assertThat(buyer1Page.path("page").asInt()).isEqualTo(1);
        assertThat(buyer1Page.path("pageSize").asInt()).isEqualTo(100);
        assertThat(buyer1Page.path("totalPages").asLong()).isEqualTo(totalPages(buyer1Total, 100));
        List<Long> buyer1Ids = recordIds(buyer1Page);
        assertThat(buyer1Ids).doesNotContain(buyer2Order1Id, buyer2Order2Id);
        assertThat(buyer1Ids).contains(confirmTargetId, nonPendingOrderId, concurrentSameId,
                concurrentDiff1Id, concurrentDiff2Id, disabledOrderId, farmer1OrderId);
        for (JsonNode record : buyer1Page.path("records")) {
            assertThat(record.path("buyerId").asLong()).isEqualTo(BUYER1_ID);
        }

        long buyer2Total = scalarLong("SELECT COUNT(*) FROM virtual_order WHERE buyer_id = ?", BUYER2_ID);
        JsonNode buyer2Page = assertSuccess(get(buyer2, "/api/orders/my?page=1&pageSize=100"));
        assertThat(buyer2Page.path("total").asLong()).isEqualTo(buyer2Total);
        assertThat(recordIds(buyer2Page)).contains(buyer2Order1Id, buyer2Order2Id);
        for (JsonNode record : buyer2Page.path("records")) {
            assertThat(record.path("buyerId").asLong()).isEqualTo(BUYER2_ID);
        }

        long farmer1Total = scalarLong("SELECT COUNT(*) FROM virtual_order o WHERE EXISTS "
                + "(SELECT 1 FROM virtual_order_item i JOIN supply_info s ON s.id = i.supply_info_id "
                + "WHERE i.order_id = o.id AND s.farmer_id = ?)", FARMER1_ID);
        JsonNode farmer1Page = assertSuccess(get(farmer1, "/api/orders/farmer?page=1&pageSize=100"));
        assertThat(farmer1Page.path("total").asLong()).isEqualTo(farmer1Total);
        assertThat(recordIds(farmer1Page)).doesNotContain(buyer2Order1Id, buyer2Order2Id);
        assertThat(recordIds(farmer1Page)).contains(confirmTargetId);
        for (JsonNode record : farmer1Page.path("records")) {
            assertThat(record.path("farmerId").asLong()).isEqualTo(FARMER1_ID);
        }

        long farmer2Total = scalarLong("SELECT COUNT(*) FROM virtual_order o WHERE EXISTS "
                + "(SELECT 1 FROM virtual_order_item i JOIN supply_info s ON s.id = i.supply_info_id "
                + "WHERE i.order_id = o.id AND s.farmer_id = ?)", FARMER2_ID);
        JsonNode farmer2Page = assertSuccess(get(farmer2, "/api/orders/farmer?page=1&pageSize=100"));
        assertThat(farmer2Page.path("total").asLong()).isEqualTo(farmer2Total);
        assertThat(recordIds(farmer2Page)).contains(buyer2Order1Id, buyer2Order2Id);
        assertThat(recordIds(farmer2Page)).doesNotContain(confirmTargetId);
        for (JsonNode record : farmer2Page.path("records")) {
            assertThat(record.path("farmerId").asLong()).isEqualTo(FARMER2_ID);
        }

        JsonNode adminPage = assertSuccess(get(admin, "/api/orders/admin?page=1&pageSize=100"));
        assertThat(adminPage.path("total").asLong()).isEqualTo(countOrders());
        assertThat(recordIds(adminPage)).contains(confirmTargetId, buyer2Order1Id);

        long zeroStatusTotal = scalarLong("SELECT COUNT(*) FROM virtual_order WHERE order_status = 0");
        JsonNode adminStatusPage = assertSuccess(get(admin,
                "/api/orders/admin?status=0&page=1&pageSize=5&sort=oldest"));
        assertThat(adminStatusPage.path("total").asLong()).isEqualTo(zeroStatusTotal);
        assertThat(adminStatusPage.path("records").size())
                .isEqualTo((int) Math.min(5L, zeroStatusTotal));
        for (JsonNode record : adminStatusPage.path("records")) {
            assertThat(record.path("orderStatus").asInt()).isZero();
        }

        String confirmTargetOrderNo = jdbcTemplate.queryForObject(
                "SELECT order_no FROM virtual_order WHERE id = ?", String.class, confirmTargetId);
        JsonNode orderNoPage = assertSuccess(get(admin,
                "/api/orders/admin?orderNo=" + confirmTargetOrderNo + "&page=1&pageSize=10"));
        assertThat(orderNoPage.path("total").asLong()).isEqualTo(1);
        assertThat(recordIds(orderNoPage)).containsExactly(confirmTargetId);
        assertThat(orderNoPage.path("records").get(0).path("orderNo").asText())
                .isEqualTo(confirmTargetOrderNo);

        JsonNode defaultPage = assertSuccess(get(buyer1, "/api/orders/my"));
        assertThat(defaultPage.path("page").asInt()).isEqualTo(1);
        assertThat(defaultPage.path("pageSize").asInt()).isEqualTo(10);
        assertThat(defaultPage.path("total").asLong()).isEqualTo(buyer1Total);

        JsonNode newest = assertSuccess(get(buyer1,
                "/api/orders/my?page=1&pageSize=5&sort=newest"));
        JsonNode oldest = assertSuccess(get(buyer1,
                "/api/orders/my?page=1&pageSize=5&sort=oldest"));
        List<Long> newestIds = recordIds(newest);
        List<Long> oldestIds = recordIds(oldest);
        assertThat(newestIds).hasSize(5);
        assertThat(oldestIds).hasSize(5);
        for (int i = 1; i < newestIds.size(); i++) {
            assertThat(newestIds.get(i - 1)).isGreaterThan(newestIds.get(i));
        }
        for (int i = 1; i < oldestIds.size(); i++) {
            assertThat(oldestIds.get(i - 1)).isLessThan(oldestIds.get(i));
        }

        JsonNode page1 = assertSuccess(get(buyer1, "/api/orders/my?page=1&pageSize=5"));
        JsonNode page2 = assertSuccess(get(buyer1, "/api/orders/my?page=2&pageSize=5"));
        List<Long> page1Ids = recordIds(page1);
        List<Long> page2Ids = recordIds(page2);
        for (Long page1Id : page1Ids) {
            assertThat(page2Ids).doesNotContain(page1Id);
        }
        assertThat(page1.path("total").asLong()).isEqualTo(buyer1Total);
        assertThat(page2.path("total").asLong()).isEqualTo(buyer1Total);

        long buyer1TotalPages = totalPages(buyer1Total, 5);
        JsonNode beyond = assertSuccess(get(buyer1,
                "/api/orders/my?page=" + (buyer1TotalPages + 1) + "&pageSize=5"));
        assertThat(beyond.path("records").size()).isZero();
        assertThat(beyond.path("total").asLong()).isEqualTo(buyer1Total);
        assertThat(beyond.path("page").asLong()).isEqualTo(buyer1TotalPages + 1);

        String[] invalidBuyerQueries = new String[]{
                "/api/orders/my?page=0",
                "/api/orders/my?page=-1",
                "/api/orders/my?pageSize=0",
                "/api/orders/my?pageSize=-1",
                "/api/orders/my?pageSize=101",
                "/api/orders/my?status=5",
                "/api/orders/my?status=-1",
                "/api/orders/my?sort=unknown"
        };
        for (String path : invalidBuyerQueries) {
            assertBusinessError(get(buyer1, path), 400, "INVALID_REQUEST");
        }
        assertBusinessError(get(farmer1, "/api/orders/farmer?pageSize=101"),
                400, "INVALID_REQUEST");
        assertBusinessError(get(admin, "/api/orders/admin?status=99"),
                400, "INVALID_REQUEST");
        String longOrderNo = new String(new char[65]).replace('\0', 'A');
        assertBusinessError(get(admin, "/api/orders/admin?orderNo=" + longOrderNo),
                400, "INVALID_REQUEST");

        System.out.println("ORDER_QCI_QUERY buyer1Total=" + buyer1Total
                + " buyer2Total=" + buyer2Total + " farmer1Total=" + farmer1Total
                + " farmer2Total=" + farmer2Total + " adminTotal=" + countOrders()
                + " anonymous=401 wrongRole=403 forbiddenAdmin=403"
                + " statusFilter=PASS orderNoFilter=PASS pagination=PASS sort=PASS");
    }

    @Test
    @Order(4)
    void test04_detailQueryUsesOrderItemOwnershipAndNeverTrustsOrderIdAlone() throws Exception {
        TestSession buyer1 = login(BUYER1_USERNAME);
        TestSession buyer2 = login(BUYER2_USERNAME);
        TestSession farmer1 = login(FARMER1_USERNAME);
        TestSession farmer2 = login(FARMER2_USERNAME);
        TestSession admin = login(ADMIN_USERNAME);

        String buyer2OrderPath = "/api/orders/" + buyer2Order1Id;
        assertBusinessError(get(null, buyer2OrderPath), 401, "UNAUTHENTICATED");
        assertBusinessError(get(buyer1, buyer2OrderPath), 403, "ORDER_ACCESS_DENIED");
        assertBusinessError(get(farmer1, buyer2OrderPath), 403, "ORDER_ACCESS_DENIED");

        JsonNode buyer2Detail = assertSuccess(get(buyer2, buyer2OrderPath));
        assertThat(buyer2Detail.path("orderId").asLong()).isEqualTo(buyer2Order1Id);
        assertThat(buyer2Detail.path("buyerId").asLong()).isEqualTo(BUYER2_ID);
        assertThat(buyer2Detail.path("farmerId").asLong()).isEqualTo(FARMER2_ID);
        assertThat(buyer2Detail.path("supplyInfoId").asLong()).isEqualTo(SUPPLY_FARMER2_ID);
        assertThat(buyer2Detail.path("orderAmount").decimalValue())
                .isEqualByComparingTo("24.00");
        assertThat(buyer2Detail.path("orderStatus").asInt()).isZero();
        assertThat(buyer2Detail.path("payStatus").asInt()).isZero();
        assertThat(buyer2Detail.path("payTime").isNull()).isTrue();
        assertThat(buyer2Detail.path("payMethod").asText()).isEqualTo("SIMULATED");
        assertThat(buyer2Detail.path("contactName").asText()).isEqualTo(CONTACT_NAME);
        assertThat(buyer2Detail.path("contactPhone").asText()).isEqualTo(CONTACT_PHONE);
        assertThat(buyer2Detail.path("shippingAddress").asText()).isEqualTo(SHIPPING_ADDRESS);
        JsonNode item = buyer2Detail.path("item");
        assertThat(item.path("productName").asText()).isEqualTo(SUPPLY_FARMER2_NAME);
        assertThat(item.path("productPrice").decimalValue()).isEqualByComparingTo("12.00");
        assertThat(item.path("quantity").decimalValue()).isEqualByComparingTo("2.00");
        assertThat(item.path("unit").asText()).isEqualTo(SUPPLY_FARMER2_UNIT);
        assertThat(item.path("subtotal").decimalValue()).isEqualByComparingTo("24.00");
        assertThat(item.path("supplyInfoId").asLong()).isEqualTo(SUPPLY_FARMER2_ID);

        assertSuccess(get(farmer2, buyer2OrderPath));
        assertSuccess(get(admin, buyer2OrderPath));
        assertSuccess(get(buyer1, "/api/orders/" + confirmTargetId));

        assertBusinessError(get(buyer1, "/api/orders/999999"), 404, "ORDER_NOT_FOUND");
        assertBusinessError(get(buyer1, "/api/orders/0"), 400, "INVALID_REQUEST");
        System.out.println("ORDER_QCI_DETAIL buyer2Detail=PASS buyer1CrossDenied=403"
                + " farmer1CrossDenied=403 farmer2Allowed=200 adminAllowed=200"
                + " anonymous=401 notFound=404 invalidId=400");
    }

    // ------------------------------------------------------------------
    // 3. 农户确认、状态流转和并发
    // ------------------------------------------------------------------

    @Test
    @Order(5)
    void test05_confirmEnforcesRoleOwnershipAndOnlyMovesPendingOrder() throws Exception {
        TestSession buyer1 = login(BUYER1_USERNAME);
        TestSession farmer1 = login(FARMER1_USERNAME);
        TestSession farmer2 = login(FARMER2_USERNAME);
        TestSession admin = login(ADMIN_USERNAME);
        String confirmPath = "/api/orders/" + confirmTargetId + "/confirm";

        Map<String, Object> before = jdbcTemplate.queryForMap(
                "SELECT * FROM virtual_order WHERE id = ?", confirmTargetId);
        assertThat(intValue(before.get("order_status"))).isZero();
        assertThat(intValue(before.get("pay_status"))).isZero();

        assertBusinessError(http(buyer1, "POST", confirmPath, null, null), 403, "FORBIDDEN");
        assertBusinessError(http(admin, "POST", confirmPath, null, null), 403, "FORBIDDEN");
        assertBusinessError(http(farmer2, "POST", confirmPath, null, null), 403, "ORDER_ACCESS_DENIED");
        assertBusinessError(http(farmer1, "POST", "/api/orders/999999/confirm", null, null),
                404, "ORDER_NOT_FOUND");
        assertThat(scalar("SELECT COUNT(*) FROM virtual_order WHERE id = ? "
                + "AND order_status = 0 AND pay_status = 0", confirmTargetId)).isEqualTo(1);

        HttpResult confirm = http(farmer1, "POST", confirmPath, null, null);
        JsonNode confirmed = assertSuccess(confirm);
        assertThat(confirmed.path("orderId").asLong()).isEqualTo(confirmTargetId);
        assertThat(confirmed.path("orderStatus").asInt()).isEqualTo(1);
        assertThat(confirmed.path("payStatus").asInt()).isZero();
        assertThat(confirmed.path("payTime").isNull()).isTrue();

        Map<String, Object> after = jdbcTemplate.queryForMap(
                "SELECT * FROM virtual_order WHERE id = ?", confirmTargetId);
        assertThat(intValue(after.get("order_status"))).isEqualTo(1);
        assertThat(intValue(after.get("pay_status"))).isZero();
        assertThat(after.get("pay_time")).isNull();
        for (String key : before.keySet()) {
            if (!"order_status".equals(key) && !"update_time".equals(key)) {
                assertThat(String.valueOf(after.get(key)))
                        .as("确认只能改变 order_status（及更新时间），字段 " + key)
                        .isEqualTo(String.valueOf(before.get(key)));
            }
        }
        assertThat(scalar("SELECT COUNT(*) FROM virtual_order_item WHERE order_id = ?",
                confirmTargetId)).isEqualTo(1);

        assertBusinessError(http(farmer1, "POST", confirmPath, null, null),
                409, "ORDER_ALREADY_CONFIRMED");
        assertThat(scalar("SELECT COUNT(*) FROM virtual_order WHERE id = ? "
                + "AND order_status = 1 AND pay_status = 0", confirmTargetId)).isEqualTo(1);

        JsonNode afterDetail = assertSuccess(get(buyer1, "/api/orders/" + confirmTargetId));
        assertThat(afterDetail.path("orderStatus").asInt()).isEqualTo(1);
        JsonNode confirmedPage = assertSuccess(get(admin,
                "/api/orders/admin?status=1&page=1&pageSize=100"));
        assertThat(recordIds(confirmedPage)).contains(confirmTargetId);

        for (int state : new int[]{2, 3, 4}) {
            int updated = jdbcTemplate.update(
                    "UPDATE virtual_order SET order_status = ? WHERE id = ?",
                    state, nonPendingOrderId);
            assertThat(updated).isEqualTo(1);
            assertBusinessError(http(farmer1, "POST",
                    "/api/orders/" + nonPendingOrderId + "/confirm", null, null),
                    409, "ORDER_STATUS_CONFLICT");
            assertThat(scalar("SELECT COUNT(*) FROM virtual_order WHERE id = ? "
                    + "AND order_status = ? AND pay_status = 0", nonPendingOrderId, state))
                    .isEqualTo(1);
        }

        System.out.println("ORDER_QCI_CONFIRM buyer=403 admin=403 otherFarmer=403"
                + " wrongFarmerNotOwner=403 notFound=404 success=200 repeat=409"
                + " status0to1=true payStatusUnchanged=true otherFieldsUnchanged=true"
                + " confirmedOrderId=" + confirmTargetId
                + " nonPending2/3/4=ORDER_STATUS_CONFLICT");
    }

    @Test
    @Order(6)
    void test06_disabledFarmerCannotConfirmAndSessionIsRejected() throws Exception {
        TestSession disabledFarmer = login(DISABLED_FARMER_USERNAME);
        JsonNode beforeDisable = assertSuccess(get(disabledFarmer,
                "/api/orders/farmer?page=1&pageSize=100"));
        assertThat(recordIds(beforeDisable)).contains(disabledOrderId);

        int changed = jdbcTemplate.update(
                "UPDATE sys_user SET status = 0 WHERE id = ? AND status = 1",
                DISABLED_FARMER_ID);
        assertThat(changed).isEqualTo(1);
        try {
            assertBusinessError(http(disabledFarmer, "POST",
                    "/api/orders/" + disabledOrderId + "/confirm", null, null),
                    403, "ACCOUNT_DISABLED");
            assertThat(scalar("SELECT COUNT(*) FROM virtual_order WHERE id = ? "
                    + "AND order_status = 0", disabledOrderId)).isEqualTo(1);
            assertBusinessError(get(disabledFarmer, "/api/orders/farmer"), 401, "UNAUTHENTICATED");
        } finally {
            int restored = jdbcTemplate.update(
                    "UPDATE sys_user SET status = 1 WHERE id = ? AND status = 0",
                    DISABLED_FARMER_ID);
            assertThat(restored).isEqualTo(1);
        }

        TestSession restoredFarmer = login(DISABLED_FARMER_USERNAME);
        JsonNode detail = assertSuccess(get(restoredFarmer, "/api/orders/" + disabledOrderId));
        assertThat(detail.path("orderStatus").asInt()).isZero();
        assertThat(detail.path("payStatus").asInt()).isZero();
        System.out.println("ORDER_QCI_DISABLED farmerQueryBeforeDisable=200"
                + " confirmWhenDisabled=403/ACCOUNT_DISABLED"
                + " nextRequestAfterInvalidate=401/UNAUTHENTICATED"
                + " statusRestored=1 orderRemainsStatus0=true");
    }

    @Test
    @Order(7)
    void test07_concurrentConfirmationsOnlyTransitionOnceAndDoNotInterfere() throws Exception {
        TestSession sameFarmerA = login(FARMER1_USERNAME);
        TestSession sameFarmerB = login(FARMER1_USERNAME);
        List<HttpResult> sameResults = runConcurrentConfirm(sameFarmerA, sameFarmerB,
                concurrentSameId, concurrentSameId);
        int successCount = 0;
        int conflictCount = 0;
        String conflictCode = null;
        for (HttpResult result : sameResults) {
            if (result.status == 200) {
                successCount++;
                assertThat(result.json.path("success").asBoolean()).isTrue();
            } else if (result.status == 409) {
                conflictCount++;
                conflictCode = result.json.path("code").asText();
            }
        }
        assertThat(successCount).as("同一订单并发确认成功次数").isEqualTo(1);
        assertThat(conflictCount).as("同一订单并发确认冲突次数").isEqualTo(1);
        assertThat(conflictCode).isEqualTo("ORDER_ALREADY_CONFIRMED");
        assertThat(scalar("SELECT COUNT(*) FROM virtual_order WHERE id = ? "
                + "AND order_status = 1 AND pay_status = 0", concurrentSameId)).isEqualTo(1);
        assertThat(scalar("SELECT COUNT(*) FROM virtual_order WHERE id = ? "
                + "AND order_status = 1", concurrentSameId)).isEqualTo(1);

        TestSession diffFarmerA = login(FARMER1_USERNAME);
        TestSession diffFarmerB = login(FARMER1_USERNAME);
        List<HttpResult> diffResults = runConcurrentConfirm(diffFarmerA, diffFarmerB,
                concurrentDiff1Id, concurrentDiff2Id);
        assertThat(diffResults.get(0).status).isEqualTo(200);
        assertThat(diffResults.get(1).status).isEqualTo(200);
        assertThat(diffResults.get(0).json.path("success").asBoolean()).isTrue();
        assertThat(diffResults.get(1).json.path("success").asBoolean()).isTrue();
        assertThat(scalar("SELECT COUNT(*) FROM virtual_order WHERE id = ? "
                + "AND order_status = 1 AND pay_status = 0", concurrentDiff1Id)).isEqualTo(1);
        assertThat(scalar("SELECT COUNT(*) FROM virtual_order WHERE id = ? "
                + "AND order_status = 1 AND pay_status = 0", concurrentDiff2Id)).isEqualTo(1);

        System.out.println("ORDER_QCI_CONCURRENT_SAME requests=2 http=200,409"
                + " success=1 conflict=1 code=ORDER_ALREADY_CONFIRMED dbStatus=1");
        System.out.println("ORDER_QCI_CONCURRENT_DIFFERENT requests=2 http=200,200"
                + " orderIds=" + concurrentDiff1Id + "," + concurrentDiff2Id
                + " dbStatuses=1,1");
    }

    // ------------------------------------------------------------------
    // 4. 数据完整性、历史保护
    // ------------------------------------------------------------------

    @Test
    @Order(8)
    void test08_finalIntegrityAndHistoricalDataProtectionAreVerified() {
        assertThat(newOrderIds).hasSize(9);
        assertThat(countOrders()).isEqualTo(baselineOrderCount + 9);
        assertThat(countItems()).isEqualTo(baselineItemCount + 9);
        assertThat(scalar("SELECT COUNT(*) FROM virtual_order WHERE id > ?", baselineMaxOrderId))
                .isEqualTo(9);
        assertThat(scalar("SELECT COUNT(*) FROM virtual_order_item i "
                + "WHERE i.order_id > ?", baselineMaxOrderId)).isEqualTo(9);

        assertThat(scalar("SELECT COUNT(*) FROM virtual_order WHERE id <= ?", baselineMaxOrderId))
                .isEqualTo(baselineOrderCount);
        assertThat(jdbcTemplate.queryForObject("SELECT COALESCE(SUM(order_amount), 0) "
                + "FROM virtual_order WHERE id <= ?", BigDecimal.class, baselineMaxOrderId))
                .isEqualByComparingTo(baselineOrderAmount);
        assertThat(jdbcTemplate.queryForList(
                "SELECT * FROM virtual_order WHERE id <= ? ORDER BY id", baselineMaxOrderId))
                .as("既有订单行在测试期间必须保持不变")
                .isEqualTo(baselineOrderRows);
        assertThat(jdbcTemplate.queryForList(
                "SELECT * FROM virtual_order_item WHERE order_id <= ? ORDER BY id",
                baselineMaxOrderId))
                .as("既有订单明细行在测试期间必须保持不变")
                .isEqualTo(baselineItemRows);

        assertThat(scalar("SELECT COUNT(*) FROM virtual_order WHERE id <= ?",
                HISTORICAL_62_MAX_ID)).isEqualTo(62);
        assertThat(jdbcTemplate.queryForObject("SELECT COALESCE(SUM(order_amount), 0) "
                + "FROM virtual_order WHERE id <= ?", BigDecimal.class, HISTORICAL_62_MAX_ID))
                .isEqualByComparingTo(HISTORICAL_62_AMOUNT);
        assertThat(scalar("SELECT COUNT(*) FROM virtual_order WHERE id <= ? "
                + "AND (order_status <> 0 OR pay_status <> 0 OR pay_time IS NOT NULL)",
                HISTORICAL_62_MAX_ID)).isZero();
        assertThat(scalar("SELECT COUNT(*) FROM virtual_order_item WHERE order_id <= ?",
                HISTORICAL_62_MAX_ID)).isEqualTo(62);

        Map<Long, Integer> expectedStatuses = new HashMap<>();
        expectedStatuses.put(buyer2Order1Id, 0);
        expectedStatuses.put(buyer2Order2Id, 0);
        expectedStatuses.put(farmer1OrderId, 0);
        expectedStatuses.put(confirmTargetId, 1);
        expectedStatuses.put(nonPendingOrderId, 4);
        expectedStatuses.put(disabledOrderId, 0);
        expectedStatuses.put(concurrentSameId, 1);
        expectedStatuses.put(concurrentDiff1Id, 1);
        expectedStatuses.put(concurrentDiff2Id, 1);
        for (Map.Entry<Long, Integer> expected : expectedStatuses.entrySet()) {
            assertThat(scalar("SELECT COUNT(*) FROM virtual_order WHERE id = ? "
                            + "AND order_status = ? AND pay_status = 0",
                    expected.getKey(), expected.getValue()))
                    .as("新增订单最终状态 id=" + expected.getKey()).isEqualTo(1);
        }
        assertThat(scalar("SELECT COUNT(*) FROM virtual_order WHERE id > ? "
                + "AND order_status = 1", baselineMaxOrderId)).isEqualTo(4);
        assertThat(jdbcTemplate.queryForObject("SELECT COALESCE(SUM(order_amount), 0) "
                + "FROM virtual_order", BigDecimal.class))
                .isEqualByComparingTo(baselineOrderAmount.add(NEW_ORDERS_AMOUNT));

        assertThat(scalar("SELECT COUNT(*) FROM virtual_order o "
                + "LEFT JOIN virtual_order_item i ON i.order_id = o.id WHERE i.id IS NULL")).isZero();
        assertThat(scalar("SELECT COUNT(*) FROM virtual_order_item i "
                + "LEFT JOIN virtual_order o ON o.id = i.order_id WHERE o.id IS NULL")).isZero();
        assertThat(scalar("SELECT COUNT(*) FROM (SELECT order_id FROM virtual_order_item "
                + "GROUP BY order_id HAVING COUNT(*) <> 1) x")).isZero();
        assertThat(scalar("SELECT COUNT(*) FROM (SELECT order_no FROM virtual_order "
                + "GROUP BY order_no HAVING COUNT(*) > 1) x")).isZero();
        assertThat(scalar("SELECT COUNT(*) FROM virtual_order WHERE id > ? "
                + "AND (pay_status <> 0 OR pay_method <> 'SIMULATED' OR pay_time IS NOT NULL)",
                baselineMaxOrderId)).isZero();
        assertThat(scalar("SELECT COUNT(*) FROM virtual_order o "
                + "JOIN virtual_order_item i ON i.order_id = o.id "
                + "JOIN supply_info s ON s.id = i.supply_info_id "
                + "WHERE o.order_amount <> i.subtotal "
                + "OR i.subtotal <> ROUND(i.product_price * i.quantity, 2) "
                + "OR i.product_name <> s.product_name OR i.unit <> s.unit "
                + "OR i.product_price <> s.price OR i.supply_info_id <> o.supply_info_id "
                + "OR i.quantity <= 0")).isZero();
        assertThat(scalar("SELECT COUNT(*) FROM virtual_order WHERE order_amount <= 0")).isZero();
        List<String> orderNos = jdbcTemplate.queryForList(
                "SELECT order_no FROM virtual_order ORDER BY id", String.class);
        for (String orderNo : orderNos) {
            assertThat(orderNo).matches(ORDER_NO_PATTERN);
        }
        assertThat(scalar("SELECT COUNT(*) FROM information_schema.TRIGGERS "
                + "WHERE TRIGGER_SCHEMA = ?", TEST_DB)).isZero();

        StringBuilder distribution = new StringBuilder();
        for (int state = 0; state <= 4; state++) {
            distribution.append(state).append('=')
                    .append(scalar("SELECT COUNT(*) FROM virtual_order WHERE order_status = ?", state))
                    .append(state == 4 ? "" : " ");
        }
        System.out.println("ORDER_QCI_FINAL orders=" + countOrders()
                + " items=" + countItems() + " amount=" + sumAllOrderAmounts()
                + " statusDistribution=" + distribution
                + " original62Intact=true baselineIntact=true"
                + " orphan=0 duplicate=0 payMismatch=0 snapshotMismatch=0 triggers=0"
                + " newOrders=" + newOrderIds.size());
    }

    // ------------------------------------------------------------------
    // HTTP、会话与断言工具（真实 TCP 请求，不使用 MockMvc）
    // ------------------------------------------------------------------

    private List<HttpResult> runConcurrentConfirm(final TestSession sessionA,
                                                   final TestSession sessionB,
                                                   final long orderIdA,
                                                   final long orderIdB) throws Exception {
        ExecutorService pool = Executors.newFixedThreadPool(2);
        final CountDownLatch ready = new CountDownLatch(2);
        final CountDownLatch start = new CountDownLatch(1);
        try {
            Future<HttpResult> first = pool.submit(new Callable<HttpResult>() {
                @Override
                public HttpResult call() throws Exception {
                    ready.countDown();
                    if (!start.await(20, TimeUnit.SECONDS)) {
                        throw new IllegalStateException("并发确认等待启动超时");
                    }
                    return http(sessionA, "POST", "/api/orders/" + orderIdA + "/confirm", null, null);
                }
            });
            Future<HttpResult> second = pool.submit(new Callable<HttpResult>() {
                @Override
                public HttpResult call() throws Exception {
                    ready.countDown();
                    if (!start.await(20, TimeUnit.SECONDS)) {
                        throw new IllegalStateException("并发确认等待启动超时");
                    }
                    return http(sessionB, "POST", "/api/orders/" + orderIdB + "/confirm", null, null);
                }
            });
            assertThat(ready.await(20, TimeUnit.SECONDS)).isTrue();
            start.countDown();
            List<HttpResult> results = new ArrayList<>();
            results.add(first.get(60, TimeUnit.SECONDS));
            results.add(second.get(60, TimeUnit.SECONDS));
            return results;
        } finally {
            pool.shutdownNow();
        }
    }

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
        assertThat(session.cookie).as("登录后应轮换 JSESSIONID").isNotNull().isNotEqualTo(oldCookie);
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

    private HttpResult get(TestSession session, String path) throws Exception {
        return http(session, "GET", path, null, null);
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
            // 不要使用 setFixedLengthStreamingMode：JDK8 在 401 时可能拿不到 error stream。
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

    private long createOrder(TestSession session, long supplyInfoId, String quantity) throws Exception {
        String key = UUID.randomUUID().toString();
        HttpResult result = http(session, "POST", "/api/orders",
                validBody(supplyInfoId, quantity), key);
        assertThat(result.status).as("POST /api/orders supplyInfoId=" + supplyInfoId)
                .isEqualTo(201);
        JsonNode data = assertSuccess(result);
        long orderId = data.path("orderId").asLong();
        assertThat(orderId).isPositive();
        assertThat(data.path("orderStatus").asInt()).isZero();
        assertThat(data.path("payStatus").asInt()).isZero();
        newOrderIds.add(orderId);
        return orderId;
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

    private JsonNode assertSuccess(HttpResult result) {
        assertThat(result.status).as("HTTP 状态").isBetween(200, 299);
        assertThat(result.json.path("success").asBoolean()).as("success").isTrue();
        return result.json.path("data");
    }

    private HttpResult assertBusinessError(HttpResult result, int expectedStatus, String expectedCode) {
        assertThat(result.status).as("错误 HTTP 状态").isEqualTo(expectedStatus);
        assertThat(result.json.path("success").asBoolean()).isFalse();
        assertThat(result.json.path("code").asText()).isEqualTo(expectedCode);
        return result;
    }

    private List<Long> recordIds(JsonNode pageData) {
        List<Long> ids = new ArrayList<>();
        for (JsonNode record : pageData.path("records")) {
            ids.add(record.path("orderId").asLong());
        }
        return ids;
    }

    private static long totalPages(long total, int pageSize) {
        return total / pageSize + (total % pageSize == 0 ? 0 : 1);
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

    private BigDecimal sumAllOrderAmounts() {
        return jdbcTemplate.queryForObject(
                "SELECT COALESCE(SUM(order_amount), 0) FROM virtual_order", BigDecimal.class);
    }

    private int scalar(String sql, Object... args) {
        Integer value = jdbcTemplate.queryForObject(sql, Integer.class, args);
        return value == null ? 0 : value;
    }

    private long scalarLong(String sql, Object... args) {
        Long value = jdbcTemplate.queryForObject(sql, Long.class, args);
        return value == null ? 0L : value;
    }

    private static int intValue(Object value) {
        return ((Number) value).intValue();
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
        try (InputStream in = input; ByteArrayOutputStream output = new ByteArrayOutputStream()) {
            byte[] buffer = new byte[4096];
            int length;
            while ((length = in.read(buffer)) != -1) {
                output.write(buffer, 0, length);
            }
            return output.toString(StandardCharsets.UTF_8.name());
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
