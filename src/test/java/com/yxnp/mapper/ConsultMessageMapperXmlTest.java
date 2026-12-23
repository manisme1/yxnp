package com.yxnp.mapper;

import static org.assertj.core.api.Assertions.assertThat;

import com.yxnp.entity.ConsultMessage;
import java.io.InputStream;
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
 * 解析咨询消息 Mapper XML，检查 SQL 的用户归属条件和重复回复保护，不连接数据库。
 */
class ConsultMessageMapperXmlTest {

    private static final String NAMESPACE = "com.yxnp.mapper.ConsultMessageMapper.";

    private static Configuration configuration;

    @BeforeAll
    static void parseMapperXml() throws Exception {
        configuration = new Configuration();
        try (InputStream inputStream =
                     Resources.getResourceAsStream("mapper/ConsultMessageMapper.xml")) {
            XMLMapperBuilder builder = new XMLMapperBuilder(inputStream, configuration,
                    "mapper/ConsultMessageMapper.xml", configuration.getSqlFragments());
            builder.parse();
        }
    }

    @Test
    void mybatisParsesAllConsultMessageStatementsAndResultMap() {
        String[] statements = {
                "insertMessage", "selectBuyerMessageById", "selectFarmerMessageById",
                "selectBuyerMessages", "countBuyerMessages", "selectFarmerMessages",
                "countFarmerMessages", "replyMessage", "markMessageRead"
        };
        for (String statement : statements) {
            assertThat(configuration.hasStatement(NAMESPACE + statement))
                    .as("statement " + statement).isTrue();
        }
        List<String> properties = configuration
                .getResultMap(NAMESPACE + "consultMessageResponseMap")
                .getResultMappings().stream().map(ResultMapping::getProperty)
                .collect(Collectors.toList());
        assertThat(properties).containsExactly("id", "supplyInfoId", "supplyTitle",
                "senderId", "senderUsername", "senderName", "receiverId",
                "receiverUsername", "receiverName", "content", "replyContent",
                "replyTime", "isRead", "createTime", "updateTime");
    }

    @Test
    void insertMessageUsesGeneratedKeyWritableColumnsAndServerReadState() {
        MappedStatement insert = configuration.getMappedStatement(NAMESPACE + "insertMessage");
        ConsultMessage message = message(101L, 4L, 2L);
        message.setId(null);

        assertThat(insert.getKeyGenerator()).isInstanceOf(Jdbc3KeyGenerator.class);
        assertThat(insert.getKeyProperties()).containsExactly("id");
        assertThat(insert.getParameterMap().getType()).isEqualTo(ConsultMessage.class);
        String sql = normalize(insert.getBoundSql(message).getSql());
        assertThat(sql).isEqualTo("insert into consult_message (supply_info_id, sender_id, "
                + "receiver_id, content, is_read) values (?, ?, ?, ?, 0)");
        assertThat(sql).doesNotContain("${").doesNotContain("reply_content")
                .doesNotContain("reply_time").doesNotContain("create_time")
                .doesNotContain("update_time");
        assertThat(parameterProperties(insert, message)).containsExactly("supplyInfoId",
                "senderId", "receiverId", "content");
    }

    @Test
    void buyerQueriesAlwaysScopeToSenderAndKeepHistoricalMessagesVisible() {
        Map<String, Object> detailParams = map("id", 101L, "senderId", 4L);
        String detail = normalize(boundSql("selectBuyerMessageById", detailParams));
        assertThat(detail).contains("from consult_message m")
                .contains("where m.id = ? and m.sender_id = ?")
                .endsWith("limit 1").doesNotContain("${")
                .doesNotContain("audit_status").doesNotContain("shelf_status")
                .doesNotContain("c.status");
        assertThat(parameterProperties("selectBuyerMessageById", detailParams))
                .containsExactly("id", "senderId");

        Map<String, Object> listParams = map("senderId", 4L, "offset", 10L, "pageSize", 10);
        String list = normalize(boundSql("selectBuyerMessages", listParams));
        assertThat(list).contains("where m.sender_id = ?")
                .contains("order by m.create_time desc, m.id desc limit ?, ?")
                .doesNotContain("${");
        assertThat(parameterProperties("selectBuyerMessages", listParams))
                .containsExactly("senderId", "offset", "pageSize");
        String count = normalize(boundSql("countBuyerMessages", map("senderId", 4L)));
        assertThat(count).isEqualTo("select count(*) from consult_message m "
                + "where m.sender_id = ?");
        assertThat(count).doesNotContain("limit").doesNotContain("${");
    }

