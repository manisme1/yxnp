package com.yxnp.service;

import com.yxnp.dto.OperationLogPageResponse;
import com.yxnp.entity.SysOperationLog;

/**
 * 独立用户操作日志写入服务。
 */
public interface OperationLogService {

    /**
     * 在独立事务中写入操作日志。
     *
     * @param operationLog 操作日志实体
     */
    void record(SysOperationLog operationLog);

    /**
     * 按条件分页查询管理员操作日志。
     *
     * @param username 用户名关键字，可为空
     * @param operationType 操作类型，可为空
     * @param startTime 开始日期 yyyy-MM-dd，可为空
     * @param endTime 结束日期 yyyy-MM-dd，可为空且包含当天
     * @param page 页码，从 1 开始
     * @param pageSize 每页条数，1 到 50
     * @return 分页结果
     */
    OperationLogPageResponse getOperationLogs(String username, String operationType,
                                               String startTime, String endTime,
                                               int page, int pageSize);
}
