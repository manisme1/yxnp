package com.yxnp.mapper;

import org.junit.jupiter.api.Test;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.NodeList;
import org.xml.sax.InputSource;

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
 * 普通文字聊天的 MyBatis XML 离线检查。只读取 classpath 资源并解析 XML，
 * 不连接 MySQL，不执行任何 SQL。
 */
class ChatMessageMapperXmlTest {

    @Test
    void mapperXmlDeclaresExpectedStatementsAndMessageResultMap() throws Exception {
        Document document = parse();

        assertThat(document.getDocumentElement().getAttribute("namespace"))
                .isEqualTo("com.yxnp.mapper.ChatMessageMapper");
        assertThat(statementIds(document, "insert"))
                .containsExactlyInAnyOrder("insertTextMessage", "insertProductCardMessage");
        assertThat(statementIds(document, "update"))
                .containsExactlyInAnyOrder(
                        "updateConversationLastMessage",
                        "advanceLastReadMessage");
        assertThat(statementIds(document, "select"))
                .containsExactlyInAnyOrder(
                        "selectMessageById",
                        "countMessagesByConversation",
                        "selectMessagesByConversation",
                        "countUserConversations",
                        "selectUserConversationSummaries",
                        "countAdminSupportConversations",
                        "selectAdminSupportConversationSummaries",
                        "selectUserConversationMember",
                        "selectAdminSupportMember",
                        "selectConversationMemberById",
                        "countUnreadForUser",
                        "countUnreadForAdmin",
                        "countUnreadMessagesForUser",
                        "countUnreadMessagesForAdmin");
        assertThat(document.getElementsByTagName("resultMap").getLength()).isEqualTo(1);
        assertThat(document.getElementsByTagName("resultMap").item(0).getAttributes()
                .getNamedItem("type").getNodeValue()).isEqualTo("com.yxnp.entity.ChatMessage");
    }

    @Test
    void textInsertUsesGeneratedKeyAndPersistsChatMessageFields() throws Exception {
        Document document = parse();
        Element insert = statement(document, "insertTextMessage");
        String text = normalizedText(insert);

        assertThat(insert.getAttribute("useGeneratedKeys")).isEqualTo("true");
        assertThat(insert.getAttribute("keyProperty")).isEqualTo("id");
        assertThat(insert.getAttribute("parameterType")).isEqualTo("com.yxnp.entity.ChatMessage");
        assertThat(text)
                .contains("INSERT INTO chat_message")
                .contains("conversation_id")
                .contains("sender_id")
                .contains("sender_role")
                .contains("message_type")
                .contains("content")
                .contains("legacy_message_kind")
                .contains("#{conversationId}")
                .contains("#{senderId}")
                .contains("#{senderRole}")
                .contains("#{messageType}")
                .contains("#{content}");
    }

    @Test
    void productCardInsertPersistsServerSnapshotFieldsWithGeneratedKey() throws Exception {
        Document document = parse();
        Element insert = statement(document, "insertProductCardMessage");
        String text = normalizedText(insert);

        assertThat(insert.getAttribute("useGeneratedKeys")).isEqualTo("true");
        assertThat(insert.getAttribute("keyProperty")).isEqualTo("id");
        assertThat(insert.getAttribute("parameterType")).isEqualTo("com.yxnp.entity.ChatMessage");
        assertThat(text)
                .contains("INSERT INTO chat_message")
                .contains("message_type")
                .contains("#{messageType}")
                .contains("#{supplyInfoId}")
                .contains("#{supplyName}")
                .contains("#{supplyImageUrl}")
                .contains("#{supplyPrice}")
                .contains("#{supplyUnit}")
                .contains("#{supplyOrigin}")
                .contains("#{supplyCategoryName}")
                .contains("#{supplyDescription}")
                .contains("legacy_consult_message_id, legacy_message_kind")
                .contains("NULL, NULL, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP");
    }

    @Test
    void conversationSummaryRecognizesNewAndLegacyCardTypes() throws Exception {
        String xml = readResource();

        assertThat(xml).contains("latest.message_type IN ('SUPPLY_CARD', 'PRODUCT_CARD')")
                .contains("THEN '[商品卡片]'")
                .contains("ELSE LEFT(COALESCE(latest.content, ''), 80)");
    }

