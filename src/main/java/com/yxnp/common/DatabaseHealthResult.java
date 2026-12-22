package com.yxnp.common;

/**
 * 数据库只读健康检查结果。
 * 仅包含可公开返回的数据库状态，不包含用户名、密码或连接参数。
 */
public class DatabaseHealthResult {

    /** 数据库连接状态：UP 或 DOWN。 */
    private final String status;

    /** 当前连接的数据库名称。 */
    private final String database;

    /** MySQL 服务端版本号。 */
    private final String mysqlVersion;

    /** 当前数据库中的业务表数量。 */
    private final Long businessTableCount;

    /** 面向调用方的结果说明，不包含敏感信息。 */
    private final String message;

    /**
     * 创建数据库健康检查结果。
     *
     * @param status 连接状态
     * @param database 数据库名称
     * @param mysqlVersion MySQL 版本
     * @param businessTableCount 业务表数量
     * @param message 结果说明
     */
    public DatabaseHealthResult(String status, String database, String mysqlVersion,
                                Long businessTableCount, String message) {
        this.status = status;
        this.database = database;
        this.mysqlVersion = mysqlVersion;
        this.businessTableCount = businessTableCount;
        this.message = message;
    }

    /**
     * 构造数据库连接正常的结果。
     *
     * @param database 数据库名称
     * @param mysqlVersion MySQL 版本
     * @param businessTableCount 业务表数量
     * @return 状态为 UP 的健康检查结果
     */
    public static DatabaseHealthResult up(String database, String mysqlVersion, Long businessTableCount) {
        return new DatabaseHealthResult("UP", database, mysqlVersion, businessTableCount, "数据库连接正常");
    }

    /**
     * 构造数据库连接失败的结果，不暴露底层异常细节。
     *
     * @return 状态为 DOWN 的健康检查结果
     */
    public static DatabaseHealthResult down() {
        return new DatabaseHealthResult("DOWN", null, null, null, "数据库连接检查失败，请检查数据源配置");
    }

    public String getStatus() {
        return status;
    }

    public String getDatabase() {
        return database;
    }

    public String getMysqlVersion() {
        return mysqlVersion;
    }

    public Long getBusinessTableCount() {
        return businessTableCount;
    }

    public String getMessage() {
        return message;
    }
}
