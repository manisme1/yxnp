package com.yxnp.common;

import java.util.Map;

/**
 * 七张业务表的实时记录数统计结果。
 * 仅包含可公开返回的统计信息，不包含用户名、密码或连接参数。
 */
public class DatabaseTableCountResult {

    /** 统计状态：UP 或 DOWN。 */
    private final String status;

    /** 当前连接的数据库名称。 */
    private final String database;

    /** 七张业务表的记录数，保持稳定的返回顺序。 */
    private final Map<String, Long> counts;

    /** 七张业务表记录数的合计，由本次查询结果计算。 */
    private final Long total;

    /** 面向调用方的结果说明，不包含敏感信息。 */
    private final String message;

    /**
     * 创建业务表记录数统计结果。
     *
     * @param status 统计状态
     * @param database 数据库名称
     * @param counts 七张业务表的记录数
     * @param total 记录数合计
     * @param message 结果说明
     */
    public DatabaseTableCountResult(String status, String database, Map<String, Long> counts,
                                    Long total, String message) {
        this.status = status;
        this.database = database;
        this.counts = counts;
        this.total = total;
        this.message = message;
    }

    /**
     * 构造统计成功的结果。
     *
     * @param database 数据库名称
     * @param counts 七张业务表的记录数
     * @param total 记录数合计
     * @return 状态为 UP 的统计结果
     */
    public static DatabaseTableCountResult up(String database, Map<String, Long> counts, Long total) {
        return new DatabaseTableCountResult("UP", database, counts, total, "业务表记录数统计成功");
    }

    /**
     * 构造统计失败的结果，不暴露底层异常细节。
     *
     * @return 状态为 DOWN 的统计结果
     */
    public static DatabaseTableCountResult down() {
        return new DatabaseTableCountResult("DOWN", null, null, null, "业务表记录数统计失败，请检查数据源配置");
    }

    public String getStatus() {
        return status;
    }

    public String getDatabase() {
        return database;
    }

    public Map<String, Long> getCounts() {
        return counts;
    }

    public Long getTotal() {
        return total;
    }

    public String getMessage() {
        return message;
    }
}
