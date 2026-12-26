package com.yxnp.mapper;

import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 只读取本地 SQL 文本检查供应状态与聊天外键修正规则，不连接数据库，也不执行 SQL。
 */
class SupplyStatusMigrationSqlTest {

    private static final String SHELF_DEFAULT =
            "`SHELF_STATUS` TINYINT NOT NULL DEFAULT 0 COMMENT "
                    + "'上架状态：1-已上架，0-未上架或已下架'";

    private static final Path BASE_SCHEMA_SQL = Paths.get("sql", "02_create_tables.sql");

    private static final Path TEST_SCHEMA_SQL =
            Paths.get("sql", "test", "01_create_test_tables.sql");

    private static final Path SUPPLY_MIGRATION_SQL =
            Paths.get("sql", "07_fix_supply_status_and_chat_fk.sql");

    private static final Path CHAT_SNAPSHOT_DELETE_MIGRATION_SQL =
            Paths.get("sql", "08_allow_supply_delete_with_chat_snapshot.sql");

    private static final Path UNREAD_FLAGS_MIGRATION_SQL =
            Paths.get("sql", "09_add_unread_flags_for_completed_orders_and_approved_demands.sql");

    @Test
    void newSupplySchemasDefaultToOffShelf() throws Exception {
        assertThat(normalizedSql(BASE_SCHEMA_SQL)).contains(SHELF_DEFAULT);
        assertThat(normalizedSql(TEST_SCHEMA_SQL)).contains(SHELF_DEFAULT);
    }

    @Test
    void migrationOnlyClearsNonApprovedShelfStateAndFixesTheChatForeignKey() throws Exception {
        String sql = normalizedSql(SUPPLY_MIGRATION_SQL);

        assertThat(sql).contains("ALTER TABLE `SUPPLY_INFO` MODIFY COLUMN `SHELF_STATUS` TINYINT "
                        + "NOT NULL DEFAULT 0 COMMENT '上架状态：1-已上架，0-未上架或已下架'")
                .contains("UPDATE `SUPPLY_INFO` SET `SHELF_STATUS` = 0 "
                        + "WHERE `AUDIT_STATUS` IN (0, 2) AND `SHELF_STATUS` = 1")
                .contains("ALTER TABLE `CHAT_MESSAGE` DROP FOREIGN KEY `FK_CHAT_MESSAGE_SUPPLY`")
                .contains("ADD CONSTRAINT `FK_CHAT_MESSAGE_SUPPLY` FOREIGN KEY (`SUPPLY_INFO_ID`) "
                        + "REFERENCES `SUPPLY_INFO` (`ID`) ON DELETE RESTRICT ON UPDATE CASCADE")
                .contains("USE `YXNP`");
        assertThat(sql).doesNotContain("ON DELETE SET NULL")
                .doesNotContain("DELETE FROM")
                .doesNotContain("TRUNCATE TABLE")
                .doesNotContain("DROP TABLE")
                .doesNotContain("DROP COLUMN")
                .doesNotContain("ADD COLUMN");
    }

    @Test
    void migrationIsScopedToSupplyAndChatMessageWithoutDeletingRows() throws Exception {
        String sql = normalizedSql(SUPPLY_MIGRATION_SQL);

        assertThat(count(sql, "ALTER TABLE `SUPPLY_INFO`")).isEqualTo(1);
        assertThat(count(sql, "UPDATE `SUPPLY_INFO`")).isEqualTo(1);
        assertThat(count(sql, "ALTER TABLE `CHAT_MESSAGE`")).isEqualTo(2);
        assertThat(sql).doesNotContain("`CONSULT_MESSAGE`")
                .doesNotContain("`ORDER_ITEM`")
                .doesNotContain("`VIRTUAL_ORDER_ITEM`")
                .doesNotContain("`CART_ITEM`")
                .doesNotContain("${");
    }

