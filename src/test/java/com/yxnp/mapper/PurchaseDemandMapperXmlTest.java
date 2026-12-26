package com.yxnp.mapper;

import static org.assertj.core.api.Assertions.assertThat;

import com.yxnp.entity.PurchaseDemand;
import java.io.InputStream;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.stream.Collectors;
import org.apache.ibatis.builder.xml.XMLMapperBuilder;
import org.apache.ibatis.executor.keygen.Jdbc3KeyGenerator;
import org.apache.ibatis.io.Resources;
import org.apache.ibatis.mapping.MappedStatement;
import org.apache.ibatis.mapping.ParameterMapping;
import org.apache.ibatis.mapping.ResultMapping;
import org.apache.ibatis.session.Configuration;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/**
 * 解析采购需求 Mapper XML，检查动态 SQL 的边界，不连接数据库。
 */
class PurchaseDemandMapperXmlTest {

    private static final String NAMESPACE = "com.yxnp.mapper.PurchaseDemandMapper.";

    private static Configuration configuration;

    @BeforeAll
    static void parseMapperXml() throws Exception {
        configuration = new Configuration();
        try (InputStream inputStream =
                     Resources.getResourceAsStream("mapper/PurchaseDemandMapper.xml")) {
            XMLMapperBuilder builder = new XMLMapperBuilder(inputStream, configuration,
                    "mapper/PurchaseDemandMapper.xml", configuration.getSqlFragments());
            builder.parse();
        }
    }

    @Test
    void mybatisParsesAllDemandStatementsAndResultMap() {
        String[] statements = {
                "insertDemand", "selectDemandById", "selectDemandByIdAndBuyerId",
                "selectBuyerDemands", "countBuyerDemands", "selectAdminDemands",
                "countAdminDemands", "selectFarmerDemands", "countFarmerDemands",
                "selectFarmerDemandDetail", "updateDemand", "deleteOwnedDemand",
                "auditDemand", "countBuyerApprovedUnread", "markBuyerApprovedUnreadAsRead"
        };
        for (String statement : statements) {
            assertThat(configuration.hasStatement(NAMESPACE + statement))
                    .as("statement " + statement).isTrue();
        }
        List<String> properties = configuration.getResultMap(NAMESPACE + "demandResultMap")
                .getResultMappings().stream().map(ResultMapping::getProperty)
                .collect(Collectors.toList());
        assertThat(properties).containsExactly("id", "buyerId", "categoryId", "title",
                "description", "quantity", "expectedPrice", "deliveryAddress", "deadline",
                "auditStatus", "auditRemark", "createTime", "updateTime");
    }

    @Test
    void insertDemandUsesGeneratedKeyAndOnlyWritableColumns() {
        MappedStatement insert = configuration.getMappedStatement(NAMESPACE + "insertDemand");
        PurchaseDemand demand = demand(11L, 5L);
        demand.setId(null);

        assertThat(insert.getKeyGenerator()).isInstanceOf(Jdbc3KeyGenerator.class);
        assertThat(insert.getKeyProperties()).containsExactly("id");
        assertThat(insert.getParameterMap().getType()).isEqualTo(PurchaseDemand.class);
        String sql = normalize(insert.getBoundSql(demand).getSql());
        assertThat(sql).isEqualTo("insert into purchase_demand (buyer_id, category_id, title, "
                + "description, quantity, expected_price, delivery_address, deadline, "
                + "audit_status, audit_remark) values (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)");
        assertThat(sql).doesNotContain("${").doesNotContain("create_time")
                .doesNotContain("update_time");
        assertThat(parameterProperties(insert, demand)).containsExactly("buyerId",
                "categoryId", "title", "description", "quantity", "expectedPrice",
                "deliveryAddress", "deadline", "auditStatus", "auditRemark");
    }