    @Test
    void historyIsScopedToConversationAndUsesStableNewestFirstPagination() throws Exception {
        Document document = parse();

        String count = statementText(document, "countMessagesByConversation");
        assertThat(count).contains("FROM chat_message")
                .contains("WHERE conversation_id = #{conversationId}");

        String messages = statementText(document, "selectMessagesByConversation");
        assertThat(messages)
                .contains("FROM chat_message")
                .contains("WHERE conversation_id = #{conversationId}")
                .contains("ORDER BY create_time DESC, id DESC")
                .contains("LIMIT #{offset}, #{pageSize}");
    }

    @Test
    void historyReadsStoredProductSnapshotWithoutJoiningLiveSupply() throws Exception {
        Document document = parse();
        String xml = readResource();
        String messages = statementText(document, "selectMessagesByConversation");

        assertThat(xml)
                .contains("supply_name")
                .contains("supply_image_url")
                .contains("supply_price")
                .contains("supply_unit")
                .contains("supply_origin")
                .contains("supply_category_name")
                .contains("supply_description");
        assertThat(messages).doesNotContain("supply_info")
                .doesNotContain("JOIN");
        assertThat(statementText(document, "selectMessageById")).doesNotContain("supply_info")
                .doesNotContain("JOIN");
    }

    @Test
    void userConversationListIsRestrictedToJoinedUserSessionsAndLatestMessage() throws Exception {
        Document document = parse();
        String list = statementText(document, "selectUserConversationSummaries");

        assertThat(list)
                .contains("INNER JOIN chat_conversation_member cm")
                .contains("cm.user_id = #{userId}")
                .contains("cm.member_type = 1")
                .contains("MAX(latest_message.id)")
                .contains("latest.create_time DESC")
                .contains("LIMIT #{offset}, #{pageSize}");
        assertThat(statementText(document, "countUserConversations"))
                .contains("cm.user_id = #{userId}")
                .contains("cm.member_type = 1");
    }

    @Test
    void unreadRulesExcludeOwnMessagesAndAdminUnreadCountsOnlyCustomerMessages() throws Exception {
        Document document = parse();
        String xml = readResource();
        String userUnread = normalizedText(statement(document, "UserUnreadCountSql"));
        String adminUnread = normalizedText(statement(document, "AdminUnreadCountSql"));

        assertThat(userUnread)
                .contains("unread_message.conversation_id = c.id")
                .contains("unread_message.sender_id != #{userId}")
                .contains("unread_message.id > COALESCE(cm.last_read_message_id, 0)");
        assertThat(adminUnread)
                .contains("unread_message.conversation_id = c.id")
                .contains("unread_message.sender_role IN (1, 2)")
                .contains("unread_message.id > COALESCE(cm.last_read_message_id, 0)");
        assertThat(xml).contains("<sql id=\"UserUnreadFilter\">")
                .contains("<sql id=\"AdminUnreadFilter\">")
                .contains("<include refid=\"UserUnreadFilter\"/>")
                .contains("<include refid=\"AdminUnreadFilter\"/>");
    }

    @Test
    void globalUnreadCountUsesUserMembershipAndLastReadThresholdForAllConversationTypes()
            throws Exception {
        String unread = statementText(parse(), "countUnreadMessagesForUser");

        assertThat(unread)
                .contains("FROM chat_message unread_message")
                .contains("INNER JOIN chat_conversation_member cm")
                .contains("cm.conversation_id = unread_message.conversation_id")
                .contains("cm.user_id = #{userId}")
                .contains("cm.member_type = 1")
                .contains("unread_message.sender_id != #{userId}")
                .contains("unread_message.id > COALESCE(cm.last_read_message_id, 0)")
                .doesNotContain("conversation_type")
                .doesNotContain("sender_role")
                .doesNotContain("ADMIN_SUPPORT");
    }

    @Test
    void adminGlobalUnreadCountUsesSharedSupportMembershipAndSkipsAdminReplies() throws Exception {
        String unread = statementText(parse(), "countUnreadMessagesForAdmin");

        assertThat(unread)
                .contains("FROM chat_message unread_message")
                .contains("INNER JOIN chat_conversation c")
                .contains("c.id = unread_message.conversation_id")
                .contains("cm.member_key = 'ADMIN_SUPPORT'")
                .contains("cm.member_type = 2")
                .contains("cm.user_id IS NULL")
                .contains("c.conversation_type = 2")
                .contains("unread_message.sender_role IN (1, 2)")
                .contains("unread_message.id > COALESCE(cm.last_read_message_id, 0)");
    }

