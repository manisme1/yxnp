package com.yxnp.mapper;

import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 对聊天建表与迁移 SQL 文件的离线规则检查。
 * 只读取文件文本，绝不连接数据库，也绝不执行其中任何语句。
 */
class ChatSqlSchemaTest {

    private static final Path SCHEMA_SQL = Paths.get("sql", "05_create_chat_tables.sql");

    private static final Path MIGRATION_SQL =
            Paths.get("sql", "06_migrate_consult_message_to_chat.sql");

    @Test
    void schemaAddsThreeChatTablesWithoutChangingExistingSchema() throws Exception {
        String sql = normalizedSql(SCHEMA_SQL);

        assertThat(count(sql, "CREATE TABLE IF NOT EXISTS")).isEqualTo(3);
        assertThat(sql).contains("CREATE TABLE IF NOT EXISTS `CHAT_CONVERSATION`")
                .contains("CREATE TABLE IF NOT EXISTS `CHAT_MESSAGE`")
                .contains("CREATE TABLE IF NOT EXISTS `CHAT_CONVERSATION_MEMBER`")
                .contains("`CONVERSATION_TYPE` TINYINT NOT NULL")
                .contains("`USER_LOW_ID` BIGINT DEFAULT NULL")
                .contains("`USER_HIGH_ID` BIGINT DEFAULT NULL")
                .contains("`SUPPORT_USER_ID` BIGINT DEFAULT NULL")
                .contains("`LAST_MESSAGE_TIME` DATETIME")
                .contains("`SENDER_ROLE` TINYINT NOT NULL")
                .contains("`MESSAGE_TYPE` VARCHAR(20) NOT NULL DEFAULT 'TEXT'")
                .contains("`SUPPLY_NAME` VARCHAR(100)")
                .contains("`SUPPLY_IMAGE_URL` VARCHAR(255)")
                .contains("`SUPPLY_PRICE` DECIMAL(10,2)")
                .contains("`SUPPLY_ORIGIN` VARCHAR(100)")
                .contains("`SUPPLY_DESCRIPTION` TEXT")
                .contains("`LEGACY_CONSULT_MESSAGE_ID` BIGINT")
                .contains("`LEGACY_MESSAGE_KIND` VARCHAR(16)")
                .contains("`MEMBER_KEY` VARCHAR(64) NOT NULL")
                .contains("`LAST_READ_MESSAGE_ID` BIGINT")
                .contains("UNIQUE KEY `UK_CHAT_MESSAGE_LEGACY` "
                        + "(`LEGACY_CONSULT_MESSAGE_ID`, `LEGACY_MESSAGE_KIND`)");

        assertThat(count(sql, "ENGINE=INNODB")).isEqualTo(3);
        assertThat(sql).doesNotContain("DROP TABLE")
                .doesNotContain("TRUNCATE TABLE")
                .doesNotContain("DELETE FROM")
                .doesNotContain("ALTER TABLE");
    }

    @Test
    void schemaProtectsNormalSupportAndSharedAdminMembershipUniqueness() throws Exception {
        String sql = normalizedSql(SCHEMA_SQL);

        assertThat(sql).contains("UNIQUE KEY `UK_CHAT_CONVERSATION_NORMAL` "
                        + "(`USER_LOW_ID`, `USER_HIGH_ID`)")
                .contains("UNIQUE KEY `UK_CHAT_CONVERSATION_SUPPORT` (`SUPPORT_USER_ID`)")
                .contains("UNIQUE KEY `UK_CHAT_MEMBER_CONVERSATION_KEY` "
                        + "(`CONVERSATION_ID`, `MEMBER_KEY`)")
                .contains("`MEMBER_KEY` VARCHAR(64) NOT NULL")
                .contains("'ADMIN_SUPPORT'")
                .contains("`USER_ID` BIGINT DEFAULT NULL")
                .contains("FOREIGN KEY (`SUPPLY_INFO_ID`) REFERENCES `SUPPLY_INFO` (`ID`) "
                        + "ON DELETE SET NULL");
    }

    @Test
    void migrationConvertsOldConsultIntoInitialAndReplyTextMessages() throws Exception {
        String sql = normalizedSql(MIGRATION_SQL);

        assertThat(sql).contains("START TRANSACTION")
                .contains("COMMIT;")
                .contains("INSERT IGNORE INTO `CHAT_CONVERSATION`")
                .contains("LEAST(`SENDER_ID`, `RECEIVER_ID`)")
                .contains("GREATEST(`SENDER_ID`, `RECEIVER_ID`)")
                .contains("'TEXT'")
                .contains("'INITIAL'")
                .contains("'REPLY'")
                .contains("`REPLY_CONTENT`")
                .contains("COALESCE(M.`REPLY_TIME`, M.`UPDATE_TIME`, M.`CREATE_TIME`)")
                .contains("`LEGACY_CONSULT_MESSAGE_ID`")
                .contains("`LEGACY_MESSAGE_KIND`");
        assertThat(sql).doesNotContain("'SUPPLY_CARD'");
    }

    @Test
    void migrationIsIdempotentAndLeavesOldConsultDataUntouched() throws Exception {
        String sql = normalizedSql(MIGRATION_SQL);

        assertThat(count(sql, "INSERT IGNORE INTO")).isGreaterThanOrEqualTo(5);
        assertThat(count(sql, "NOT EXISTS (")).isEqualTo(2);
        assertThat(sql).contains("WHERE MEMBER.`LAST_READ_MESSAGE_ID` IS NULL OR "
                        + "MEMBER.`LAST_READ_MESSAGE_ID` < LEGACY.`MAX_LEGACY_MESSAGE_ID`")
                .contains("`LAST_READ_TIME`")
                .contains("CONVERSATION.`LAST_MESSAGE_TIME` < "
                        + "LATEST.`LATEST_MESSAGE_TIME`")
                .doesNotContain("UPDATE `CONSULT_MESSAGE`")
                .doesNotContain("DELETE FROM `CONSULT_MESSAGE`")
                .doesNotContain("DROP TABLE")
                .doesNotContain("TRUNCATE TABLE");
    }

    private String normalizedSql(Path path) throws Exception {
        String content = new String(Files.readAllBytes(path), StandardCharsets.UTF_8);
        return content.replaceAll("\\s+", " ").trim().toUpperCase();
    }

    private int count(String text, String token) {
        Matcher matcher = Pattern.compile(Pattern.quote(token)).matcher(text);
        int count = 0;
        while (matcher.find()) {
            count++;
        }
        return count;
    }
}