    @Test
    void chatSnapshotMigrationAllowsSupplyDeletionToNullOnlyTheChatReference() throws Exception {
        String sql = normalizedSql(CHAT_SNAPSHOT_DELETE_MIGRATION_SQL);

        assertThat(sql).contains("USE `YXNP`")
                .contains("ALTER TABLE `CHAT_MESSAGE` DROP FOREIGN KEY `FK_CHAT_MESSAGE_SUPPLY`")
                .contains("ADD CONSTRAINT `FK_CHAT_MESSAGE_SUPPLY` FOREIGN KEY (`SUPPLY_INFO_ID`) "
                        + "REFERENCES `SUPPLY_INFO` (`ID`) ON DELETE SET NULL ON UPDATE CASCADE")
                .doesNotContain("ON DELETE RESTRICT")
                .doesNotContain("DELETE FROM")
                .doesNotContain("UPDATE `SUPPLY_INFO`")
                .doesNotContain("UPDATE `CHAT_MESSAGE`")
                .doesNotContain("TRUNCATE TABLE")
                .doesNotContain("DROP TABLE")
                .doesNotContain("DROP COLUMN")
                .doesNotContain("ADD COLUMN");
        assertThat(count(sql, "ALTER TABLE `CHAT_MESSAGE`")).isEqualTo(1);
        assertThat(count(sql, "DROP FOREIGN KEY `FK_CHAT_MESSAGE_SUPPLY`")).isEqualTo(1);
        assertThat(count(sql, "ADD CONSTRAINT `FK_CHAT_MESSAGE_SUPPLY`")).isEqualTo(1);
        assertThat(count(sql, "ALTER TABLE `SUPPLY_INFO`")).isZero();
        assertThat(sql).doesNotContain("`CHAT_CONVERSATION`")
                .doesNotContain("`ORDER_ITEM`").doesNotContain("`CONSULT_MESSAGE`");
    }

    @Test
    void completedOrderAndApprovedDemandUnreadMigrationOnlyAddsDefaultZeroFlags() throws Exception {
        String sql = normalizedSql(UNREAD_FLAGS_MIGRATION_SQL);

        assertThat(sql).contains("USE `YXNP`")
                .contains("ALTER TABLE `VIRTUAL_ORDER` ADD COLUMN `FARMER_COMPLETED_UNREAD` "
                        + "TINYINT NOT NULL DEFAULT 0 COMMENT "
                        + "'农户完成订单未读提示：0-已读，1-未读' AFTER `RECEIVE_TIME`")
                .contains("ALTER TABLE `PURCHASE_DEMAND` ADD COLUMN `BUYER_APPROVED_UNREAD` "
                        + "TINYINT NOT NULL DEFAULT 0 COMMENT "
                        + "'采购商审核通过未读提示：0-已读，1-未读' AFTER `AUDIT_REMARK`")
                .doesNotContain("UPDATE `VIRTUAL_ORDER`")
                .doesNotContain("UPDATE `PURCHASE_DEMAND`")
                .doesNotContain("INSERT ")
                .doesNotContain("DELETE FROM")
                .doesNotContain("TRUNCATE TABLE")
                .doesNotContain("DROP TABLE")
                .doesNotContain("DROP COLUMN")
                .doesNotContain("${");
        assertThat(count(sql, "ALTER TABLE `VIRTUAL_ORDER`")).isEqualTo(1);
        assertThat(count(sql, "ALTER TABLE `PURCHASE_DEMAND`")).isEqualTo(1);
        assertThat(count(sql, "ADD COLUMN `FARMER_COMPLETED_UNREAD`")).isEqualTo(1);
        assertThat(count(sql, "ADD COLUMN `BUYER_APPROVED_UNREAD`")).isEqualTo(1);
    }

    private String normalizedSql(Path path) throws Exception {
        String content = new String(Files.readAllBytes(path), StandardCharsets.UTF_8);
        return content.replaceAll("\\s+", " ").trim().toUpperCase();
    }

    private int count(String text, String token) {
        int count = 0;
        int index = 0;
        while ((index = text.indexOf(token, index)) >= 0) {
            count++;
            index += token.length();
        }
        return count;
    }
}