    @Test
    void adminSupportListUsesSharedMemberAndDoesNotUseOrdinaryMembership() throws Exception {
        Document document = parse();

        assertThat(statementText(document, "countAdminSupportConversations"))
                .contains("cm.member_key = 'ADMIN_SUPPORT'")
                .contains("cm.member_type = 2")
                .contains("cm.user_id IS NULL")
                .contains("c.conversation_type = 2");
        assertThat(statementText(document, "selectAdminSupportConversationSummaries"))
                .contains("cm.member_key = 'ADMIN_SUPPORT'")
                .contains("cm.member_type = 2")
                .contains("cm.user_id IS NULL")
                .contains("c.support_user_id AS peerUserId")
                .contains("MAX(latest_message.id)");
        String adminMember = statementText(document, "selectAdminSupportMember");
        assertThat(adminMember)
                .contains("member_key = 'ADMIN_SUPPORT'")
                .contains("user_id IS NULL");
        String userMember = statementText(document, "selectUserConversationMember");
        assertThat(userMember)
                .contains("user_id = #{userId}")
                .contains("member_type = 1")
                .doesNotContain("ADMIN_SUPPORT");
    }

    @Test
    void readPointerOnlyMovesForwardAndUnreadCountersUseLastReadThreshold() throws Exception {
        Document document = parse();
        String advance = statementText(document, "advanceLastReadMessage");

        assertThat(advance)
                .contains("UPDATE chat_conversation_member")
                .contains("last_read_message_id = #{lastReadMessageId}")
                .contains("last_read_message_id IS NULL OR last_read_message_id < #{lastReadMessageId}");
        assertThat(statementText(document, "countUnreadForUser"))
                .contains("conversation_id = #{conversationId}")
                .contains("sender_id != #{userId}")
                .contains("id > COALESCE(#{lastReadMessageId}, 0)");
        assertThat(statementText(document, "countUnreadForAdmin"))
                .contains("conversation_id = #{conversationId}")
                .contains("sender_role IN (1, 2)")
                .contains("id > COALESCE(#{lastReadMessageId}, 0)");
    }

    @Test
    void mapperUsesOnlyParameterPlaceholders() throws Exception {
        String xml = readResource();

        assertThat(xml).doesNotContain("${");
        assertThat(xml).contains("#{userId}")
                .contains("#{conversationId}")
                .contains("#{messageId}")
                .contains("#{lastReadMessageId}")
                .contains("#{offset}")
                .contains("#{pageSize}");
    }

    private Document parse() throws Exception {
        DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
        factory.setValidating(false);
        factory.setNamespaceAware(false);
        factory.setFeature("http://apache.org/xml/features/nonvalidating/load-external-dtd", false);
        factory.setFeature("http://xml.org/sax/features/external-general-entities", false);
        factory.setFeature("http://xml.org/sax/features/external-parameter-entities", false);
        return factory.newDocumentBuilder().parse(new InputSource(
                new StringReader(readResource())));
    }

    private String readResource() throws Exception {
        try (InputStream input = getClass()
                .getResourceAsStream("/mapper/ChatMessageMapper.xml")) {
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
        List<String> ids = new ArrayList<String>();
        NodeList statements = document.getElementsByTagName(tagName);
        for (int i = 0; i < statements.getLength(); i++) {
            ids.add(statements.item(i).getAttributes().getNamedItem("id").getNodeValue());
        }
        return ids;
    }

    private Element statement(Document document, String id) {
        NodeList statements = document.getElementsByTagName("*");
        for (int i = 0; i < statements.getLength(); i++) {
            Element element = (Element) statements.item(i);
            if (id.equals(element.getAttribute("id"))) {
                return element;
            }
        }
        throw new AssertionError("未找到语句：" + id);
    }

    private String statementText(Document document, String id) {
        return normalizedText(statement(document, id));
    }

    private String normalizedText(Element element) {
        return element.getTextContent().replaceAll("\\s+", " ").trim();
    }
}