    @Test
    void selectDemandByIdUsesExplicitFieldsBoundIdAndLimitOne() {
        Map<String, Object> params = singleParam("id", 9L);
        String sql = normalize(boundSql("selectDemandById", params));

        assertThat(sql).startsWith("select id, buyer_id, category_id, title, description, "
                + "quantity, expected_price, delivery_address, deadline, audit_status, "
                + "audit_remark, create_time, update_time from purchase_demand")
                .contains("where id = ?").endsWith("limit 1").doesNotContain("${");
        assertThat(parameterProperties("selectDemandById", params)).containsExactly("id");
    }

    @Test
    void selectDemandByIdAndBuyerIdScopesToOwner() {
        Map<String, Object> params = map("id", 9L, "buyerId", 5L);
        String sql = normalize(boundSql("selectDemandByIdAndBuyerId", params));

        assertThat(sql).contains("where id = ? and buyer_id = ?")
                .contains("limit 1").doesNotContain("${");
        assertThat(parameterProperties("selectDemandByIdAndBuyerId", params))
                .containsExactly("id", "buyerId");
    }

    @Test
    void selectBuyerDemandsAlwaysScopesBuyerAndSupportsOptionalAuditStatus() {
        Map<String, Object> withoutStatus = map("buyerId", 5L, "auditStatus", null,
                "offset", 10L, "pageSize", 10);
        String sql = normalize(boundSql("selectBuyerDemands", withoutStatus));
        assertThat(sql).contains("from purchase_demand where buyer_id = ?")
                .doesNotContain("audit_status = ?")
                .contains("order by create_time desc, id desc limit ?, ?")
                .doesNotContain("${");
        assertThat(parameterProperties("selectBuyerDemands", withoutStatus))
                .containsExactly("buyerId", "offset", "pageSize");

        Map<String, Object> withStatus = map("buyerId", 5L, "auditStatus", 0,
                "offset", 0L, "pageSize", 10);
        String filtered = normalize(boundSql("selectBuyerDemands", withStatus));
        assertThat(filtered).contains("where buyer_id = ? and audit_status = ?");
        assertThat(parameterProperties("selectBuyerDemands", withStatus))
                .containsExactly("buyerId", "auditStatus", "offset", "pageSize");
    }

    @Test
    void countBuyerDemandsUsesSameOwnerAndStatusFiltersWithoutLimit() {
        Map<String, Object> withoutStatus = map("buyerId", 5L, "auditStatus", null);
        String sql = normalize(boundSql("countBuyerDemands", withoutStatus));
        assertThat(sql).isEqualTo("select count(*) from purchase_demand where buyer_id = ?");
        assertThat(sql).doesNotContain("limit").doesNotContain("${");
        assertThat(parameterProperties("countBuyerDemands", withoutStatus))
                .containsExactly("buyerId");

        Map<String, Object> withStatus = map("buyerId", 5L, "auditStatus", 1);
        String filtered = normalize(boundSql("countBuyerDemands", withStatus));
        assertThat(filtered).isEqualTo("select count(*) from purchase_demand "
                + "where buyer_id = ? and audit_status = ?");
        assertThat(parameterProperties("countBuyerDemands", withStatus))
                .containsExactly("buyerId", "auditStatus");
    }

    @Test
    void selectAdminDemandsIsNotScopedToBuyerAndSupportsBothFilters() {
        Map<String, Object> noFilters = map("auditStatus", null, "categoryId", null,
                "offset", 0L, "pageSize", 10);
        String unfiltered = normalize(boundSql("selectAdminDemands", noFilters));
        assertThat(unfiltered).contains("from purchase_demand order by create_time desc, "
                + "id desc limit ?, ?").doesNotContain("where")
                .doesNotContain("buyer_id = ?")
                .doesNotContain("${");
        assertThat(parameterProperties("selectAdminDemands", noFilters))
                .containsExactly("offset", "pageSize");

        Map<String, Object> filters = map("auditStatus", 0, "categoryId", 1L,
                "offset", 10L, "pageSize", 10);
        String filtered = normalize(boundSql("selectAdminDemands", filters));
        assertThat(filtered).contains("where audit_status = ? and category_id = ?")
                .contains("order by create_time desc, id desc limit ?, ?")
                .doesNotContain("buyer_id = ?");
        assertThat(parameterProperties("selectAdminDemands", filters))
                .containsExactly("auditStatus", "categoryId", "offset", "pageSize");
    }

