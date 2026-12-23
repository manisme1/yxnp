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
                + "where s.id = ? and c.status = 1 lock in share mode");
        assertThat(sql).contains("s.audit_status as auditstatus", "s.shelf_status as shelfstatus",
                "f.role as farmerrole", "f.status as farmerstatus");
        assertThat(query.getBoundSql(params).getParameterMappings())
                .extracting(ParameterMapping::getProperty).containsExactly("supplyInfoId");
        assertThat(query.getBoundSql(params).getSql()).doesNotContain("${");
    }

    private static String normalize(String sql) {
        return sql.replaceAll("\\s+", " ").trim().toLowerCase();
    }
}
