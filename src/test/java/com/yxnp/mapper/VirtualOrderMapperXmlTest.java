package com.yxnp.mapper;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.io.InputStream;
import java.time.LocalDateTime;
import java.util.HashMap;
import org.apache.ibatis.builder.xml.XMLMapperBuilder;
import org.apache.ibatis.io.Resources;
import org.apache.ibatis.mapping.MappedStatement;
import org.apache.ibatis.mapping.ParameterMapping;
import org.apache.ibatis.session.Configuration;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/**
 * 解析直接下单供应查询，验证分类启用条件及原有供应、农户查询字段。
 */
class VirtualOrderMapperXmlTest {

    private static final String NAMESPACE = "com.yxnp.mapper.VirtualOrderMapper.";

    private static Configuration configuration;

    @BeforeAll
    static void parseMapperXml() throws Exception {
        configuration = new Configuration();
        try (InputStream inputStream = Resources.getResourceAsStream("mapper/VirtualOrderMapper.xml")) {
            XMLMapperBuilder builder = new XMLMapperBuilder(inputStream, configuration,
                    "mapper/VirtualOrderMapper.xml", configuration.getSqlFragments());
            builder.parse();
        }
    }

    @Test
    void selectSupplyForOrderRequiresEnabledCategoryAndKeepsFarmerJoin() {
        HashMap<String, Object> params = new HashMap<String, Object>();
        params.put("supplyInfoId", 1L);
        MappedStatement query = configuration.getMappedStatement(
                NAMESPACE + "selectSupplyForOrder");
        String sql = normalize(query.getBoundSql(params).getSql());

        assertThat(sql).contains("from supply_info s "
                + "inner join product_category c on c.id = s.category_id "
                + "inner join sys_user f on f.id = s.farmer_id "
                + "where s.id = ? and c.status = 1 for update");
        assertThat(sql).contains("s.stock as stock");
        assertThat(sql).contains("s.audit_status as auditstatus", "s.shelf_status as shelfstatus",
                "f.role as farmerrole", "f.status as farmerstatus");
        assertThat(query.getBoundSql(params).getParameterMappings())
                .extracting(ParameterMapping::getProperty).containsExactly("supplyInfoId");
        assertThat(query.getBoundSql(params).getSql()).doesNotContain("${");
    }

    @Test
    void deductStockIsAtomicAndOnlySucceedsWhenEnoughStockExists() {
        MappedStatement update = configuration.getMappedStatement(NAMESPACE + "deductStock");
        HashMap<String, Object> params = new HashMap<String, Object>();
        params.put("supplyId", 20001L);
        params.put("quantity", new BigDecimal("20.00"));

        String sql = normalize(update.getBoundSql(params).getSql());

        assertThat(sql).isEqualTo("update supply_info set stock = stock - ? "
                + "where id = ? and stock >= ?");
        assertThat(sql).doesNotContain("select", "${");
        assertThat(update.getBoundSql(params).getParameterMappings())
                .extracting(ParameterMapping::getProperty)
                .containsExactly("quantity", "supplyId", "quantity");
    }

    @Test
    void payConfirmedOrderLocksPaymentFieldsToServerRulesAndBuyerScope() {
        MappedStatement update = configuration.getMappedStatement(NAMESPACE + "payConfirmedOrder");
        HashMap<String, Object> params = new HashMap<String, Object>();
        params.put("orderId", 88L);
        params.put("buyerId", 4L);
        params.put("payTime", LocalDateTime.of(2026, 12, 22, 14, 5, 0));

        String sql = normalize(update.getBoundSql(params).getSql());

        assertThat(sql).isEqualTo("update virtual_order set order_status = 2, "
                + "pay_status = 1, pay_method = 'simulated', pay_time = ? "
                + "where id = ? and buyer_id = ? and order_status = 1 and pay_status = 0");
        assertThat(sql).doesNotContain("${");
        assertThat(update.getBoundSql(params).getParameterMappings())
                .extracting(ParameterMapping::getProperty)
                .containsExactly("payTime", "orderId", "buyerId");
    }

    @Test
    void receiveMarksCompletedUnreadAndQueriesAreScopedToOwningFarmer() {
        HashMap<String, Object> receiveParams = new HashMap<String, Object>();
        receiveParams.put("orderId", 88L);
        receiveParams.put("buyerId", 4L);
        receiveParams.put("receiveTime", LocalDateTime.of(2026, 12, 23, 9, 30, 0));
        MappedStatement receive = configuration.getMappedStatement(
                NAMESPACE + "receiveShippedOrder");

        String receiveSql = normalize(receive.getBoundSql(receiveParams).getSql());
        assertThat(receiveSql).isEqualTo("update virtual_order o set o.order_status = 4, "
                + "o.receive_time = ?, o.farmer_completed_unread = 1 "
                + "where o.id = ? and o.order_status = 3 and o.buyer_id = ?");
        assertThat(receive.getBoundSql(receiveParams).getParameterMappings())
                .extracting(ParameterMapping::getProperty)
                .containsExactly("receiveTime", "orderId", "buyerId");

        HashMap<String, Object> farmerParams = new HashMap<String, Object>();
        farmerParams.put("farmerId", 2L);
        MappedStatement count = configuration.getMappedStatement(
                NAMESPACE + "countFarmerCompletedUnread");
        MappedStatement mark = configuration.getMappedStatement(
                NAMESPACE + "markFarmerCompletedUnreadAsRead");
        String countSql = normalize(count.getBoundSql(farmerParams).getSql());
        String markSql = normalize(mark.getBoundSql(farmerParams).getSql());

        assertThat(countSql).contains("o.order_status = 4",
                "o.farmer_completed_unread = 1", "s.farmer_id = ?");
        assertThat(markSql).contains("set o.farmer_completed_unread = 0",
                "o.order_status = 4", "o.farmer_completed_unread = 1",
                "s.farmer_id = ?");
        assertThat(receiveSql).doesNotContain("${");
        assertThat(countSql).doesNotContain("${");
        assertThat(markSql).doesNotContain("${");
        assertThat(count.getBoundSql(farmerParams).getParameterMappings())
                .extracting(ParameterMapping::getProperty)
                .containsExactly("farmerId");
        assertThat(mark.getBoundSql(farmerParams).getParameterMappings())
                .extracting(ParameterMapping::getProperty)
                .containsExactly("farmerId");
    }