    @Test
    void countAdminDemandsUsesOptionalFiltersWithoutBuyerConstraint() {
        Map<String, Object> noFilters = map("auditStatus", null, "categoryId", null);
        assertThat(normalize(boundSql("countAdminDemands", noFilters)))
                .isEqualTo("select count(*) from purchase_demand");

        Map<String, Object> filters = map("auditStatus", 2, "categoryId", 1L);
        String sql = normalize(boundSql("countAdminDemands", filters));
        assertThat(sql).isEqualTo("select count(*) from purchase_demand "
                + "where audit_status = ? and category_id = ?");
        assertThat(sql).doesNotContain("limit").doesNotContain("buyer_id")
                .doesNotContain("${");
    }

    @Test
    void selectFarmerDemandsAlwaysRequiresApprovalAndBindsAllOptionalFilters() {
        Map<String, Object> noFilters = map("keyword", null, "categoryId", null,
                "region", null, "offset", 0L, "pageSize", 10);
        String unfiltered = normalize(boundSql("selectFarmerDemands", noFilters));
        assertThat(unfiltered).contains("from purchase_demand where audit_status = 1 order by "
                + "create_time desc, id desc limit ?, ?")
                .doesNotContain("${");
        assertThat(parameterProperties("selectFarmerDemands", noFilters))
                .containsExactly("offset", "pageSize");

        Map<String, Object> filters = map("keyword", "水果", "categoryId", 3L,
                "region", "湛江", "offset", 10L, "pageSize", 10);
        String filtered = normalize(boundSql("selectFarmerDemands", filters));
        assertThat(filtered).contains("where audit_status = 1 and (title like concat('%', ?, "
                + "'%') or description like concat('%', ?, '%')) and category_id = ? "
                + "and delivery_address like concat('%', ?, '%')")
                .contains("order by create_time desc, id desc limit ?, ?")
                .doesNotContain("${");
        assertThat(parameterProperties("selectFarmerDemands", filters))
                .containsExactly("keyword", "keyword", "categoryId", "region",
                        "offset", "pageSize");
    }

    @Test
    void countFarmerDemandsUsesSameApprovalAndOptionalFilterConditionsWithoutLimit() {
        Map<String, Object> noFilters = map("keyword", null, "categoryId", null, "region", null);
        String unfiltered = normalize(boundSql("countFarmerDemands", noFilters));
        assertThat(unfiltered).isEqualTo(
                "select count(*) from purchase_demand where audit_status = 1");
        assertThat(unfiltered).doesNotContain("limit").doesNotContain("${");

        Map<String, Object> filters = map("keyword", "水果", "categoryId", 3L, "region", "湛江");
        String filtered = normalize(boundSql("countFarmerDemands", filters));
        assertThat(filtered).contains("where audit_status = 1 and (title like concat('%', ?, "
                + "'%') or description like concat('%', ?, '%')) and category_id = ? "
                + "and delivery_address like concat('%', ?, '%')")
                .doesNotContain("limit").doesNotContain("${");
        assertThat(parameterProperties("countFarmerDemands", filters))
                .containsExactly("keyword", "keyword", "categoryId", "region");
    }

    @Test
    void selectFarmerDemandDetailRequiresApprovalAndBindsOnlyId() {
        Map<String, Object> params = singleParam("id", 9L);
        String sql = normalize(boundSql("selectFarmerDemandDetail", params));

        assertThat(sql).contains("from purchase_demand where id = ? and audit_status = 1 "
                + "limit 1").doesNotContain("${");
        assertThat(parameterProperties("selectFarmerDemandDetail", params))
                .containsExactly("id");
    }

