package com.yxnp.mapper;

import static org.assertj.core.api.Assertions.assertThat;

import com.yxnp.dto.AdminOrderStatistics;
import com.yxnp.dto.AdminOrderStatusCount;
import com.yxnp.dto.AdminUserStatistics;
import java.util.HashMap;
import org.apache.ibatis.builder.xml.XMLMapperBuilder;
import org.apache.ibatis.io.Resources;
import org.apache.ibatis.mapping.MappedStatement;
import org.apache.ibatis.mapping.ResultMapping;
import org.apache.ibatis.session.Configuration;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import java.io.InputStream;

/**
 * 解析管理员统计 Mapper XML，确认统计范围是完整业务表，而不是分页或筛选列表。
 */
class AdminStatisticsMapperXmlTest {

    private static final String NAMESPACE = "com.yxnp.mapper.AdminStatisticsMapper.";

    private static Configuration configuration;

    @BeforeAll
    static void parseMapperXml() throws Exception {
        configuration = new Configuration();
        try (InputStream inputStream = Resources.getResourceAsStream(
                "mapper/AdminStatisticsMapper.xml")) {
            XMLMapperBuilder builder = new XMLMapperBuilder(inputStream, configuration,
                    "mapper/AdminStatisticsMapper.xml", configuration.getSqlFragments());
            builder.parse();
        }
    }

    @Test
    void userStatisticsCountsAllUsersAndGroupsFarmerAndBuyerRoles() {
        MappedStatement query = configuration.getMappedStatement(
                NAMESPACE + "selectUserStatistics");
        String sql = normalize(query.getBoundSql(new HashMap<String, Object>()).getSql());

        assertThat(sql).isEqualTo("select count(*) as user_total, "
                + "count(case when role = 1 then 1 end) as farmer_total, "
                + "count(case when role = 2 then 1 end) as buyer_total from sys_user");
        assertThat(sql).doesNotContain("where", "status", "limit", "offset", "${");
        assertThat(query.getResultMaps().get(0).getType()).isEqualTo(AdminUserStatistics.class);
        assertThat(query.getResultMaps().get(0).getResultMappings())
                .extracting(ResultMapping::getProperty)
                .containsExactly("userTotal", "farmerTotal", "buyerTotal");
    }

    @Test
    void supplyAndDemandCountsCoverEntireTablesWithoutVisibilityConditions() {
        MappedStatement supply = configuration.getMappedStatement(
                NAMESPACE + "countSupplyInfo");
        MappedStatement demand = configuration.getMappedStatement(
                NAMESPACE + "countPurchaseDemand");

        String supplySql = normalize(supply.getBoundSql(new HashMap<String, Object>()).getSql());
        String demandSql = normalize(demand.getBoundSql(new HashMap<String, Object>()).getSql());

        assertThat(supplySql).isEqualTo("select count(*) from supply_info");
        assertThat(demandSql).isEqualTo("select count(*) from purchase_demand");
        assertThat(supplySql).doesNotContain("where", "audit_status", "shelf_status",
                "farmer_id", "category_id", "limit", "${");
        assertThat(demandSql).doesNotContain("where", "audit_status", "buyer_id",
                "category_id", "limit", "${");
    }

    @Test
    void orderStatisticsCountAllOrdersAndCoalesceSumAllAmounts() {
        MappedStatement query = configuration.getMappedStatement(
                NAMESPACE + "selectOrderStatistics");
        String sql = normalize(query.getBoundSql(new HashMap<String, Object>()).getSql());

        assertThat(sql).isEqualTo("select count(*) as order_total, "
                + "coalesce(sum(order_amount), 0) as total_order_amount from virtual_order");
        assertThat(sql).doesNotContain("where", "pay_status", "order_status", "buyer_id",
                "farmer_id", "limit", "${");
        assertThat(query.getResultMaps().get(0).getType()).isEqualTo(AdminOrderStatistics.class);
        assertThat(query.getResultMaps().get(0).getResultMappings())
                .extracting(ResultMapping::getProperty)
                .containsExactly("orderTotal", "totalOrderAmount");
    }

    @Test
    void orderStatusDistributionGroupsAllOrdersByStatus() {
        MappedStatement query = configuration.getMappedStatement(
                NAMESPACE + "selectOrderStatusDistribution");
        String sql = normalize(query.getBoundSql(new HashMap<String, Object>()).getSql());

        assertThat(sql).isEqualTo("select order_status as status, "
                + "count(*) as order_count from virtual_order "
                + "group by order_status order by order_status");
        assertThat(sql).doesNotContain("where", "pay_status", "limit", "${");
        assertThat(query.getResultMaps().get(0).getType())
                .isEqualTo(AdminOrderStatusCount.class);
        assertThat(query.getResultMaps().get(0).getResultMappings())
                .extracting(ResultMapping::getProperty)
                .containsExactly("status", "orderCount");
    }

    @Test
    void statisticsStatementsHaveNoDynamicTextSubstitution() {
        String[] statementIds = {"selectUserStatistics", "countSupplyInfo",
                "countPurchaseDemand", "selectOrderStatistics",
                "selectOrderStatusDistribution"};
        for (String statementId : statementIds) {
            MappedStatement statement = configuration.getMappedStatement(NAMESPACE + statementId);
            assertThat(statement.getBoundSql(new HashMap<String, Object>()).getSql())
                    .doesNotContain("${");
        }
    }

    private static String normalize(String sql) {
        return sql.replaceAll("\\s+", " ").trim().toLowerCase();
    }
}
