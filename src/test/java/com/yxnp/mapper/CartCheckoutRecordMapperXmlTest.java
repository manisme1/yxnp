package com.yxnp.mapper;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.InputStream;
import java.util.HashMap;
import org.apache.ibatis.builder.xml.XMLMapperBuilder;
import org.apache.ibatis.io.Resources;
import org.apache.ibatis.mapping.MappedStatement;
import org.apache.ibatis.session.Configuration;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/**
 * 解析整次结算记录 Mapper XML，检查唯一查询、Token 条件和 SQL 参数绑定。
 */
class CartCheckoutRecordMapperXmlTest {

    private static final String NAMESPACE = "com.yxnp.mapper.CartCheckoutRecordMapper.";
    private static Configuration configuration;

    @BeforeAll
    static void parseMapperXml() throws Exception {
        configuration = new Configuration();
        try (InputStream inputStream = Resources.getResourceAsStream(
                "mapper/CartCheckoutRecordMapper.xml")) {
            new XMLMapperBuilder(inputStream, configuration,
                    "mapper/CartCheckoutRecordMapper.xml", configuration.getSqlFragments()).parse();
        }
    }

    @Test
    void parsesAllCheckoutRecordStatements() {
        assertThat(configuration.hasStatement(NAMESPACE + "selectByBuyerAndKey")).isTrue();
        assertThat(configuration.hasStatement(NAMESPACE + "insert")).isTrue();
        assertThat(configuration.hasStatement(NAMESPACE + "claimStale")).isTrue();
        assertThat(configuration.hasStatement(NAMESPACE + "touchProcessing")).isTrue();
        assertThat(configuration.hasStatement(NAMESPACE + "complete")).isTrue();
    }

    @Test
    void lookupUsesBuyerAndKeyWithBoundParameters() {
        HashMap<String, Object> params = new HashMap<String, Object>();
        params.put("buyerId", 10L);
        params.put("idempotencyKey", "33333333-3333-4333-8333-333333333333");
        MappedStatement query = configuration.getMappedStatement(
                NAMESPACE + "selectByBuyerAndKey");
        String sql = normalize(query.getBoundSql(params).getSql());
        assertThat(sql).contains("from cart_checkout_record",
                "where buyer_id = ? and idempotency_key = ?");
        assertThat(query.getBoundSql(params).getParameterMappings())
                .extracting("property").containsExactly("buyerId", "idempotencyKey");
    }

    @Test
    void staleClaimAndCompletionAreTokenProtectedAndBounded() {
        HashMap<String, Object> params = new HashMap<String, Object>();
        params.put("id", 7L);
        params.put("processingToken", "new-token");
        params.put("checkoutResult", "{}");
        MappedStatement claim = configuration.getMappedStatement(NAMESPACE + "claimStale");
        String claimSql = normalize(claim.getBoundSql(params).getSql());
        assertThat(claimSql).contains("set processing_token = ?, updated_at = now()",
                "where id = ? and status = 0",
                "updated_at < date_sub(now(), interval 60 second)");

        MappedStatement complete = configuration.getMappedStatement(NAMESPACE + "complete");
        String completeSql = normalize(complete.getBoundSql(params).getSql());
        assertThat(completeSql).contains("set checkout_result = ?, status = 1, updated_at = now()",
                "where id = ? and status = 0 and processing_token = ?");
        assertThat(complete.getBoundSql(params).getSql()).doesNotContain("${");
    }

    @Test
    void touchProcessingChecksBothOwnerTokenAndProcessingState() {
        HashMap<String, Object> params = new HashMap<String, Object>();
        params.put("id", 7L);
        params.put("processingToken", "token");
        MappedStatement touch = configuration.getMappedStatement(NAMESPACE + "touchProcessing");
        String sql = normalize(touch.getBoundSql(params).getSql());
        assertThat(sql).contains("set updated_at = now()",
                "where id = ? and status = 0 and processing_token = ?");
    }

    private static String normalize(String sql) {
        return sql.replaceAll("\\s+", " ").trim().toLowerCase();
    }
}