    @Test
    void farmerQueriesAlwaysScopeToReceiverAndOptionalReadState() {
        Map<String, Object> detailParams = map("id", 101L, "receiverId", 2L);
        String detail = normalize(boundSql("selectFarmerMessageById", detailParams));
        assertThat(detail).contains("where m.id = ? and m.receiver_id = ?")
                .endsWith("limit 1").doesNotContain("${")
                .doesNotContain("audit_status").doesNotContain("shelf_status");
        assertThat(parameterProperties("selectFarmerMessageById", detailParams))
                .containsExactly("id", "receiverId");

        Map<String, Object> withoutFilter = map("receiverId", 2L, "isRead", null,
                "offset", 0L, "pageSize", 10);
        String all = normalize(boundSql("selectFarmerMessages", withoutFilter));
        assertThat(all).contains("where m.receiver_id = ?")
                .doesNotContain("m.is_read = ?")
                .contains("order by m.create_time desc, m.id desc limit ?, ?")
                .doesNotContain("${");
        assertThat(parameterProperties("selectFarmerMessages", withoutFilter))
                .containsExactly("receiverId", "offset", "pageSize");
        assertThat(normalize(boundSql("countFarmerMessages",
                map("receiverId", 2L, "isRead", null))))
                .isEqualTo("select count(*) from consult_message m "
                        + "where m.receiver_id = ?");

        Map<String, Object> withFilter = map("receiverId", 2L, "isRead", 0,
                "offset", 0L, "pageSize", 10);
        String unread = normalize(boundSql("selectFarmerMessages", withFilter));
        assertThat(unread).contains("where m.receiver_id = ? and m.is_read = ?");
        assertThat(parameterProperties("selectFarmerMessages", withFilter))
                .containsExactly("receiverId", "isRead", "offset", "pageSize");
        assertThat(normalize(boundSql("countFarmerMessages",
                map("receiverId", 2L, "isRead", 1))))
                .isEqualTo("select count(*) from consult_message m "
                        + "where m.receiver_id = ? and m.is_read = ?");
    }

    @Test
    void replyIsOwnerScopedAndConditionallyWritesOnlyUnrepliedRows() {
        Map<String, Object> params = map("id", 101L, "receiverId", 2L,
                "replyContent", "农户回复");
        String sql = normalize(boundSql("replyMessage", params));

        assertThat(sql).isEqualTo("update consult_message set reply_content = ?, "
                + "reply_time = now(), is_read = 1, update_time = now() "
                + "where id = ? and receiver_id = ? and reply_content is null");
        assertThat(sql).doesNotContain("${");
        assertThat(parameterProperties("replyMessage", params))
                .containsExactly("replyContent", "id", "receiverId");
    }

    @Test
    void markReadIsOwnerScopedAndOnlyUpdatesUnreadRows() {
        Map<String, Object> params = map("id", 101L, "receiverId", 2L);
        String sql = normalize(boundSql("markMessageRead", params));

        assertThat(sql).isEqualTo("update consult_message set is_read = 1, "
                + "update_time = now() where id = ? and receiver_id = ? and is_read = 0");
        assertThat(sql).doesNotContain("${");
        assertThat(parameterProperties("markMessageRead", params))
                .containsExactly("id", "receiverId");
    }

    @Test
    void allStatementsUseBoundParametersAndNoTextSubstitution() {
        ConsultMessage message = message(101L, 4L, 2L);
        assertThat(normalize(boundSql("insertMessage", message))).doesNotContain("${");
        assertThat(normalize(boundSql("selectBuyerMessageById",
                map("id", 101L, "senderId", 4L)))).doesNotContain("${");
        assertThat(normalize(boundSql("selectFarmerMessageById",
                map("id", 101L, "receiverId", 2L)))).doesNotContain("${");
        assertThat(normalize(boundSql("selectBuyerMessages",
                map("senderId", 4L, "offset", 0L, "pageSize", 10)))).doesNotContain("${");
        assertThat(normalize(boundSql("countBuyerMessages",
                map("senderId", 4L)))).doesNotContain("${");
        assertThat(normalize(boundSql("selectFarmerMessages",
                map("receiverId", 2L, "isRead", null, "offset", 0L,
                        "pageSize", 10)))).doesNotContain("${");
        assertThat(normalize(boundSql("countFarmerMessages",
                map("receiverId", 2L, "isRead", null)))).doesNotContain("${");
        assertThat(normalize(boundSql("replyMessage",
                map("id", 101L, "receiverId", 2L, "replyContent", "回复"))))
                .doesNotContain("${");
        assertThat(normalize(boundSql("markMessageRead",
                map("id", 101L, "receiverId", 2L)))).doesNotContain("${");
    }

    private static ConsultMessage message(Long id, Long senderId, Long receiverId) {
        ConsultMessage message = new ConsultMessage();
        message.setId(id);
        message.setSupplyInfoId(9L);
        message.setSenderId(senderId);
        message.setReceiverId(receiverId);
        message.setContent("想长期采购柑橘");
        message.setReplyContent("农户回复");
        message.setReplyTime(LocalDateTime.of(2026, 12, 23, 21, 0));
        message.setIsRead(0);
        message.setCreateTime(LocalDateTime.of(2026, 12, 23, 20, 0));
        message.setUpdateTime(LocalDateTime.of(2026, 12, 23, 20, 0));
        return message;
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
