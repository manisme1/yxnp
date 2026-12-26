package com.yxnp.mapper;

import static org.assertj.core.api.Assertions.assertThat;

import com.yxnp.dto.SupplyInfoResponse;
import com.yxnp.entity.SupplyInfo;
import java.io.InputStream;
import java.math.BigDecimal;
import java.util.HashMap;
import java.util.Locale;
import org.apache.ibatis.builder.xml.XMLMapperBuilder;
import org.apache.ibatis.executor.keygen.Jdbc3KeyGenerator;
import org.apache.ibatis.io.Resources;
import org.apache.ibatis.mapping.MappedStatement;
import org.apache.ibatis.mapping.ParameterMapping;
import org.apache.ibatis.session.Configuration;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/**
 * 直接使用 MyBatis 解析 SupplyInfoMapper.xml，不加载 Spring、不连接数据库。
 */
class SupplyInfoMapperXmlTest {

    private static final String NAMESPACE = "com.yxnp.mapper.SupplyInfoMapper.";

    private static Configuration configuration;

    @BeforeAll
    static void parseMapperXml() throws Exception {
        configuration = new Configuration();
        try (InputStream inputStream = Resources.getResourceAsStream("mapper/SupplyInfoMapper.xml")) {
            XMLMapperBuilder builder = new XMLMapperBuilder(
                    inputStream,
                    configuration,
                    "mapper/SupplyInfoMapper.xml",
                    configuration.getSqlFragments());
            builder.parse();
        }
    }

    @Test
    void mybatisParsesAllSupplyInfoStatements() {
        for (String statement : new String[]{
                "insertSupplyInfo", "selectById", "selectByIdForUpdate", "countEnabledCategory",
                "selectResponseById", "selectResponseForFarmer", "countFarmerSupplies",
                "selectFarmerSupplies", "countPendingSupplies", "selectPendingSupplies",
                "updateSupplyInfo", "countOrderItemsBySupplyId",
                "countVirtualOrdersBySupplyId", "countConsultMessagesBySupplyId",
                "deleteSupplyById", "updateShelfStatusForFarmer", "updateStockForFarmer",
                "auditPendingSupply"}) {
            assertThat(configuration.hasStatement(NAMESPACE + statement)).as(statement).isTrue();
        }
    }

    @Test
    void insertSqlExplicitlyListsAllowedFieldsAndUsesGeneratedKeys() {
        MappedStatement insert = configuration.getMappedStatement(NAMESPACE + "insertSupplyInfo");
        assertThat(insert.getKeyGenerator()).isInstanceOf(Jdbc3KeyGenerator.class);
        assertThat(insert.getKeyProperties()).containsExactly("id");
        assertThat(insert.getParameterMap().getType()).isEqualTo(SupplyInfo.class);

        SupplyInfo supply = supply();
        String sql = normalize(insert.getBoundSql(supply).getSql());
        assertThat(sql).isEqualTo("insert into supply_info (farmer_id, category_id, product_name, "
                + "description, price, stock, unit, origin, image_url, audit_status, audit_remark, "
                + "shelf_status) values (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)");
        assertThat(sql).doesNotContain("${").doesNotContain("create_time")
                .doesNotContain("update_time").doesNotContain("audit_remark =");
        assertThat(insert.getBoundSql(supply).getParameterMappings())
                .extracting(ParameterMapping::getProperty)
                .containsExactly("farmerId", "categoryId", "productName", "description",
                        "price", "stock", "unit", "origin", "imageUrl", "auditStatus",
                        "auditRemark", "shelfStatus");
    }

    @Test
    void countEnabledCategoryChecksStatusInDatabase() {
        MappedStatement query = configuration.getMappedStatement(NAMESPACE + "countEnabledCategory");
        HashMap<String, Object> params = new HashMap<String, Object>();
        params.put("categoryId", 2L);
        assertThat(normalize(query.getBoundSql(params).getSql())).isEqualTo(
                "select count(*) from product_category where id = ? and status = 1");
        assertThat(query.getBoundSql(params).getParameterMappings())
                .extracting(ParameterMapping::getProperty).containsExactly("categoryId");
    }

