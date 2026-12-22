package com.yxnp.integration;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.yxnp.YxnpApplication;
import com.yxnp.dto.OrderDetailResponse;
import com.yxnp.service.VirtualOrderService;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.math.BigDecimal;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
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
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 第四阶段第6项：农户发货与采购商收货的真实 MySQL 集成验收。
 *
 * <p>所有业务操作都经过真实 Spring Boot、真实 Session/CSRF、真实 Controller、
 * 真实 MyBatis 与真实 MySQL 5.7.33。应用运行在 test profile 的连接上：
 * yxnp_order_tester@127.0.0.1，数据库必须是 yxnp_order_test。</p>
 *
 * <p>数据库结构（virtual_order_item 的 uk_virtual_order_item_order_id 唯一索引）决定
 * 一个订单最多只能有一条明细，订单主表也只有一个 farmer_id。因此本阶段的业务
 * 是单商品、单农户、订单级履约，不具备一单多农户的语义。本类通过“农户1的订单 /
 * 农户2的订单互相隔离”的独立订单场景验证跨农户越权防护。</p>
 *
 * <p>本类只创建新的测试订单，不修改任何历史订单或其明细。测试环境没有支付接口，
 * 为覆盖既有的“2=已支付待发货”状态，只对本次新建的测试订单通过 SQL 设置
 * order_status=2、pay_status=1、pay_time。发送/收货本身全部走真实 HTTP 接口。
 * 历史 62 条订单、原有 91 条基线订单和所有基线明细必须保持不变。</p>
 */
