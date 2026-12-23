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

    private static String normalize(String sql) {
        return sql.replaceAll("\\s+", " ").trim().toLowerCase();
    }
}