    @Test
    void farmerFilterBindsSessionFarmerAndOptionalAuditAndShelfFilters() {
        HashMap<String, Object> params = new HashMap<String, Object>();
        params.put("farmerId", 2L);
        params.put("auditStatus", 1);
        params.put("shelfStatus", 0);
        String countSql = normalize(configuration
                .getMappedStatement(NAMESPACE + "countFarmerSupplies")
                .getBoundSql(params).getSql());
        assertThat(countSql).isEqualTo("select count(*) from supply_info s where s.farmer_id = ? "
                + "and s.audit_status = ? and s.audit_status = 1 and s.shelf_status = ?");
        assertThat(configuration.getMappedStatement(NAMESPACE + "countFarmerSupplies")
                .getBoundSql(params).getParameterMappings())
                .extracting(ParameterMapping::getProperty)
                .containsExactly("farmerId", "auditStatus", "shelfStatus");

        String noOptional = normalize(configuration
                .getMappedStatement(NAMESPACE + "countFarmerSupplies")
                .getBoundSql(single("farmerId", 2L)).getSql());
        assertThat(noOptional).isEqualTo("select count(*) from supply_info s where s.farmer_id = ?");
    }

    @Test
    void farmerListUsesOwnerFilterExplicitColumnsOrderAndBoundLimit() {
        HashMap<String, Object> params = new HashMap<String, Object>();
        params.put("farmerId", 2L);
        params.put("auditStatus", null);
        params.put("shelfStatus", 1);
        params.put("offset", 10L);
        params.put("pageSize", 20);
        MappedStatement query = configuration.getMappedStatement(NAMESPACE + "selectFarmerSupplies");
        String sql = normalize(query.getBoundSql(params).getSql());

        assertThat(sql).startsWith("select s.id as id, s.farmer_id as farmerid, f.username as "
                + "farmerusername, f.real_name as farmerrealname, s.category_id as categoryid, "
                + "c.category_name as categoryname, s.product_name as productname, s.description as "
                + "description, s.price as price, s.stock as stock, s.unit as unit, s.origin as origin, s.image_url as "
                + "imageurl, s.audit_status as auditstatus, s.audit_remark as auditremark, "
                + "s.shelf_status as shelfstatus, s.create_time as createtime, "
                + "s.update_time as updatetime from supply_info s inner join product_category c "
                + "on c.id = s.category_id inner join sys_user f on f.id = s.farmer_id");
        assertThat(sql).contains("where s.farmer_id = ?");
        assertThat(sql).contains("and s.audit_status = 1 and s.shelf_status = ?")
                .doesNotContain("s.audit_status = ?");
        assertThat(sql).endsWith("order by s.create_time desc, s.id desc limit ?, ?");
        assertThat(sql).doesNotContain("password").doesNotContain("select *").doesNotContain("${");
        assertThat(query.getBoundSql(params).getParameterMappings())
                .extracting(ParameterMapping::getProperty)
                .containsExactly("farmerId", "shelfStatus", "offset", "pageSize");
    }

    @Test
    void responseQueryUsesExplicitColumnsAndRequiresBothSupplyIdAndFarmerId() {
        MappedStatement query = configuration.getMappedStatement(NAMESPACE + "selectResponseForFarmer");
        assertThat(query.getResultMaps().get(0).getType()).isEqualTo(SupplyInfoResponse.class);
        HashMap<String, Object> params = new HashMap<String, Object>();
        params.put("id", 7L);
        params.put("farmerId", 2L);
        String sql = normalize(query.getBoundSql(params).getSql());
        assertThat(sql).contains("where s.id = ? and s.farmer_id = ?");
        assertThat(sql).contains("s.stock as stock");
        assertThat(sql).doesNotContain("password").doesNotContain("select *").doesNotContain("${");
        assertThat(query.getBoundSql(params).getParameterMappings())
                .extracting(ParameterMapping::getProperty).containsExactly("id", "farmerId");
    }

    @Test
    void selectByIdForUpdateUsesPrimaryKeyAndForUpdate() {
        MappedStatement query = configuration.getMappedStatement(NAMESPACE + "selectByIdForUpdate");
        HashMap<String, Object> params = new HashMap<String, Object>();
        params.put("id", 7L);
        String sql = normalize(query.getBoundSql(params).getSql());
        assertThat(sql).startsWith("select id, farmer_id, category_id, product_name, description, "
                + "price, stock, unit, origin, image_url, audit_status, audit_remark, shelf_status, "
                + "create_time, update_time from supply_info where id = ? for update");
        assertThat(sql).doesNotContain("${");
        assertThat(query.getBoundSql(params).getParameterMappings())
                .extracting(ParameterMapping::getProperty).containsExactly("id");
    }