    @Test
    void updateDemandWritesOnlyEditableFieldsAndConditionallyResetsAudit() {
        PurchaseDemand demand = demand(9L, 5L);
        String sql = normalize(boundSql("updateDemand", demand));

        assertThat(sql).isEqualTo("update purchase_demand set category_id = ?, title = ?, "
                + "description = ?, quantity = ?, expected_price = ?, delivery_address = ?, "
                + "deadline = ?, audit_status = 0, audit_remark = null where id = ? "
                + "and buyer_id = ? and audit_status = 0");
        assertThat(sql).doesNotContain("${").doesNotContain("buyer_id = ? set");
        assertThat(parameterProperties("updateDemand", demand)).containsExactly("categoryId",
                "title", "description", "quantity", "expectedPrice", "deliveryAddress",
                "deadline", "id", "buyerId");
    }

    @Test
    void deleteOwnedDemandIsOwnerScopedAndAllowsAnyAuditStatus() {
        Map<String, Object> params = map("id", 9L, "buyerId", 5L);
        String sql = normalize(boundSql("deleteOwnedDemand", params));

        assertThat(sql).isEqualTo("delete from purchase_demand where id = ? "
                + "and buyer_id = ?");
        assertThat(sql).doesNotContain("audit_status");
        assertThat(parameterProperties("deleteOwnedDemand", params))
                .containsExactly("id", "buyerId");
    }

    @Test
    void auditDemandBoundStatusRemarkAndApprovedUnreadFlag() {
        Map<String, Object> params = map("id", 9L, "auditStatus", 2,
                "auditRemark", "信息不完整", "buyerApprovedUnread", 0);
        String sql = normalize(boundSql("auditDemand", params));

        assertThat(sql).isEqualTo("update purchase_demand set audit_status = ?, "
                + "audit_remark = ?, buyer_approved_unread = ? where id = ? "
                + "and audit_status = 0");
        assertThat(sql).doesNotContain("${");
        assertThat(parameterProperties("auditDemand", params))
                .containsExactly("auditStatus", "auditRemark", "buyerApprovedUnread", "id");
    }

    @Test
    void approvedUnreadCountAndReadMarkerAreScopedToBuyer() {
        Map<String, Object> params = singleParam("buyerId", 5L);
        String countSql = normalize(boundSql("countBuyerApprovedUnread", params));
        String markSql = normalize(boundSql("markBuyerApprovedUnreadAsRead", params));

        assertThat(countSql).isEqualTo("select count(*) from purchase_demand "
                + "where buyer_id = ? and audit_status = 1 and buyer_approved_unread = 1");
        assertThat(markSql).isEqualTo("update purchase_demand set buyer_approved_unread = 0 "
                + "where buyer_id = ? and buyer_approved_unread = 1");
        assertThat(countSql).doesNotContain("${");
        assertThat(markSql).doesNotContain("${", "audit_status");
        assertThat(parameterProperties("countBuyerApprovedUnread", params))
                .containsExactly("buyerId");
        assertThat(parameterProperties("markBuyerApprovedUnreadAsRead", params))
                .containsExactly("buyerId");
    }

