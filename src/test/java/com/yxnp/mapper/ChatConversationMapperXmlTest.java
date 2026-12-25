package com.yxnp.mapper;

import org.junit.jupiter.api.Test;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.NodeList;
import org.xml.sax.InputSource;

import javax.xml.parsers.DocumentBuilder;
import javax.xml.parsers.DocumentBuilderFactory;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.StringReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 对新增 MyBatis Mapper XML 的离线结构检查。
 * 只读取 classpath 资源并解析 XML，不连接 MySQL，不执行 SQL。
 */
class ChatConversationMapperXmlTest {

    @Test
    void mapperXmlIsWellFormedAndDeclaresExpectedStatements() throws Exception {
        Document document = parse();

        assertThat(document.getDocumentElement().getTagName()).isEqualTo("mapper");
        assertThat(document.getDocumentElement().getAttribute("namespace"))
                .isEqualTo("com.yxnp.mapper.ChatConversationMapper");

        List<String> selects = statementIds(document, "select");
        assertThat(selects).containsExactlyInAnyOrder(
                "selectNormalConversation",
                "selectSupportConversationByUserId",
                "selectConversationById",
                "countUserMember",
                "countAdminSupportMember");
        List<String> inserts = statementIds(document, "insert");
        assertThat(inserts).containsExactlyInAnyOrder(
                "insertNormalConversationIfAbsent",
                "insertSupportConversationIfAbsent",
                "insertMemberIfAbsent");
        assertThat(document.getElementsByTagName("resultMap").getLength()).isEqualTo(1);
        assertThat(document.getElementsByTagName("resultMap").item(0).getAttributes()
                .getNamedItem("type").getNodeValue()).isEqualTo("com.yxnp.entity.ChatConversation");
    }

    @Test
    void normalAndSupportQueriesUseIndependentUniqueLookupRules() throws Exception {
        Document document = parse();

        String normal = statementText(document, "selectNormalConversation");
        assertThat(normal).contains("FROM chat_conversation")
                .contains("conversation_type = 1")
                .contains("user_low_id = #{userLowId,jdbcType=BIGINT}")
                .contains("user_high_id = #{userHighId,jdbcType=BIGINT}")
                .doesNotContain("support_user_id =");

        String support = statementText(document, "selectSupportConversationByUserId");
        assertThat(support).contains("FROM chat_conversation")
                .contains("conversation_type = 2")
                .contains("support_user_id = #{supportUserId,jdbcType=BIGINT}")
                .doesNotContain("user_low_id =");
    }

    @Test
    void insertStatementsIgnoreDuplicateKeysForConcurrentFirstCreation() throws Exception {
        Document document = parse();

        String normal = statementText(document, "insertNormalConversationIfAbsent");
        assertThat(normal).contains("INSERT IGNORE INTO chat_conversation")
                .contains("conversation_type")
                .contains("user_low_id")
                .contains("user_high_id");

        String support = statementText(document, "insertSupportConversationIfAbsent");
        assertThat(support).contains("INSERT IGNORE INTO chat_conversation")
                .contains("conversation_type")
                .contains("support_user_id");

        String member = statementText(document, "insertMemberIfAbsent");
        assertThat(member).contains("INSERT IGNORE INTO chat_conversation_member")
                .contains("conversation_id")
                .contains("member_key")
                .contains("member_type")
                .contains("user_id");
    }

    @Test
    void adminSupportMembershipIsSharedAndNotPerAdmin() throws Exception {
        Document document = parse();

        String adminCount = statementText(document, "countAdminSupportMember");
        assertThat(adminCount).contains("member_type = 2")
                .contains("member_key = 'ADMIN_SUPPORT'")
                .contains("user_id IS NULL");

        String userCount = statementText(document, "countUserMember");
        assertThat(userCount).contains("member_type = 1")
                .contains("user_id = #{userId,jdbcType=BIGINT}");
    }

    @Test
    void mapperUsesOnlyParameterPlaceholders() throws Exception {
        String xml = readResource();
        assertThat(xml).doesNotContain("${");
        assertThat(xml).contains("#{userLowId")
                .contains("#{userHighId")
                .contains("#{supportUserId")
                .contains("#{conversationId")
                .contains("#{memberKey");
    }

    private Document parse() throws Exception {
        DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
        factory.setValidating(false);
        factory.setNamespaceAware(false);
        factory.setFeature("http://apache.org/xml/features/nonvalidating/load-external-dtd", false);
        factory.setFeature("http://xml.org/sax/features/external-general-entities", false);
        factory.setFeature("http://xml.org/sax/features/external-parameter-entities", false);
        DocumentBuilder builder = factory.newDocumentBuilder();
        builder.setEntityResolver((publicId, systemId) ->
                new InputSource(new StringReader("")));
        return builder.parse(new ByteArrayInputStream(
                readResource().getBytes(StandardCharsets.UTF_8)));
    }

    private String readResource() throws Exception {
        try (InputStream input = getClass()
                .getResourceAsStream("/mapper/ChatConversationMapper.xml")) {
            assertThat(input).as("mapper XML classpath resource").isNotNull();
            ByteArrayOutputStream output = new ByteArrayOutputStream();
            byte[] buffer = new byte[4096];
            int read;
            while ((read = input.read(buffer)) != -1) {
                output.write(buffer, 0, read);
            }
            return new String(output.toByteArray(), StandardCharsets.UTF_8);
        }
    }

    private List<String> statementIds(Document document, String tagName) {
        List<String> ids = new ArrayList<>();
        NodeList statements = document.getElementsByTagName(tagName);
        for (int i = 0; i < statements.getLength(); i++) {
            ids.add(statements.item(i).getAttributes().getNamedItem("id").getNodeValue());
        }
        return ids;
    }

    private String statementText(Document document, String id) {
        NodeList statements = document.getElementsByTagName("*");
        for (int i = 0; i < statements.getLength(); i++) {
            Element element = (Element) statements.item(i);
            if (id.equals(element.getAttribute("id"))) {
                return element.getTextContent().replaceAll("\\s+", " ").trim();
            }
        }
        throw new AssertionError("未找到语句：" + id);
    }
}