    @Test
    void pendingQueriesAreOldestFirstAndNotRestrictedToCurrentFarmer() {
        HashMap<String, Object> params = new HashMap<String, Object>();
        params.put("offset", 10L);
        params.put("pageSize", 20);
        MappedStatement count = configuration.getMappedStatement(NAMESPACE + "countPendingSupplies");
        assertThat(normalize(count.getBoundSql(params).getSql())).isEqualTo(
                "select count(*) from supply_info s where s.audit_status = 0");
        assertThat(count.getBoundSql(params).getParameterMappings()).isEmpty();

        MappedStatement query = configuration.getMappedStatement(NAMESPACE + "selectPendingSupplies");
        String sql = normalize(query.getBoundSql(params).getSql());
        assertThat(sql).contains("where s.audit_status = 0");
        assertThat(sql).endsWith("order by s.create_time asc, s.id asc limit ?, ?");
        assertThat(sql).doesNotContain("farmer_id = ?").doesNotContain("${");
        assertThat(query.getBoundSql(params).getParameterMappings())
                .extracting(ParameterMapping::getProperty).containsExactly("offset", "pageSize");
    }

    @Test
    void updateSupplyChangesContentResetsAuditAndTakesSupplyOffShelf() {
        MappedStatement update = configuration.getMappedStatement(NAMESPACE + "updateSupplyInfo");
        SupplyInfo supply = supply();
        supply.setId(7L);
        String sql = normalize(update.getBoundSql(supply).getSql());
        assertThat(sql).isEqualTo("update supply_info set category_id = ?, product_name = ?, "
                + "description = ?, price = ?, unit = ?, origin = ?, image_url = ?, "
                + "audit_status = 0, audit_remark = null, shelf_status = 0 "
                + "where id = ? and farmer_id = ?");
        assertThat(sql).doesNotContain("shelf_status = ?").doesNotContain("farmer_id = ?,")
                .doesNotContain("stock").doesNotContain("${");
        assertThat(update.getBoundSql(supply).getParameterMappings())
                .extracting(ParameterMapping::getProperty)
                .containsExactly("categoryId", "productName", "description", "price", "unit",
                        "origin", "imageUrl", "id", "farmerId");
    }

    @Test
    void referenceCountersUseBoundSupplyIdForRemainingReferenceKinds() {
        HashMap<String, Object> params = single("supplyId", 7L);

        MappedStatement orderItemCount = configuration.getMappedStatement(
                NAMESPACE + "countOrderItemsBySupplyId");
        assertThat(normalize(orderItemCount.getBoundSql(params).getSql())).isEqualTo(
                "select count(*) from virtual_order_item where supply_info_id = ?");
        assertThat(orderItemCount.getBoundSql(params).getParameterMappings())
                .extracting(ParameterMapping::getProperty).containsExactly("supplyId");

        MappedStatement virtualOrderCount = configuration.getMappedStatement(
                NAMESPACE + "countVirtualOrdersBySupplyId");
        assertThat(normalize(virtualOrderCount.getBoundSql(params).getSql())).isEqualTo(
                "select count(*) from virtual_order where supply_info_id = ?");
        assertThat(virtualOrderCount.getBoundSql(params).getParameterMappings())
                .extracting(ParameterMapping::getProperty).containsExactly("supplyId");

        MappedStatement consultMessageCount = configuration.getMappedStatement(
                NAMESPACE + "countConsultMessagesBySupplyId");
        assertThat(normalize(consultMessageCount.getBoundSql(params).getSql())).isEqualTo(
                "select count(*) from consult_message where supply_info_id = ?");
        assertThat(consultMessageCount.getBoundSql(params).getParameterMappings())
                .extracting(ParameterMapping::getProperty).containsExactly("supplyId");
    }

    @Test
    void chatReferencesAreNoLongerCountedWhenDeletingSupply() {
        assertThat(configuration.hasStatement(NAMESPACE + "countChatMessagesBySupplyId"))
                .isFalse();
    }

