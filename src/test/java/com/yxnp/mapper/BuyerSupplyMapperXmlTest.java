package com.yxnp.mapper;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.InputStream;
import java.util.HashMap;
import org.apache.ibatis.builder.xml.XMLMapperBuilder;
import org.apache.ibatis.io.Resources;
import org.apache.ibatis.mapping.MappedStatement;
import org.apache.ibatis.mapping.ParameterMapping;
import org.apache.ibatis.session.Configuration;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/**
 * 直接解析采购商浏览 SQL，验证可见性条件、动态筛选、排序白名单和绑定参数。
 */
class BuyerSupplyMapperXmlTest {

    private static final String NAMESPACE = "com.yxnp.mapper.SupplyInfoMapper.";

    private static Configuration configuration;

    @BeforeAll
    static void parseMapperXml() throws Exception {
        configuration = new Configuration();
        try (InputStream inputStream = Resources.getResourceAsStream("mapper/SupplyInfoMapper.xml")) {
            XMLMapperBuilder builder = new XMLMapperBuilder(inputStream, configuration,
                    "mapper/SupplyInfoMapper.xml", configuration.getSqlFragments());
            builder.parse();
        }
    }

    @Test
    void parsesBuyerStatements() {
        assertThat(configuration.hasStatement(NAMESPACE + "countBuyerSupplies")).isTrue();
        assertThat(configuration.hasStatement(NAMESPACE + "selectBuyerSupplies")).isTrue();
        assertThat(configuration.hasStatement(NAMESPACE + "selectBuyerSupplyById")).isTrue();
    }

    @Test
    void countUsesAllFiveVisibilityConditionsAndOptionalFiltersAreBound() {
        HashMap<String, Object> params = new HashMap<String, Object>();
        params.put("keyword", "菠萝");
        params.put("categoryId", 2L);
        MappedStatement count = configuration.getMappedStatement(NAMESPACE + "countBuyerSupplies");
        String sql = normalize(count.getBoundSql(params).getSql());
        assertThat(sql).contains("from supply_info s inner join product_category c on c.id = s.category_id "
                + "inner join sys_user f on f.id = s.farmer_id");
        assertThat(sql).contains("s.audit_status = 1", "s.shelf_status = 1", "f.role = 1",
                "f.status = 1", "c.status = 1", "locate(?, s.product_name) > 0",
                "s.category_id = ?");
        assertThat(count.getBoundSql(params).getParameterMappings())
                .extracting(ParameterMapping::getProperty).containsExactly("keyword", "categoryId");
    }

    @Test
    void listHasDatabaseOrderWhitelistAndBoundLimit() {
        HashMap<String, Object> params = new HashMap<String, Object>();
        params.put("keyword", null);
        params.put("categoryId", null);
        params.put("sortPrice", "asc");
        params.put("offset", 10L);
        params.put("pageSize", 10);
        MappedStatement query = configuration.getMappedStatement(NAMESPACE + "selectBuyerSupplies");
        String asc = normalize(query.getBoundSql(params).getSql());
        assertThat(asc).contains("order by s.price asc, s.id asc limit ?, ?");
        assertThat(asc).doesNotContain("${");
        params.put("sortPrice", "desc");
        assertThat(normalize(query.getBoundSql(params).getSql()))
                .contains("order by s.price desc, s.id desc limit ?, ?");
        params.put("sortPrice", null);
        assertThat(normalize(query.getBoundSql(params).getSql()))
                .contains("order by s.create_time desc, s.id desc limit ?, ?");
    }

    @Test
    void detailAppliesSameVisibilityInSql() {
        HashMap<String, Object> params = new HashMap<String, Object>();
        params.put("id", 5L);
        String sql = normalize(configuration
                .getMappedStatement(NAMESPACE + "selectBuyerSupplyById")
                .getBoundSql(params).getSql());
        assertThat(sql).contains("where s.id = ? and s.audit_status = 1 and s.shelf_status = 1 "
                + "and f.role = 1 and f.status = 1 and c.status = 1");
    }

    private static String normalize(String sql) {
        return sql.replaceAll("\\s+", " ").trim().toLowerCase();
    }
}