    @Test
    void adminListFiltersAreSharedAndAllUseBoundParameters() {
        MappedStatement count = configuration.getMappedStatement(NAMESPACE + "countForAdmin");
        MappedStatement select = configuration.getMappedStatement(NAMESPACE + "selectForAdmin");
        HashMap<String, Object> params = new HashMap<String, Object>();
        params.put("status", 2);
        params.put("orderNo", "YXNP");
        params.put("buyerId", 7L);
        params.put("farmerId", 9L);
        params.put("payStatus", 1);
        params.put("startTime", LocalDateTime.of(2026, 12, 1, 0, 0, 0));
        params.put("endTimeExclusive", LocalDateTime.of(2026, 12, 22, 0, 0, 0));
        params.put("sortOldest", true);
        params.put("offset", 0L);
        params.put("pageSize", 10);

        String countSql = normalize(count.getBoundSql(params).getSql());
        assertThat(countSql).isEqualTo("select count(*) from virtual_order o "
                + "where o.order_status = ? and locate(?, o.order_no) > 0 "
                + "and o.buyer_id = ? and o.farmer_id = ? and o.pay_status = ? "
                + "and o.create_time >= ? and o.create_time < ?");
        assertThat(count.getBoundSql(params).getParameterMappings())
                .extracting(ParameterMapping::getProperty)
                .containsExactly("status", "orderNo", "buyerId", "farmerId", "payStatus",
                        "startTime", "endTimeExclusive");

        String selectSql = normalize(select.getBoundSql(params).getSql());
        assertThat(countSql).contains("o.create_time >= ?", "o.create_time < ?");
        assertThat(selectSql).contains("from virtual_order o "
                + "left join sys_user b on b.id = o.buyer_id "
                + "left join sys_user f on f.id = o.farmer_id");
        assertThat(selectSql).contains(
                "coalesce(nullif(trim(b.real_name), ''), nullif(trim(b.username), ''), "
                        + "concat('用户#', o.buyer_id)) as buyer_name",
                "coalesce(nullif(trim(f.real_name), ''), nullif(trim(f.username), ''), "
                        + "concat('用户#', o.farmer_id)) as farmer_name");
        assertThat(selectSql).contains("o.order_status = ?", "locate(?, o.order_no) > 0",
                "o.buyer_id = ?", "o.farmer_id = ?", "o.pay_status = ?",
                "o.create_time >= ?", "o.create_time < ?");
        assertThat(selectSql).contains("order by o.create_time asc, o.id asc");
        assertThat(selectSql).doesNotContain("${", "inner join sys_user");
        assertThat(select.getBoundSql(params).getParameterMappings())
                .extracting(ParameterMapping::getProperty)
                .containsExactly("status", "orderNo", "buyerId", "farmerId", "payStatus",
                        "startTime", "endTimeExclusive", "offset", "pageSize");
    }

    @Test
    void adminFiltersAreOptionalAndDoNotAddJoinToCount() {
        MappedStatement count = configuration.getMappedStatement(NAMESPACE + "countForAdmin");
        HashMap<String, Object> params = new HashMap<String, Object>();
        params.put("buyerId", 7L);

        String sql = normalize(count.getBoundSql(params).getSql());

        assertThat(sql).isEqualTo("select count(*) from virtual_order o where o.buyer_id = ?");
        assertThat(count.getBoundSql(params).getParameterMappings())
                .extracting(ParameterMapping::getProperty)
                .containsExactly("buyerId");
    }

    @Test
    void adminDetailUsesSameDisplayNameProjectionWithoutDroppingMissingUsers() {
        MappedStatement select = configuration.getMappedStatement(
                NAMESPACE + "selectForAdminById");
        HashMap<String, Object> params = new HashMap<String, Object>();
        params.put("orderId", 88L);

        String sql = normalize(select.getBoundSql(params).getSql());

        assertThat(sql).contains("left join sys_user b on b.id = o.buyer_id",
                "left join sys_user f on f.id = o.farmer_id",
                "as buyer_name", "as farmer_name", "where o.id = ?");
        assertThat(sql).doesNotContain("${", "inner join sys_user");
        assertThat(select.getBoundSql(params).getParameterMappings())
                .extracting(ParameterMapping::getProperty)
                .containsExactly("orderId");
    }

    private static String normalize(String sql) {
        return sql.replaceAll("\\s+", " ").trim().toLowerCase();
    }
}
