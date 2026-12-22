package com.yxnp.service;

import com.yxnp.common.DatabaseHealthResult;
import com.yxnp.common.DatabaseTableCountResult;

/**
 * 数据库健康检查服务，仅执行只读查询。
 */
public interface DatabaseHealthService {

    /**
     * 检查数据库连接并返回基础信息。
     *
     * @return 数据库健康检查结果
     */
    DatabaseHealthResult check();

    /**
     * 实时统计七张业务表的记录数及合计。
     *
     * @return 业务表记录数统计结果
     */
    DatabaseTableCountResult countBusinessTables();
}