@SpringBootTest(classes = YxnpApplication.class,
        webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("test")
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
@Tag("mysql-integration")
@Import(OrderMySqlIT.IsolationGuardConfig.class)
public class OrderShipReceiveMySqlIT {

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

    private static final String CONTACT_NAME = "TEST_ORDER_发货收货联系人";
    private static final String CONTACT_PHONE = "19900006006";
    private static final String SHIPPING_ADDRESS = "TEST_ORDER_发货收货地址 600 号";

    private static final BigDecimal HISTORICAL_62_AMOUNT = new BigDecimal("1510.00");
    private static final int HISTORICAL_62_MAX_ID = 70;
    private static final BigDecimal NEW_ORDERS_AMOUNT = new BigDecimal("79.00");
    private static final int NEW_ORDER_COUNT = 8;

    @Value("${local.server.port}")
    private int port;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private VirtualOrderService virtualOrderService;

    @Autowired
    private PlatformTransactionManager transactionManager;

    private String baseUrl;
    private String loginPassword;

    private int baselineOrderCount;
    private int baselineItemCount;
    private int baselineMaxOrderId;
    private BigDecimal baselineOrderAmount;
    private List<Map<String, Object>> baselineOrderRows;
    private List<Map<String, Object>> baselineItemRows;

    private final List<Long> newOrderIds = new ArrayList<Long>();

    private long normalOrderId;
    private long notShippedOrderId;
    private long rollbackOrderId;
    private long otherFarmerOrderId;
    private long concurrentSameOrderId;
    private long concurrentDiffOrder1Id;
    private long concurrentDiffOrder2Id;
    private long disabledFarmerOrderId;

    @BeforeAll
    void beforeAll() {
        loginPassword = requiredEnv("YXNP_TEST_LOGIN_PASSWORD");
        baseUrl = "http://127.0.0.1:" + port;

        String database = jdbcTemplate.queryForObject("SELECT DATABASE()", String.class);
        String currentUser = jdbcTemplate.queryForObject("SELECT CURRENT_USER()", String.class);
        assertThat(database).isEqualTo(TEST_DB);
        assertThat(currentUser).isNotNull().startsWith(TESTER + "@");

        assertThat(scalar("SELECT COUNT(*) FROM information_schema.TRIGGERS "
                + "WHERE TRIGGER_SCHEMA = ?", TEST_DB)).isZero();
        assertThat(scalar("SELECT COUNT(*) FROM information_schema.STATISTICS "
                + "WHERE TABLE_SCHEMA = ? AND TABLE_NAME = 'virtual_order_item' "
                + "AND INDEX_NAME = 'uk_virtual_order_item_order_id' AND NON_UNIQUE = 0",
                TEST_DB)).as("一单一明细的唯一索引").isEqualTo(1);
        assertThat(scalar("SELECT COUNT(*) FROM (SELECT order_id FROM virtual_order_item "
                + "GROUP BY order_id HAVING COUNT(*) <> 1) x"))
                .as("全库不得存在多明细订单").isZero();
        assertThat(scalar("SELECT COUNT(*) FROM virtual_order_item i "
                + "LEFT JOIN virtual_order o ON o.id = i.order_id WHERE o.id IS NULL"))
                .as("不得存在孤儿明细").isZero();

        assertThat(scalar("SELECT COUNT(*) FROM virtual_order WHERE id <= ?",
                HISTORICAL_62_MAX_ID)).isEqualTo(62);
        assertThat(jdbcTemplate.queryForObject(
                "SELECT COALESCE(SUM(order_amount), 0) FROM virtual_order WHERE id <= ?",
                BigDecimal.class, HISTORICAL_62_MAX_ID))
                .isEqualByComparingTo(HISTORICAL_62_AMOUNT);
        assertThat(scalar("SELECT COUNT(*) FROM virtual_order WHERE id <= ? "
                + "AND (order_status <> 0 OR pay_status <> 0 OR pay_time IS NOT NULL)",
                HISTORICAL_62_MAX_ID)).as("历史62条订单应保持原始待确认、未支付").isZero();

        baselineOrderCount = countOrders();
        baselineItemCount = countItems();
        baselineMaxOrderId = jdbcTemplate.queryForObject(
                "SELECT COALESCE(MAX(id), 0) FROM virtual_order", Integer.class);
        baselineOrderAmount = sumAllOrderAmounts();
        baselineOrderRows = jdbcTemplate.queryForList(
                "SELECT * FROM virtual_order WHERE id <= ? ORDER BY id", baselineMaxOrderId);
        baselineItemRows = jdbcTemplate.queryForList(
                "SELECT * FROM virtual_order_item WHERE order_id <= ? ORDER BY id",
                baselineMaxOrderId);
        assertThat(baselineOrderRows).hasSize(baselineOrderCount);
        assertThat(baselineItemRows).hasSize(baselineItemCount);

        System.out.println("ORDER_SR_PRECONDITION database=" + database
                + " current_user=" + currentUser + " port=" + port
                + " baselineOrders=" + baselineOrderCount
                + " baselineItems=" + baselineItemCount
                + " baselineMaxId=" + baselineMaxOrderId
                + " baselineAmount=" + baselineOrderAmount
                + " original62=62");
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
        assertThat(testerConnectionsToOtherDatabases)
                .as("测试账号连接不得指向其他数据库").isZero();
        System.out.println("ORDER_SR_AFTER_ALL triggers=0 tester_connections_other_db=0"
                + " orders=" + countOrders() + " items=" + countItems()
                + " amount=" + sumAllOrderAmounts());
    }

    @Test
    @Order(1)
    void test01_isolationAndSchemaConstraintsAreVerified() {
        assertThat(jdbcTemplate.queryForObject("SELECT DATABASE()", String.class))
                .isEqualTo(TEST_DB);
        String currentUser = jdbcTemplate.queryForObject("SELECT CURRENT_USER()", String.class);
        assertThat(currentUser).isNotNull().startsWith(TESTER + "@");

        List<String> grantList = jdbcTemplate.queryForList("SHOW GRANTS", String.class);
        String grants = String.join("\n", grantList);
        assertThat(grants).contains("`yxnp_order_test`.*")
                .contains("`yxnp_order_test`.`virtual_order`")
                .contains("`yxnp_order_test`.`sys_user`")
                .doesNotContain("GRANT OPTION");

        boolean yxnpReadDenied = false;
        try {
            jdbcTemplate.queryForObject("SELECT COUNT(*) FROM yxnp.sys_user", Integer.class);
        } catch (DataAccessException expected) {
            yxnpReadDenied = true;
            assertThat(String.valueOf(expected.getMostSpecificCause().getMessage()))
                    .containsIgnoringCase("denied");
        }
        assertThat(yxnpReadDenied).as("测试账号不得能读取正式库 yxnp").isTrue();

        assertThat(count("sys_user")).isEqualTo(6);
        assertThat(count("supply_info")).isEqualTo(7);
        assertThat(scalar("SELECT COUNT(*) FROM sys_user WHERE id = ? AND role = 2 "
                + "AND status = 1", BUYER1_ID)).isEqualTo(1);
        assertThat(scalar("SELECT COUNT(*) FROM sys_user WHERE id = ? AND role = 1 "
                + "AND status = 1", FARMER1_ID)).isEqualTo(1);
        assertThat(scalar("SELECT COUNT(*) FROM sys_user WHERE id = ? AND role = 1 "
                + "AND status = 1", FARMER2_ID)).isEqualTo(1);
        assertThat(scalar("SELECT COUNT(*) FROM sys_user WHERE id = ? AND role = 1 "
                + "AND status = 1", DISABLED_FARMER_ID)).isEqualTo(1);
        assertThat(scalar("SELECT COUNT(*) FROM supply_info WHERE id = ? "
                + "AND farmer_id = ? AND audit_status = 1 AND shelf_status = 1",
                SUPPLY_FARMER1_ID, FARMER1_ID)).isEqualTo(1);
        assertThat(scalar("SELECT COUNT(*) FROM supply_info WHERE id = ? "
                + "AND farmer_id = ? AND audit_status = 1 AND shelf_status = 1",
                SUPPLY_FARMER2_ID, FARMER2_ID)).isEqualTo(1);
        assertThat(scalar("SELECT COUNT(*) FROM supply_info WHERE id = ? "
                + "AND farmer_id = ? AND audit_status = 1 AND shelf_status = 1",
                SUPPLY_DISABLED_FARMER_ID, DISABLED_FARMER_ID)).isEqualTo(1);

        System.out.println("ORDER_SR_ISOLATION database=" + TEST_DB
                + " current_user=" + currentUser + " grants_ok=true"
                + " yxnp_read_denied=true original62=62 schema_one_item_per_order=true");
    }

    @Test
    @Order(2)
    void test02_createEightNewTestOrdersAndConfirmOneThroughRealApi() throws Exception {
        TestSession buyer1 = login(BUYER1_USERNAME);
        TestSession farmer1 = login(FARMER1_USERNAME);

        int ordersBefore = countOrders();
        int itemsBefore = countItems();
        BigDecimal amountBefore = sumAllOrderAmounts();

        normalOrderId = createOrder(buyer1, SUPPLY_FARMER1_ID, "1");
        notShippedOrderId = createOrder(buyer1, SUPPLY_FARMER1_ID, "1");
        rollbackOrderId = createOrder(buyer1, SUPPLY_FARMER1_ID, "1");
        otherFarmerOrderId = createOrder(buyer1, SUPPLY_FARMER2_ID, "1");
        concurrentSameOrderId = createOrder(buyer1, SUPPLY_FARMER1_ID, "1");
        concurrentDiffOrder1Id = createOrder(buyer1, SUPPLY_FARMER1_ID, "1");
        concurrentDiffOrder2Id = createOrder(buyer1, SUPPLY_FARMER1_ID, "1");
        disabledFarmerOrderId = createOrder(buyer1, SUPPLY_DISABLED_FARMER_ID, "1");

        assertThat(newOrderIds).hasSize(NEW_ORDER_COUNT);
        assertThat(countOrders()).isEqualTo(ordersBefore + NEW_ORDER_COUNT);
        assertThat(countItems()).isEqualTo(itemsBefore + NEW_ORDER_COUNT);
        assertThat(sumAllOrderAmounts())
                .isEqualByComparingTo(amountBefore.add(NEW_ORDERS_AMOUNT));
        assertThat(scalar("SELECT COUNT(*) FROM virtual_order WHERE id > ? "
                + "AND (order_status <> 0 OR pay_status <> 0 OR pay_time IS NOT NULL)",
                baselineMaxOrderId)).isZero();

        HttpResult confirm = http(farmer1, "POST",
                "/api/orders/" + normalOrderId + "/confirm", null, null);
        JsonNode confirmed = assertSuccess(confirm);
        assertThat(confirmed.path("orderStatus").asInt()).isEqualTo(1);
        assertThat(confirmed.path("payStatus").asInt()).isZero();
        assertThat(confirmed.path("payTime").isNull()).isTrue();
        assertThat(scalar("SELECT COUNT(*) FROM virtual_order WHERE id = ? "
                + "AND order_status = 1 AND pay_status = 0 AND pay_time IS NULL",
                normalOrderId)).isEqualTo(1);

        // 状态1只表示“已确认待支付”，既不能发货，也不能收货。
        assertBusinessError(http(farmer1, "POST",
                "/api/orders/" + normalOrderId + "/ship", null, null),
                409, "ORDER_STATUS_CONFLICT");
        assertBusinessError(http(buyer1, "POST",
                "/api/orders/" + normalOrderId + "/receive", null, null),
                409, "ORDER_STATUS_CONFLICT");

        System.out.println("ORDER_SR_FIXTURES_CREATED count=" + newOrderIds.size()
                + " normal=" + normalOrderId + " notShipped=" + notShippedOrderId
                + " rollback=" + rollbackOrderId + " otherFarmer=" + otherFarmerOrderId
                + " concurrentSame=" + concurrentSameOrderId
                + " diff1=" + concurrentDiffOrder1Id + " diff2=" + concurrentDiffOrder2Id
                + " disabled=" + disabledFarmerOrderId
                + " ordersBefore=" + ordersBefore + " ordersAfter=" + countOrders()
                + " amountAdded=" + NEW_ORDERS_AMOUNT);
    }

    @Test
    @Order(3)
    void test03_shippingQueriesUseSessionRoleAndPagingValidation() throws Exception {
        TestSession buyer1 = login(BUYER1_USERNAME);
        TestSession buyer2 = login(BUYER2_USERNAME);
        TestSession farmer1 = login(FARMER1_USERNAME);
        TestSession admin = login(ADMIN_USERNAME);

        assertBusinessError(get(null, "/api/orders/farmer/shipping"),
                401, "UNAUTHENTICATED");
        assertBusinessError(get(null, "/api/orders/my/shipped"),
                401, "UNAUTHENTICATED");
        assertBusinessError(get(buyer1, "/api/orders/farmer/shipping"),
                403, "FORBIDDEN");
        assertBusinessError(get(farmer1, "/api/orders/my/shipped"),
                403, "FORBIDDEN");
        assertBusinessError(get(admin, "/api/orders/farmer/shipping"),
                403, "FORBIDDEN");
        assertBusinessError(get(admin, "/api/orders/my/shipped"),
                403, "FORBIDDEN");

        assertBusinessError(get(farmer1, "/api/orders/farmer/shipping?page=0"),
                400, "INVALID_REQUEST");
        assertBusinessError(get(farmer1, "/api/orders/farmer/shipping?pageSize=101"),
                400, "INVALID_REQUEST");
        assertBusinessError(get(farmer1, "/api/orders/farmer/shipping?sort=bad"),
                400, "INVALID_REQUEST");
        assertBusinessError(get(buyer1, "/api/orders/my/shipped?page=0"),
                400, "INVALID_REQUEST");
        assertBusinessError(get(buyer1, "/api/orders/my/shipped?pageSize=101"),
                400, "INVALID_REQUEST");

        JsonNode farmerData = assertSuccess(get(farmer1,
                "/api/orders/farmer/shipping?page=1&pageSize=100"));
        long expectedFarmerShipping = scalarLong("SELECT COUNT(*) FROM virtual_order o "
                + "WHERE o.order_status = 2 AND EXISTS (SELECT 1 FROM virtual_order_item i "
                + "JOIN supply_info s ON s.id = i.supply_info_id "
                + "WHERE i.order_id = o.id AND s.farmer_id = ?)", FARMER1_ID);
        assertThat(farmerData.path("total").asLong()).isEqualTo(expectedFarmerShipping);
        assertThat(farmerData.path("page").asInt()).isEqualTo(1);
        assertThat(farmerData.path("pageSize").asInt()).isEqualTo(100);
        assertThat(farmerData.path("totalPages").asLong())
                .isEqualTo(totalPages(expectedFarmerShipping, 100));
        for (Long id : newOrderIds) {
            assertThat(recordIds(farmerData)).doesNotContain(id);
        }

        JsonNode buyerData = assertSuccess(get(buyer1,
                "/api/orders/my/shipped?page=1&pageSize=100"));
        long expectedBuyerShipped = scalarLong("SELECT COUNT(*) FROM virtual_order "
                + "WHERE buyer_id = ? AND order_status = 3", BUYER1_ID);
        assertThat(buyerData.path("total").asLong()).isEqualTo(expectedBuyerShipped);
        assertThat(recordIds(buyerData)).doesNotContain(normalOrderId);
        for (JsonNode record : buyerData.path("records")) {
            assertThat(record.path("orderStatus").asInt()).isEqualTo(3);
        }

        JsonNode buyer2Data = assertSuccess(get(buyer2,
                "/api/orders/my/shipped?page=1&pageSize=100"));
        assertThat(buyer2Data.path("total").asLong()).isEqualTo(scalarLong(
                "SELECT COUNT(*) FROM virtual_order WHERE buyer_id = ? AND order_status = 3",
                BUYER2_ID));
    }

    @Test
    @Order(4)
    void test04_preparePaidFixturesAndVerifyFarmerShippingLists() throws Exception {
        Timestamp payTime = Timestamp.valueOf(LocalDateTime.now());
        for (Long id : newOrderIds) {
            int updated = jdbcTemplate.update("UPDATE virtual_order "
                            + "SET order_status = 2, pay_status = 1, pay_time = ? "
                            + "WHERE id = ? AND order_status IN (0, 1) AND pay_status = 0",
                    payTime, id);
            assertThat(updated).as("设置测试订单为已支付待发货 id=" + id).isEqualTo(1);
        }
        assertThat(scalar("SELECT COUNT(*) FROM virtual_order WHERE id > ? "
                        + "AND order_status = 2 AND pay_status = 1 AND pay_time IS NOT NULL",
                baselineMaxOrderId)).isEqualTo(NEW_ORDER_COUNT);

        TestSession buyer1 = login(BUYER1_USERNAME);
        TestSession buyer2 = login(BUYER2_USERNAME);
        TestSession farmer1 = login(FARMER1_USERNAME);
        TestSession farmer2 = login(FARMER2_USERNAME);

        JsonNode farmer1Data = assertSuccess(get(farmer1,
                "/api/orders/farmer/shipping?page=1&pageSize=100"));
        assertThat(farmer1Data.path("total").asLong()).isEqualTo(scalarLong(
                "SELECT COUNT(*) FROM virtual_order o WHERE o.order_status = 2 AND EXISTS "
                        + "(SELECT 1 FROM virtual_order_item i JOIN supply_info s "
                        + "ON s.id = i.supply_info_id WHERE i.order_id = o.id "
                        + "AND s.farmer_id = ?)", FARMER1_ID));
        List<Long> farmer1Ids = recordIds(farmer1Data);
        assertThat(farmer1Ids).contains(normalOrderId, notShippedOrderId, rollbackOrderId,
                concurrentSameOrderId, concurrentDiffOrder1Id, concurrentDiffOrder2Id);
        assertThat(farmer1Ids).doesNotContain(otherFarmerOrderId, disabledFarmerOrderId);
        for (JsonNode record : farmer1Data.path("records")) {
            assertThat(record.path("orderStatus").asInt()).isEqualTo(2);
            assertThat(record.path("payStatus").asInt()).isEqualTo(1);
            assertThat(record.path("shipTime").isNull()).isTrue();
            assertThat(record.path("receiveTime").isNull()).isTrue();
        }

        JsonNode farmer2Data = assertSuccess(get(farmer2,
                "/api/orders/farmer/shipping?page=1&pageSize=100"));
        assertThat(recordIds(farmer2Data)).contains(otherFarmerOrderId);
        assertThat(recordIds(farmer2Data)).doesNotContain(normalOrderId);

        JsonNode buyer1Shipped = assertSuccess(get(buyer1,
                "/api/orders/my/shipped?page=1&pageSize=100"));
        assertThat(buyer1Shipped.path("total").asLong()).isEqualTo(scalarLong(
                "SELECT COUNT(*) FROM virtual_order WHERE buyer_id = ? "
                        + "AND order_status = 3", BUYER1_ID));
        assertThat(recordIds(buyer1Shipped)).doesNotContain(normalOrderId);

        JsonNode buyer2Shipped = assertSuccess(get(buyer2,
                "/api/orders/my/shipped?page=1&pageSize=100"));
        assertThat(buyer2Shipped.path("total").asLong()).isEqualTo(scalarLong(
                "SELECT COUNT(*) FROM virtual_order WHERE buyer_id = ? "
                        + "AND order_status = 3", BUYER2_ID));

        System.out.println("ORDER_SR_QUERY_RULES verified=true anonymous=401 wrongRole=403"
                + " invalidPage=400 paging=true farmer1Shipping=" + farmer1Ids.size()
                + " farmer2HasOtherFarmer=" + recordIds(farmer2Data).contains(otherFarmerOrderId));
    }

    @Test
    @Order(5)
    void test05_shipAndReceivePermissionsAndPreconditionsAreEnforced() throws Exception {
        TestSession buyer1 = login(BUYER1_USERNAME);
        TestSession buyer2 = login(BUYER2_USERNAME);
        TestSession farmer1 = login(FARMER1_USERNAME);
        TestSession farmer2 = login(FARMER2_USERNAME);
        TestSession admin = login(ADMIN_USERNAME);

        assertBusinessError(http(buyer1, "POST",
                "/api/orders/" + normalOrderId + "/ship", null, null), 403, "FORBIDDEN");
        assertBusinessError(http(admin, "POST",
                "/api/orders/" + normalOrderId + "/ship", null, null), 403, "FORBIDDEN");
        assertBusinessError(http(farmer2, "POST",
                "/api/orders/" + normalOrderId + "/ship", null, null),
                403, "ORDER_ACCESS_DENIED");

        assertBusinessError(http(farmer1, "POST",
                "/api/orders/" + normalOrderId + "/receive", null, null),
                403, "FORBIDDEN");
        assertBusinessError(http(admin, "POST",
                "/api/orders/" + normalOrderId + "/receive", null, null),
                403, "FORBIDDEN");
        assertBusinessError(http(buyer2, "POST",
                "/api/orders/" + normalOrderId + "/receive", null, null),
                403, "ORDER_ACCESS_DENIED");

        assertBusinessError(http(farmer1, "POST",
                "/api/orders/999999/ship", null, null), 404, "ORDER_NOT_FOUND");
        assertBusinessError(http(buyer1, "POST",
                "/api/orders/999999/receive", null, null), 404, "ORDER_NOT_FOUND");
        assertBusinessError(http(farmer1, "POST",
                "/api/orders/0/ship", null, null), 400, "INVALID_REQUEST");
        assertBusinessError(http(buyer1, "POST",
                "/api/orders/" + notShippedOrderId + "/receive", null, null),
                409, "ORDER_STATUS_CONFLICT");

        assertThat(scalar("SELECT COUNT(*) FROM virtual_order WHERE id = ? "
                + "AND order_status = 2 AND pay_status = 1 AND ship_time IS NULL "
                + "AND receive_time IS NULL", normalOrderId)).isEqualTo(1);
        assertThat(scalar("SELECT COUNT(*) FROM virtual_order WHERE id = ? "
                + "AND order_status = 2 AND ship_time IS NULL", notShippedOrderId))
                .isEqualTo(1);

        System.out.println("ORDER_SR_PERMISSION buyerShip=403 adminShip=403"
                + " otherFarmerShip=403 buyerReceive=403 otherBuyerReceive=403"
                + " notFound=404 invalidId=400 receiveBeforeShip=409");
    }

    @Test
    @Order(6)
    void test06_farmerShipsAndBuyerSeesShippedOrder() throws Exception {
        TestSession buyer1 = login(BUYER1_USERNAME);
        TestSession buyer2 = login(BUYER2_USERNAME);
        TestSession farmer1 = login(FARMER1_USERNAME);

        Map<String, Object> beforeOrder = jdbcTemplate.queryForMap(
                "SELECT * FROM virtual_order WHERE id = ?", normalOrderId);
        Map<String, Object> beforeItem = jdbcTemplate.queryForMap(
                "SELECT * FROM virtual_order_item WHERE order_id = ?", normalOrderId);
        LocalDateTime beforeTime = LocalDateTime.now();
        HttpResult result = http(farmer1, "POST",
                "/api/orders/" + normalOrderId + "/ship", null, null);
        LocalDateTime afterTime = LocalDateTime.now();

        JsonNode data = assertSuccess(result);
        assertThat(data.path("orderId").asLong()).isEqualTo(normalOrderId);
        assertThat(data.path("orderStatus").asInt()).isEqualTo(3);
        assertThat(data.path("payStatus").asInt()).isEqualTo(1);
        assertThat(data.path("shipTime").isNull()).isFalse();
        assertThat(data.path("receiveTime").isNull()).isTrue();

        Map<String, Object> afterOrder = jdbcTemplate.queryForMap(
                "SELECT * FROM virtual_order WHERE id = ?", normalOrderId);
        assertThat(intValue(afterOrder.get("order_status"))).isEqualTo(3);
        assertThat(intValue(afterOrder.get("pay_status"))).isEqualTo(1);
        assertThat(afterOrder.get("ship_time")).isNotNull();
        assertThat(afterOrder.get("receive_time")).isNull();
        assertOnlyFieldsChanged(beforeOrder, afterOrder,
                "order_status", "ship_time", "update_time");
        assertThat(jdbcTemplate.queryForMap(
                "SELECT * FROM virtual_order_item WHERE order_id = ?", normalOrderId))
                .isEqualTo(beforeItem);

        LocalDateTime shipTime = toLocalDateTime(afterOrder.get("ship_time"));
        // DATETIME(0) 会按秒存储，取整边界允许 2 秒误差，避免把合法的服务端时间误判为越界。
        assertThat(shipTime.isBefore(beforeTime.minusSeconds(2))).isFalse();
        assertThat(shipTime.isAfter(afterTime.plusSeconds(2))).isFalse();

        JsonNode shipped = assertSuccess(get(buyer1,
                "/api/orders/my/shipped?page=1&pageSize=100"));
        assertThat(recordIds(shipped)).contains(normalOrderId);
        assertThat(shipped.path("total").asLong()).isEqualTo(scalarLong(
                "SELECT COUNT(*) FROM virtual_order WHERE buyer_id = ? "
                        + "AND order_status = 3", BUYER1_ID));
        for (JsonNode record : shipped.path("records")) {
            assertThat(record.path("orderStatus").asInt()).isEqualTo(3);
            if (record.path("orderId").asLong() == normalOrderId) {
                assertThat(record.path("shipTime").isNull()).isFalse();
            }
        }

        JsonNode buyer2Shipped = assertSuccess(get(buyer2,
                "/api/orders/my/shipped?page=1&pageSize=100"));
        assertThat(recordIds(buyer2Shipped)).doesNotContain(normalOrderId);

        JsonNode farmerShipping = assertSuccess(get(farmer1,
                "/api/orders/farmer/shipping?page=1&pageSize=100"));
        assertThat(recordIds(farmerShipping)).doesNotContain(normalOrderId);

        assertBusinessError(http(farmer1, "POST",
                "/api/orders/" + normalOrderId + "/ship", null, null),
                409, "ORDER_ALREADY_SHIPPED");
        assertBusinessError(http(farmer1, "POST",
                "/api/orders/" + normalOrderId + "/confirm", null, null),
                409, "ORDER_STATUS_CONFLICT");
        assertThat(scalar("SELECT COUNT(*) FROM virtual_order WHERE id = ? "
                + "AND order_status = 3 AND ship_time IS NOT NULL", normalOrderId))
                .isEqualTo(1);

        System.out.println("ORDER_SR_SHIP normal=" + normalOrderId
                + " http=200 status=3 payStatus=1 shipTimeSet=true"
                + " repeatShip=409/ORDER_ALREADY_SHIPPED confirmAfterShip=409"
                + " buyerShippedListContains=true buyer2CannotSee=true");
    }

    @Test
    @Order(7)
    void test07_buyerReceivesAndRepeatReceiveIsRejected() throws Exception {
        TestSession buyer1 = login(BUYER1_USERNAME);
        TestSession farmer1 = login(FARMER1_USERNAME);
        Map<String, Object> beforeOrder = jdbcTemplate.queryForMap(
                "SELECT * FROM virtual_order WHERE id = ?", normalOrderId);
        Map<String, Object> beforeItem = jdbcTemplate.queryForMap(
                "SELECT * FROM virtual_order_item WHERE order_id = ?", normalOrderId);
        LocalDateTime beforeTime = LocalDateTime.now();
        HttpResult result = http(buyer1, "POST",
                "/api/orders/" + normalOrderId + "/receive", null, null);
        LocalDateTime afterTime = LocalDateTime.now();

        JsonNode data = assertSuccess(result);
        assertThat(data.path("orderId").asLong()).isEqualTo(normalOrderId);
        assertThat(data.path("orderStatus").asInt()).isEqualTo(4);
        assertThat(data.path("payStatus").asInt()).isEqualTo(1);
        assertThat(data.path("receiveTime").isNull()).isFalse();
        assertThat(data.path("shipTime").isNull()).isFalse();

        Map<String, Object> afterOrder = jdbcTemplate.queryForMap(
                "SELECT * FROM virtual_order WHERE id = ?", normalOrderId);
        assertThat(intValue(afterOrder.get("order_status"))).isEqualTo(4);
        assertThat(intValue(afterOrder.get("pay_status"))).isEqualTo(1);
        assertThat(afterOrder.get("ship_time")).isEqualTo(beforeOrder.get("ship_time"));
        assertThat(afterOrder.get("receive_time")).isNotNull();
        assertOnlyFieldsChanged(beforeOrder, afterOrder,
                "order_status", "receive_time", "update_time");
        assertThat(jdbcTemplate.queryForMap(
                "SELECT * FROM virtual_order_item WHERE order_id = ?", normalOrderId))
                .isEqualTo(beforeItem);

        LocalDateTime receiveTime = toLocalDateTime(afterOrder.get("receive_time"));
        assertThat(receiveTime.isBefore(beforeTime.minusSeconds(2))).isFalse();
        assertThat(receiveTime.isAfter(afterTime.plusSeconds(2))).isFalse();

        assertBusinessError(http(buyer1, "POST",
                "/api/orders/" + normalOrderId + "/receive", null, null),
                409, "ORDER_ALREADY_RECEIVED");
        assertBusinessError(http(farmer1, "POST",
                "/api/orders/" + normalOrderId + "/ship", null, null),
                409, "ORDER_STATUS_CONFLICT");
        assertThat(scalar("SELECT COUNT(*) FROM virtual_order WHERE id = ? "
                + "AND order_status = 4 AND ship_time IS NOT NULL "
                + "AND receive_time IS NOT NULL", normalOrderId)).isEqualTo(1);

        JsonNode shipped = assertSuccess(get(buyer1,
                "/api/orders/my/shipped?page=1&pageSize=100"));
        assertThat(recordIds(shipped)).doesNotContain(normalOrderId);

        System.out.println("ORDER_SR_RECEIVE normal=" + normalOrderId
                + " http=200 status=4 payStatus=1 receiveTimeSet=true"
                + " repeatReceive=409/ORDER_ALREADY_RECEIVED"
                + " removedFromShippedList=true");
    }

    @Test
    @Order(8)
    void test08_transactionRollbackKeepsOrderUnshipped() {
        assertThat(scalar("SELECT COUNT(*) FROM virtual_order WHERE id = ? "
                + "AND order_status = 2 AND ship_time IS NULL AND pay_status = 1",
                rollbackOrderId)).isEqualTo(1);
        Map<String, Object> before = jdbcTemplate.queryForMap(
                "SELECT * FROM virtual_order WHERE id = ?", rollbackOrderId);

        final TransactionTemplate rollbackTemplate = new TransactionTemplate(transactionManager);
        boolean forced = false;
        try {
            rollbackTemplate.execute(status -> {
                OrderDetailResponse shipped = virtualOrderService.shipOrder(FARMER1_ID,
                        rollbackOrderId);
                assertThat(shipped.getOrderStatus()).isEqualTo(3);
                throw new IllegalStateException("FORCED_ROLLBACK_AFTER_REAL_SHIP_UPDATE");
            });
        } catch (IllegalStateException expected) {
            forced = true;
            assertThat(expected.getMessage()).contains("FORCED_ROLLBACK_AFTER_REAL_SHIP_UPDATE");
        }
        assertThat(forced).as("必须实际抛出强制回滚异常").isTrue();

        Map<String, Object> after = jdbcTemplate.queryForMap(
                "SELECT * FROM virtual_order WHERE id = ?", rollbackOrderId);
        assertThat(intValue(after.get("order_status"))).isEqualTo(2);
        assertThat(after.get("ship_time")).isNull();
        assertThat(after.get("receive_time")).isNull();
        assertThat(after).isEqualTo(before);

        System.out.println("ORDER_SR_ROLLBACK order=" + rollbackOrderId
                + " realShipServiceCalled=true forcedException=true"
                + " statusAfterRollback=2 shipTimeNull=true unchanged=true");
    }

    @Test
    @Order(9)
    void test09_otherFarmerOwnOrderShipsWithoutTouchingFarmer1Orders() throws Exception {
        TestSession buyer1 = login(BUYER1_USERNAME);
        TestSession farmer1 = login(FARMER1_USERNAME);
        TestSession farmer2 = login(FARMER2_USERNAME);

        assertBusinessError(http(farmer1, "POST",
                "/api/orders/" + otherFarmerOrderId + "/ship", null, null),
                403, "ORDER_ACCESS_DENIED");

        HttpResult result = http(farmer2, "POST",
                "/api/orders/" + otherFarmerOrderId + "/ship", null, null);
        JsonNode data = assertSuccess(result);
        assertThat(data.path("orderStatus").asInt()).isEqualTo(3);
        assertThat(data.path("farmerId").asLong()).isEqualTo(FARMER2_ID);

        JsonNode farmer1Shipping = assertSuccess(get(farmer1,
                "/api/orders/farmer/shipping?page=1&pageSize=100"));
        assertThat(recordIds(farmer1Shipping)).doesNotContain(otherFarmerOrderId);
        JsonNode farmer2Shipping = assertSuccess(get(farmer2,
                "/api/orders/farmer/shipping?page=1&pageSize=100"));
        assertThat(recordIds(farmer2Shipping)).doesNotContain(otherFarmerOrderId);
        JsonNode buyer1Shipped = assertSuccess(get(buyer1,
                "/api/orders/my/shipped?page=1&pageSize=100"));
        assertThat(recordIds(buyer1Shipped)).contains(otherFarmerOrderId);

        assertThat(scalar("SELECT COUNT(*) FROM virtual_order WHERE id = ? "
                + "AND order_status = 3 AND pay_status = 1 AND ship_time IS NOT NULL "
                + "AND receive_time IS NULL", otherFarmerOrderId)).isEqualTo(1);
        assertThat(scalar("SELECT COUNT(*) FROM virtual_order WHERE id = ? "
                + "AND order_status = 4", normalOrderId)).isEqualTo(1);

        System.out.println("ORDER_SR_FARMER_ISOLATION otherFarmer=" + otherFarmerOrderId
                + " farmer2Ship=200 status=3 farmer1Ship=403"
                + " farmer1CannotSeeOrder=true normalOrderUntouched=true");
    }

    @Test
    @Order(10)
    void test10_disabledFarmerCannotShipAndIsRestored() throws Exception {
        assertThat(scalar("SELECT COUNT(*) FROM sys_user WHERE id = ? AND status = 1",
                DISABLED_FARMER_ID)).isEqualTo(1);

        TestSession disabledFarmer = login(DISABLED_FARMER_USERNAME);
        JsonNode before = assertSuccess(get(disabledFarmer,
                "/api/orders/farmer/shipping?page=1&pageSize=100"));
        assertThat(recordIds(before)).contains(disabledFarmerOrderId);

        int disabled = jdbcTemplate.update(
                "UPDATE sys_user SET status = 0 WHERE id = ? AND status = 1",
                DISABLED_FARMER_ID);
        assertThat(disabled).isEqualTo(1);
        try {
            assertBusinessError(http(disabledFarmer, "POST",
                    "/api/orders/" + disabledFarmerOrderId + "/ship", null, null),
                    403, "ACCOUNT_DISABLED");
            assertThat(scalar("SELECT COUNT(*) FROM virtual_order WHERE id = ? "
                    + "AND order_status = 2 AND ship_time IS NULL",
                    disabledFarmerOrderId)).isEqualTo(1);

            assertBusinessError(get(disabledFarmer, "/api/orders/farmer/shipping"),
                    401, "UNAUTHENTICATED");
        } finally {
            int restored = jdbcTemplate.update(
                    "UPDATE sys_user SET status = 1 WHERE id = ? AND status = 0",
                    DISABLED_FARMER_ID);
            assertThat(restored).isEqualTo(1);
        }

        assertThat(scalar("SELECT COUNT(*) FROM sys_user WHERE id = ? AND status = 1",
                DISABLED_FARMER_ID)).isEqualTo(1);
        TestSession reLogin = login(DISABLED_FARMER_USERNAME);
        assertSuccess(get(reLogin, "/api/orders/farmer/shipping?page=1&pageSize=10"));

        System.out.println("ORDER_SR_DISABLED order=" + disabledFarmerOrderId
                + " beforeDisableQuery=200 shipWhenDisabled=403/ACCOUNT_DISABLED"
                + " nextRequestAfterInvalidate=401/UNAUTHENTICATED"
                + " statusRestored=1 orderRemainsStatus2=true");
    }

    @Test
    @Order(11)
    void test11_concurrentSameOrderShipAndReceiveHaveSingleWinner() throws Exception {
        TestSession shipA = login(FARMER1_USERNAME);
        TestSession shipB = login(FARMER1_USERNAME);
        List<HttpResult> shipResults = concurrent(shipA, shipB,
                "/api/orders/" + concurrentSameOrderId + "/ship",
                "/api/orders/" + concurrentSameOrderId + "/ship", "POST");
        int shipSuccess = 0;
        int shipConflict = 0;
        String shipConflictCode = null;
        for (HttpResult result : shipResults) {
            if (result.status == 200) {
                shipSuccess++;
            } else if (result.status == 409) {
                shipConflict++;
                shipConflictCode = result.json.path("code").asText();
            }
        }
        assertThat(shipSuccess).as("并发发货只能有一次成功").isEqualTo(1);
        assertThat(shipConflict).as("另一个并发发货应得到409").isEqualTo(1);
        assertThat(shipConflictCode).isEqualTo("ORDER_ALREADY_SHIPPED");
        assertThat(scalar("SELECT COUNT(*) FROM virtual_order WHERE id = ? "
                + "AND order_status = 3 AND pay_status = 1 AND ship_time IS NOT NULL",
                concurrentSameOrderId)).isEqualTo(1);

        TestSession receiveA = login(BUYER1_USERNAME);
        TestSession receiveB = login(BUYER1_USERNAME);
        List<HttpResult> receiveResults = concurrent(receiveA, receiveB,
                "/api/orders/" + concurrentSameOrderId + "/receive",
                "/api/orders/" + concurrentSameOrderId + "/receive", "POST");
        int receiveSuccess = 0;
        int receiveConflict = 0;
        String receiveConflictCode = null;
        for (HttpResult result : receiveResults) {
            if (result.status == 200) {
                receiveSuccess++;
            } else if (result.status == 409) {
                receiveConflict++;
                receiveConflictCode = result.json.path("code").asText();
            }
        }
        assertThat(receiveSuccess).as("并发收货只能有一次成功").isEqualTo(1);
        assertThat(receiveConflict).as("另一个并发收货应得到409").isEqualTo(1);
        assertThat(receiveConflictCode).isEqualTo("ORDER_ALREADY_RECEIVED");
        assertThat(scalar("SELECT COUNT(*) FROM virtual_order WHERE id = ? "
                + "AND order_status = 4 AND ship_time IS NOT NULL "
                + "AND receive_time IS NOT NULL", concurrentSameOrderId)).isEqualTo(1);

        System.out.println("ORDER_SR_CONCURRENT_SAME order=" + concurrentSameOrderId
                + " shipRequests=2 shipHttp=200,409 shipSuccess=1 shipConflict=1"
                + " shipCode=" + shipConflictCode
                + " receiveRequests=2 receiveHttp=200,409 receiveSuccess=1"
                + " receiveConflict=1 receiveCode=" + receiveConflictCode
                + " finalStatus=4");
    }

    @Test
    @Order(12)
    void test12_concurrentDifferentOrdersSucceedIndependently() throws Exception {
        TestSession shipA = login(FARMER1_USERNAME);
        TestSession shipB = login(FARMER1_USERNAME);
        List<HttpResult> shipResults = concurrent(shipA, shipB,
                "/api/orders/" + concurrentDiffOrder1Id + "/ship",
                "/api/orders/" + concurrentDiffOrder2Id + "/ship", "POST");
        assertThat(shipResults.get(0).status).isEqualTo(200);
        assertThat(shipResults.get(1).status).isEqualTo(200);
        assertThat(scalar("SELECT COUNT(*) FROM virtual_order WHERE id IN (?, ?) "
                        + "AND order_status = 3 AND ship_time IS NOT NULL",
                concurrentDiffOrder1Id, concurrentDiffOrder2Id)).isEqualTo(2);

        TestSession receiveA = login(BUYER1_USERNAME);
        TestSession receiveB = login(BUYER1_USERNAME);
        List<HttpResult> receiveResults = concurrent(receiveA, receiveB,
                "/api/orders/" + concurrentDiffOrder1Id + "/receive",
                "/api/orders/" + concurrentDiffOrder2Id + "/receive", "POST");
        assertThat(receiveResults.get(0).status).isEqualTo(200);
        assertThat(receiveResults.get(1).status).isEqualTo(200);
        assertThat(scalar("SELECT COUNT(*) FROM virtual_order WHERE id IN (?, ?) "
                        + "AND order_status = 4 AND receive_time IS NOT NULL",
                concurrentDiffOrder1Id, concurrentDiffOrder2Id)).isEqualTo(2);

        System.out.println("ORDER_SR_CONCURRENT_DIFF orders=" + concurrentDiffOrder1Id
                + "," + concurrentDiffOrder2Id
                + " shipRequests=2 shipHttp=200,200 receiveRequests=2"
                + " receiveHttp=200,200 finalStatuses=4,4");
    }

    @Test
    @Order(13)
    void test13_finalIntegrityAndAllHistoricalRowsPreserved() {
        assertThat(countOrders()).isEqualTo(baselineOrderCount + NEW_ORDER_COUNT);
        assertThat(countItems()).isEqualTo(baselineItemCount + NEW_ORDER_COUNT);
        assertThat(sumAllOrderAmounts())
                .isEqualByComparingTo(baselineOrderAmount.add(NEW_ORDERS_AMOUNT));

        List<Map<String, Object>> afterOrderRows = jdbcTemplate.queryForList(
                "SELECT * FROM virtual_order WHERE id <= ? ORDER BY id", baselineMaxOrderId);
        List<Map<String, Object>> afterItemRows = jdbcTemplate.queryForList(
                "SELECT * FROM virtual_order_item WHERE order_id <= ? ORDER BY id",
                baselineMaxOrderId);
        assertThat(String.valueOf(afterOrderRows)).as("原有基线订单不得变化")
                .isEqualTo(String.valueOf(baselineOrderRows));
        assertThat(String.valueOf(afterItemRows)).as("原有基线明细不得变化")
                .isEqualTo(String.valueOf(baselineItemRows));

        assertThat(scalar("SELECT COUNT(*) FROM virtual_order WHERE id <= ?",
                HISTORICAL_62_MAX_ID)).isEqualTo(62);
        assertThat(jdbcTemplate.queryForObject(
                "SELECT COALESCE(SUM(order_amount), 0) FROM virtual_order WHERE id <= ?",
                BigDecimal.class, HISTORICAL_62_MAX_ID))
                .isEqualByComparingTo(HISTORICAL_62_AMOUNT);
        assertThat(scalar("SELECT COUNT(*) FROM virtual_order WHERE id <= ? "
                + "AND (order_status <> 0 OR pay_status <> 0 OR pay_time IS NOT NULL)",
                HISTORICAL_62_MAX_ID)).isZero();

        assertThat(scalar("SELECT COUNT(*) FROM virtual_order WHERE id > ?",
                baselineMaxOrderId)).isEqualTo(NEW_ORDER_COUNT);
        assertThat(scalar("SELECT COUNT(*) FROM virtual_order WHERE id > ? "
                + "AND pay_status = 1 AND pay_method = 'SIMULATED' AND pay_time IS NOT NULL",
                baselineMaxOrderId)).isEqualTo(NEW_ORDER_COUNT);
        assertThat(scalar("SELECT COUNT(*) FROM virtual_order WHERE id > ? "
                + "AND contact_name = ?", baselineMaxOrderId, CONTACT_NAME))
                .isEqualTo(NEW_ORDER_COUNT);

        assertThat(scalar("SELECT COUNT(*) FROM virtual_order_item i "
                + "LEFT JOIN virtual_order o ON o.id = i.order_id WHERE o.id IS NULL")).isZero();
        assertThat(scalar("SELECT COUNT(*) FROM virtual_order o "
                + "LEFT JOIN virtual_order_item i ON i.order_id = o.id WHERE i.id IS NULL")).isZero();
        assertThat(scalar("SELECT COUNT(*) FROM (SELECT order_id FROM virtual_order_item "
                + "GROUP BY order_id HAVING COUNT(*) <> 1) x")).isZero();
        assertThat(scalar("SELECT COUNT(*) FROM (SELECT order_no FROM virtual_order "
                + "GROUP BY order_no HAVING COUNT(*) <> 1) x")).isZero();
        assertThat(scalar("SELECT COUNT(*) FROM virtual_order o "
                + "JOIN virtual_order_item i ON i.order_id = o.id "
                + "JOIN supply_info s ON s.id = i.supply_info_id "
                + "WHERE i.supply_info_id <> o.supply_info_id "
                + "OR i.product_name <> s.product_name OR i.product_price <> s.price "
                + "OR i.unit <> s.unit OR i.subtotal <> ROUND(i.quantity * i.product_price, 2) "
                + "OR o.order_amount <> i.subtotal OR o.farmer_id <> s.farmer_id"))
                .isZero();

        assertThat(scalar("SELECT order_status FROM virtual_order WHERE id = ?",
                normalOrderId)).isEqualTo(4);
        assertThat(scalar("SELECT order_status FROM virtual_order WHERE id = ?",
                concurrentSameOrderId)).isEqualTo(4);
        assertThat(scalar("SELECT order_status FROM virtual_order WHERE id = ?",
                concurrentDiffOrder1Id)).isEqualTo(4);
        assertThat(scalar("SELECT order_status FROM virtual_order WHERE id = ?",
                concurrentDiffOrder2Id)).isEqualTo(4);
        assertThat(scalar("SELECT COUNT(*) FROM virtual_order WHERE id IN (?, ?, ?) "
                + "AND order_status = 2 AND ship_time IS NULL AND receive_time IS NULL",
                notShippedOrderId, rollbackOrderId, disabledFarmerOrderId)).isEqualTo(3);
        assertThat(scalar("SELECT COUNT(*) FROM virtual_order WHERE id = ? "
                + "AND order_status = 3 AND ship_time IS NOT NULL AND receive_time IS NULL",
                otherFarmerOrderId)).isEqualTo(1);

        assertThat(scalar("SELECT COUNT(*) FROM virtual_order WHERE id > ? "
                + "AND order_status = 4 AND ship_time IS NOT NULL "
                + "AND receive_time IS NOT NULL", baselineMaxOrderId))
                .as("本轮4个已完成订单时间完整").isEqualTo(4);
        assertThat(scalar("SELECT COUNT(*) FROM information_schema.TRIGGERS "
                + "WHERE TRIGGER_SCHEMA = ?", TEST_DB)).isZero();

        System.out.println("ORDER_SR_FINAL orders=" + countOrders()
                + " items=" + countItems() + " amount=" + sumAllOrderAmounts()
                + " baselineOrders=" + baselineOrderCount
                + " baselineUnchanged=true original62Intact=true"
                + " newOrders=" + NEW_ORDER_COUNT + " newAmount=" + NEW_ORDERS_AMOUNT
                + " statusDistribution=" + statusDistribution()
                + " orphan=0 duplicate=0 snapshotMismatch=0 triggers=0");
    }

    @Test
    @Order(14)
    void test14StateMachineAndUnpaidShipGuardThroughRealHttp() throws Exception {
        TestSession buyer = login(BUYER1_USERNAME);
        TestSession farmer = login(FARMER1_USERNAME);
        long orderId = createOrder(buyer, SUPPLY_FARMER1_ID, "1");

        assertBusinessError(http(farmer, "POST", "/api/orders/" + orderId + "/ship", null, null),
                409, "ORDER_STATUS_CONFLICT");
        assertBusinessError(http(buyer, "POST", "/api/orders/" + orderId + "/receive", null, null),
                409, "ORDER_STATUS_CONFLICT");

        assertSuccess(http(farmer, "POST", "/api/orders/" + orderId + "/confirm", null, null));
        assertThat(scalar("SELECT order_status FROM virtual_order WHERE id = ?", orderId))
                .isEqualTo(1);

        assertBusinessError(http(farmer, "POST", "/api/orders/" + orderId + "/ship", null, null),
                409, "ORDER_STATUS_CONFLICT");
        assertBusinessError(http(buyer, "POST", "/api/orders/" + orderId + "/receive", null, null),
                409, "ORDER_STATUS_CONFLICT");

        // 模拟异常数据：状态声称“待发货”，但支付状态仍为0。支付接口尚未实现，
        // 这里只把本轮新建订单准备成未支付的可发货状态，验证服务端不能把货发出去。
        assertThat(jdbcTemplate.update("UPDATE virtual_order SET order_status = 2 "
                + "WHERE id = ? AND order_status = 1 AND pay_status = 0", orderId)).isEqualTo(1);
        assertBusinessError(http(farmer, "POST", "/api/orders/" + orderId + "/ship", null, null),
                409, "ORDER_NOT_PAID");
        assertThat(scalar("SELECT COUNT(*) FROM virtual_order WHERE id = ? "
                + "AND order_status = 2 AND pay_status = 0 AND ship_time IS NULL", orderId))
                .isEqualTo(1);

        // 仅本轮新建订单的测试夹具：进入既有的 2=已支付待发货 状态，不代表新增支付业务。
        assertThat(jdbcTemplate.update("UPDATE virtual_order SET pay_status = 1, pay_time = ? "
                + "WHERE id = ? AND order_status = 2 AND pay_status = 0",
                Timestamp.valueOf(LocalDateTime.now()), orderId)).isEqualTo(1);
        Map<String, Object> paidPending = jdbcTemplate.queryForMap(
                "SELECT * FROM virtual_order WHERE id = ?", orderId);
        Map<String, Object> paidPendingItem = jdbcTemplate.queryForMap(
                "SELECT * FROM virtual_order_item WHERE order_id = ?", orderId);

        assertSuccess(http(farmer, "POST", "/api/orders/" + orderId + "/ship", null, null));
        Map<String, Object> shipped = jdbcTemplate.queryForMap(
                "SELECT * FROM virtual_order WHERE id = ?", orderId);
        assertOnlyFieldsChanged(paidPending, shipped,
                "order_status", "ship_time", "update_time");
        assertThat(shipped.get("order_status")).isEqualTo(3);
        assertThat(shipped.get("ship_time")).isNotNull();
        assertThat(String.valueOf(jdbcTemplate.queryForMap(
                "SELECT * FROM virtual_order_item WHERE order_id = ?", orderId)))
                .isEqualTo(String.valueOf(paidPendingItem));
        assertBusinessError(http(farmer, "POST", "/api/orders/" + orderId + "/ship", null, null),
                409, "ORDER_ALREADY_SHIPPED");

        assertSuccess(http(buyer, "POST", "/api/orders/" + orderId + "/receive", null, null));
        Map<String, Object> received = jdbcTemplate.queryForMap(
                "SELECT * FROM virtual_order WHERE id = ?", orderId);
        assertOnlyFieldsChanged(shipped, received,
                "order_status", "receive_time", "update_time");
        assertThat(received.get("order_status")).isEqualTo(4);
        assertThat(received.get("receive_time")).isNotNull();
        assertThat(received.get("pay_status")).isEqualTo(1);
        assertThat(paidPending.get("pay_time")).isNotNull();
        assertBusinessError(http(buyer, "POST", "/api/orders/" + orderId + "/receive", null, null),
                409, "ORDER_ALREADY_RECEIVED");
        assertBusinessError(http(farmer, "POST", "/api/orders/" + orderId + "/ship", null, null),
                409, "ORDER_STATUS_CONFLICT");

        System.out.println("ORDER_ACCEPTANCE_STATE_MACHINE orderId=" + orderId
                + " 0ship=409/CONFLICT 0receive=409/CONFLICT 1ship=409/CONFLICT "
                + " 1receive=409/CONFLICT 2pay0ship=409/ORDER_NOT_PAID "
                + " 2pay1ship=200 3shipAgain=409/ALREADY_SHIPPED "
                + " 3receive=200 4receiveAgain=409/ALREADY_RECEIVED "
                + " 4ship=409/CONFLICT payUnchanged=true snapshotUnchanged=true");
    }

    @Test
    @Order(15)
    void test15ForcedRollbackAfterConfirmShipReceiveRestoresDatabase() throws Exception {
        TestSession buyer = login(BUYER1_USERNAME);
        TestSession farmer = login(FARMER1_USERNAME);
        long orderId = createOrder(buyer, SUPPLY_FARMER1_ID, "1");
        TransactionTemplate tx = new TransactionTemplate(transactionManager);

        Map<String, Object> pendingBefore = jdbcTemplate.queryForMap(
                "SELECT * FROM virtual_order WHERE id = ?", orderId);
        Map<String, Object> pendingItemBefore = jdbcTemplate.queryForMap(
                "SELECT * FROM virtual_order_item WHERE order_id = ?", orderId);
        final String confirmFailure = "FORCED_ROLLBACK_AFTER_CONFIRM_" + orderId;
        try {
            tx.execute(status -> {
                OrderDetailResponse response = virtualOrderService.confirmOrder(FARMER1_ID, orderId);
                assertThat(response.getOrderStatus()).isEqualTo(1);
                throw new IllegalStateException(confirmFailure);
            });
            throw new AssertionError("确认回滚事务未抛出预期异常");
        } catch (IllegalStateException expected) {
            assertThat(expected.getMessage()).isEqualTo(confirmFailure);
        }
        assertThat(String.valueOf(jdbcTemplate.queryForMap(
                "SELECT * FROM virtual_order WHERE id = ?", orderId)))
                .as("确认事务回滚后订单应恢复").isEqualTo(String.valueOf(pendingBefore));
        assertThat(String.valueOf(jdbcTemplate.queryForMap(
                "SELECT * FROM virtual_order_item WHERE order_id = ?", orderId)))
                .isEqualTo(String.valueOf(pendingItemBefore));

        assertSuccess(http(farmer, "POST", "/api/orders/" + orderId + "/confirm", null, null));
        assertThat(jdbcTemplate.update("UPDATE virtual_order SET order_status = 2, pay_status = 1, "
                + "pay_time = ? WHERE id = ? AND order_status = 1 AND pay_status = 0",
                Timestamp.valueOf(LocalDateTime.now()), orderId)).isEqualTo(1);
        Map<String, Object> paidPendingBefore = jdbcTemplate.queryForMap(
                "SELECT * FROM virtual_order WHERE id = ?", orderId);
        final String shipFailure = "FORCED_ROLLBACK_AFTER_SHIP_" + orderId;
        try {
            tx.execute(status -> {
                OrderDetailResponse response = virtualOrderService.shipOrder(FARMER1_ID, orderId);
                assertThat(response.getOrderStatus()).isEqualTo(3);
                throw new IllegalStateException(shipFailure);
            });
            throw new AssertionError("发货回滚事务未抛出预期异常");
        } catch (IllegalStateException expected) {
            assertThat(expected.getMessage()).isEqualTo(shipFailure);
        }
        assertThat(String.valueOf(jdbcTemplate.queryForMap(
                "SELECT * FROM virtual_order WHERE id = ?", orderId)))
                .as("发货事务回滚后订单应恢复").isEqualTo(String.valueOf(paidPendingBefore));

        assertSuccess(http(farmer, "POST", "/api/orders/" + orderId + "/ship", null, null));
        Map<String, Object> shippedBefore = jdbcTemplate.queryForMap(
                "SELECT * FROM virtual_order WHERE id = ?", orderId);
        final String receiveFailure = "FORCED_ROLLBACK_AFTER_RECEIVE_" + orderId;
        try {
            tx.execute(status -> {
                OrderDetailResponse response = virtualOrderService.receiveOrder(BUYER1_ID, orderId);
                assertThat(response.getOrderStatus()).isEqualTo(4);
                throw new IllegalStateException(receiveFailure);
            });
            throw new AssertionError("收货回滚事务未抛出预期异常");
        } catch (IllegalStateException expected) {
            assertThat(expected.getMessage()).isEqualTo(receiveFailure);
        }
        assertThat(String.valueOf(jdbcTemplate.queryForMap(
                "SELECT * FROM virtual_order WHERE id = ?", orderId)))
                .as("收货事务回滚后订单应恢复").isEqualTo(String.valueOf(shippedBefore));

        assertSuccess(http(buyer, "POST", "/api/orders/" + orderId + "/receive", null, null));
        assertThat(scalar("SELECT order_status FROM virtual_order WHERE id = ?", orderId))
                .isEqualTo(4);
        assertThat(scalar("SELECT COUNT(*) FROM virtual_order WHERE id = ? "
                + "AND pay_status = 1 AND ship_time IS NOT NULL AND receive_time IS NOT NULL",
                orderId)).isEqualTo(1);

        System.out.println("ORDER_ACCEPTANCE_ROLLBACK orderId=" + orderId
                + " confirmRollbackStatus=0 shipRollbackStatus=2 receiveRollbackStatus=3 "
                + " fullRowAndItemRestored=true finalHttpReceiveStatus=4");
    }

    private String statusDistribution() {
        List<Map<String, Object>> rows = jdbcTemplate.queryForList(
                "SELECT order_status, COUNT(*) AS cnt FROM virtual_order "
                        + "GROUP BY order_status ORDER BY order_status");
        StringBuilder builder = new StringBuilder();
        for (Map<String, Object> row : rows) {
            if (builder.length() > 0) {
                builder.append(' ');
            }
            builder.append(intValue(row.get("order_status"))).append('=')
                    .append(intValue(row.get("cnt")));
        }
        return builder.toString();
    }

    private static void assertOnlyFieldsChanged(Map<String, Object> before,
                                                Map<String, Object> after,
                                                String... allowed) {
        Set<String> allowedSet = new HashSet<String>(Arrays.asList(allowed));
        assertThat(after.keySet()).isEqualTo(before.keySet());
        for (String key : before.keySet()) {
            if (allowedSet.contains(key)) {
                continue;
            }
            assertThat(after.get(key)).as("字段未预期变化: " + key).isEqualTo(before.get(key));
        }
    }

    private List<HttpResult> concurrent(TestSession sessionA, TestSession sessionB,
                                        final String pathA, final String pathB,
                                        final String method) throws Exception {
        ExecutorService pool = Executors.newFixedThreadPool(2);
        final CountDownLatch ready = new CountDownLatch(2);
        final CountDownLatch start = new CountDownLatch(1);
        try {
            Future<HttpResult> first = pool.submit(new Callable<HttpResult>() {
                @Override
                public HttpResult call() throws Exception {
                    ready.countDown();
                    if (!start.await(20, TimeUnit.SECONDS)) {
                        throw new IllegalStateException("并发请求等待启动超时");
                    }
                    return http(sessionA, method, pathA, null, null);
                }
            });
            Future<HttpResult> second = pool.submit(new Callable<HttpResult>() {
                @Override
                public HttpResult call() throws Exception {
                    ready.countDown();
                    if (!start.await(20, TimeUnit.SECONDS)) {
                        throw new IllegalStateException("并发请求等待启动超时");
                    }
                    return http(sessionB, method, pathB, null, null);
                }
            });
            assertThat(ready.await(20, TimeUnit.SECONDS)).isTrue();
            start.countDown();
            List<HttpResult> results = new ArrayList<HttpResult>();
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

    private long createOrder(TestSession session, long supplyInfoId, String quantity)
            throws Exception {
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
        assertThat(data.path("contactName").asText()).isEqualTo(CONTACT_NAME);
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

    private HttpResult assertBusinessError(HttpResult result, int expectedStatus,
                                           String expectedCode) {
        assertThat(result.status).as("错误 HTTP 状态").isEqualTo(expectedStatus);
        assertThat(result.json.path("success").asBoolean()).isFalse();
        assertThat(result.json.path("code").asText()).isEqualTo(expectedCode);
        return result;
    }

    private List<Long> recordIds(JsonNode pageData) {
        List<Long> ids = new ArrayList<Long>();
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

    /**
     * JDBC 可能直接返回 java.time.LocalDateTime，也可能返回 java.sql.Timestamp，
     * 不同驱动/类型处理器版本行为不同。这里统一处理，避免在测试代码里依赖具体实现类型。
     */
    private static LocalDateTime toLocalDateTime(Object value) {
        if (value instanceof LocalDateTime) {
            return (LocalDateTime) value;
        }
        if (value instanceof Timestamp) {
            return ((Timestamp) value).toLocalDateTime();
        }
        throw new IllegalArgumentException("无法转换为 LocalDateTime: " + value
                + (value == null ? "" : " (" + value.getClass().getName() + ")"));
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
