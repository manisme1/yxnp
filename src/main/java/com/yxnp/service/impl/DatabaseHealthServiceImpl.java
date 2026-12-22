package com.yxnp.service.impl;

import com.yxnp.common.DatabaseHealthResult;
import com.yxnp.common.DatabaseTableCountResult;
import com.yxnp.mapper.DatabaseHealthMapper;
import com.yxnp.service.DatabaseHealthService;
import java.util.LinkedHashMap;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

/**
 * 数据库只读健康检查实现。
 * 查询失败时返回明确的 DOWN 状态，不伪造连接成功。
 */
@Service
public class DatabaseHealthServiceImpl implements DatabaseHealthService {

    private static final Logger LOGGER = LoggerFactory.getLogger(DatabaseHealthServiceImpl.class);

    private final DatabaseHealthMapper databaseHealthMapper;

    /**
     * 注入只读健康检查 Mapper。
     *
     * @param databaseHealthMapper 健康检查 Mapper
     */
    public DatabaseHealthServiceImpl(DatabaseHealthMapper databaseHealthMapper) {
        this.databaseHealthMapper = databaseHealthMapper;
    }

    /**
     * 依次查询数据库名称、MySQL 版本和基础表数量。
     *
     * @return 数据库健康检查结果
     */
    @Override
    public DatabaseHealthResult check() {
        try {
            String databaseName = databaseHealthMapper.selectDatabaseName();
            String mysqlVersion = databaseHealthMapper.selectMysqlVersion();
            Long businessTableCount = databaseHealthMapper.selectBusinessTableCount();
            if (databaseName == null || mysqlVersion == null || businessTableCount == null) {
                LOGGER.error("数据库健康检查返回了空结果");
                return DatabaseHealthResult.down();
            }
            return DatabaseHealthResult.up(databaseName, mysqlVersion, businessTableCount);
        } catch (Exception exception) {
            LOGGER.error("数据库只读健康检查失败", exception);
            return DatabaseHealthResult.down();
        }
    }

    /**
     * 分别查询七张业务表的真实记录数，并计算合计。
     * 任一查询失败或返回空值时返回明确的 DOWN 状态。
     *
     * @return 业务表记录数统计结果
     */
    @Override
    public DatabaseTableCountResult countBusinessTables() {
        try {
            String databaseName = databaseHealthMapper.selectDatabaseName();
            if (databaseName == null) {
                LOGGER.error("业务表记录数统计失败：当前数据库名称为空");
                return DatabaseTableCountResult.down();
            }

            LinkedHashMap<String, Long> counts = new LinkedHashMap<String, Long>();
            counts.put("sys_user", requireCount(databaseHealthMapper.countSysUser(), "sys_user"));
            counts.put("product_category",
                    requireCount(databaseHealthMapper.countProductCategory(), "product_category"));
            counts.put("supply_info", requireCount(databaseHealthMapper.countSupplyInfo(), "supply_info"));
            counts.put("purchase_demand",
                    requireCount(databaseHealthMapper.countPurchaseDemand(), "purchase_demand"));
            counts.put("consult_message",
                    requireCount(databaseHealthMapper.countConsultMessage(), "consult_message"));
            counts.put("virtual_order", requireCount(databaseHealthMapper.countVirtualOrder(), "virtual_order"));
            counts.put("virtual_order_item",
                    requireCount(databaseHealthMapper.countVirtualOrderItem(), "virtual_order_item"));

            long total = 0L;
            for (Long count : counts.values()) {
                total += count;
            }
            return DatabaseTableCountResult.up(databaseName, counts, total);
        } catch (Exception exception) {
            LOGGER.error("业务表记录数统计失败", exception);
            return DatabaseTableCountResult.down();
        }
    }

    /**
     * 确认 COUNT 查询返回非空。
     *
     * @param count COUNT 查询结果
     * @param tableName 业务表名称
     * @return 非空记录数
     */
    private long requireCount(Long count, String tableName) {
        if (count == null) {
            throw new IllegalStateException("表 " + tableName + " 的 COUNT 查询返回空值");
        }
        return count;
    }
}