    @Test
    void allStatementsBindParametersAndUseNoTextSubstitution() {
        PurchaseDemand demand = demand(9L, 5L);
        Map<String, Object> buyerParams = map("buyerId", 5L, "auditStatus", null,
                "offset", 0L, "pageSize", 10);
        Map<String, Object> adminParams = map("auditStatus", null, "categoryId", null,
                "offset", 0L, "pageSize", 10);
        assertThat(normalize(boundSql("insertDemand", demand))).doesNotContain("${");
        assertThat(normalize(boundSql("selectDemandById", singleParam("id", 9L))))
                .doesNotContain("${");
        assertThat(normalize(boundSql("selectDemandByIdAndBuyerId",
                map("id", 9L, "buyerId", 5L)))).doesNotContain("${");
        assertThat(normalize(boundSql("selectBuyerDemands", buyerParams)))
                .doesNotContain("${");
        assertThat(normalize(boundSql("countBuyerDemands", buyerParams)))
                .doesNotContain("${");
        assertThat(normalize(boundSql("selectAdminDemands", adminParams)))
                .doesNotContain("${");
        assertThat(normalize(boundSql("countAdminDemands", adminParams)))
                .doesNotContain("${");
        Map<String, Object> farmerParams = map("keyword", null, "categoryId", null,
                "region", null, "offset", 0L, "pageSize", 10);
        assertThat(normalize(boundSql("selectFarmerDemands", farmerParams)))
                .doesNotContain("${");
        assertThat(normalize(boundSql("countFarmerDemands", farmerParams)))
                .doesNotContain("${");
        assertThat(normalize(boundSql("selectFarmerDemandDetail",
                singleParam("id", 9L)))).doesNotContain("${");
        assertThat(normalize(boundSql("updateDemand", demand))).doesNotContain("${");
        assertThat(normalize(boundSql("deleteOwnedDemand",
                map("id", 9L, "buyerId", 5L)))).doesNotContain("${");
        assertThat(normalize(boundSql("auditDemand",
                map("id", 9L, "auditStatus", 1, "auditRemark", null,
                        "buyerApprovedUnread", 1))))
                .doesNotContain("${");
        assertThat(normalize(boundSql("countBuyerApprovedUnread",
                singleParam("buyerId", 5L)))).doesNotContain("${");
        assertThat(normalize(boundSql("markBuyerApprovedUnreadAsRead",
                singleParam("buyerId", 5L)))).doesNotContain("${");
    }

    private static PurchaseDemand demand(Long id, Long buyerId) {
        PurchaseDemand demand = new PurchaseDemand();
        demand.setId(id);
        demand.setBuyerId(buyerId);
        demand.setCategoryId(1L);
        demand.setTitle("采购水果");
        demand.setDescription("采购说明");
        demand.setQuantity(new BigDecimal("5.00"));
        demand.setExpectedPrice(new BigDecimal("2.80"));
        demand.setDeliveryAddress("广州市天河区");
        demand.setDeadline(LocalDate.of(2027, 1, 10));
        demand.setAuditStatus(0);
        demand.setAuditRemark(null);
        demand.setCreateTime(LocalDateTime.of(2026, 12, 23, 20, 0));
        demand.setUpdateTime(LocalDateTime.of(2026, 12, 23, 20, 0));
        return demand;
    }

    private static String boundSql(String statement, Object params) {
        return configuration.getMappedStatement(NAMESPACE + statement)
                .getBoundSql(params).getSql();
    }

    private static List<String> parameterProperties(String statement, Object params) {
        return parameterProperties(configuration.getMappedStatement(NAMESPACE + statement), params);
    }

    private static List<String> parameterProperties(MappedStatement statement, Object params) {
        List<ParameterMapping> mappings = statement.getBoundSql(params).getParameterMappings();
        return mappings.stream().map(ParameterMapping::getProperty).collect(Collectors.toList());
    }

    private static Map<String, Object> singleParam(String name, Object value) {
        return map(name, value);
    }

    private static Map<String, Object> map(Object... keyValues) {
        Map<String, Object> params = new HashMap<String, Object>();
        for (int i = 0; i < keyValues.length; i += 2) {
            params.put((String) keyValues[i], keyValues[i + 1]);
        }
        return params;
    }

    private static String normalize(String sql) {
        return sql.toLowerCase(Locale.ROOT).replaceAll("\\s+", " ").trim();
    }
}