    @Test
    void deleteSupplyAlwaysRequiresBothSupplyIdAndOwnerId() {
        MappedStatement delete = configuration.getMappedStatement(NAMESPACE + "deleteSupplyById");
        HashMap<String, Object> params = new HashMap<String, Object>();
        params.put("supplyId", 7L);
        params.put("farmerId", 2L);

        String sql = normalize(delete.getBoundSql(params).getSql());

        assertThat(sql).isEqualTo("delete from supply_info where id = ? and farmer_id = ?");
        assertThat(sql).doesNotContain("order").doesNotContain("chat").doesNotContain("${");
        assertThat(delete.getBoundSql(params).getParameterMappings())
                .extracting(ParameterMapping::getProperty).containsExactly("supplyId", "farmerId");
    }

    @Test
    void shelfStatusUpdateRequiresOwnerAndApprovedRecordAndOnlyChangesShelfField() {
        MappedStatement update = configuration.getMappedStatement(
                NAMESPACE + "updateShelfStatusForFarmer");
        HashMap<String, Object> params = new HashMap<String, Object>();
        params.put("supplyId", 7L);
        params.put("farmerId", 2L);
        params.put("shelfStatus", 0);
        String sql = normalize(update.getBoundSql(params).getSql());
        assertThat(sql).isEqualTo("update supply_info set shelf_status = ? where id = ? "
                + "and farmer_id = ? and audit_status = 1");
        assertThat(sql).doesNotContain("audit_status = ?").doesNotContain("${");
        assertThat(update.getBoundSql(params).getParameterMappings())
                .extracting(ParameterMapping::getProperty)
                .containsExactly("shelfStatus", "supplyId", "farmerId");
    }

    @Test
    void stockUpdateOnlyChangesStockForOwnSupply() {
        MappedStatement update = configuration.getMappedStatement(
                NAMESPACE + "updateStockForFarmer");
        HashMap<String, Object> params = new HashMap<String, Object>();
        params.put("supplyId", 7L);
        params.put("farmerId", 2L);
        params.put("stock", new BigDecimal("25.00"));
        String sql = normalize(update.getBoundSql(params).getSql());
        assertThat(sql).isEqualTo("update supply_info set stock = ? where id = ? "
                + "and farmer_id = ?");
        assertThat(sql).doesNotContain("audit_status").doesNotContain("shelf_status")
                .doesNotContain("price").doesNotContain("${");
        assertThat(update.getBoundSql(params).getParameterMappings())
                .extracting(ParameterMapping::getProperty)
                .containsExactly("stock", "supplyId", "farmerId");
    }

    @Test
    void auditUpdateChangesAuditFieldsTakesSupplyOffShelfAndRequiresPendingRecord() {
        MappedStatement update = configuration.getMappedStatement(NAMESPACE + "auditPendingSupply");
        HashMap<String, Object> params = new HashMap<String, Object>();
        params.put("supplyId", 7L);
        params.put("auditStatus", 2);
        params.put("auditRemark", "缺少产地");
        String sql = normalize(update.getBoundSql(params).getSql());
        assertThat(sql).isEqualTo("update supply_info set audit_status = ?, audit_remark = ?, "
                + "shelf_status = 0 "
                + "where id = ? and audit_status = 0");
        assertThat(sql).doesNotContain("shelf_status = ?").doesNotContain("${");
        assertThat(update.getBoundSql(params).getParameterMappings())
                .extracting(ParameterMapping::getProperty)
                .containsExactly("auditStatus", "auditRemark", "supplyId");
    }

    private static String normalize(String sql) {
        return sql.toLowerCase(Locale.ROOT).replaceAll("\\s+", " ").trim();
    }

    private static HashMap<String, Object> single(String name, Object value) {
        HashMap<String, Object> params = new HashMap<String, Object>();
        params.put(name, value);
        return params;
    }

    private static SupplyInfo supply() {
        SupplyInfo supply = new SupplyInfo();
        supply.setFarmerId(2L);
        supply.setCategoryId(2L);
        supply.setProductName("雷州青椒");
        supply.setDescription("新鲜青椒");
        supply.setPrice(new BigDecimal("2.50"));
        supply.setStock(new BigDecimal("25.00"));
        supply.setUnit("斤");
        supply.setOrigin("湛江");
        supply.setImageUrl("/images/pepper.jpg");
        supply.setAuditStatus(0);
        supply.setAuditRemark(null);
        supply.setShelfStatus(1);
        return supply;
    }
}
