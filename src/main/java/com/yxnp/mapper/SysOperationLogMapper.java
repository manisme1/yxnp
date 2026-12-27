package com.yxnp.mapper;

import com.yxnp.entity.SysOperationLog;
import java.time.LocalDateTime;
import java.util.List;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

/**
 * 独立用户操作日志 Mapper。
 */
@Mapper
public interface SysOperationLogMapper {

    /**
     * 写入一条操作日志。
     *
     * @param operationLog 操作日志实体
     * @return 插入行数
     */
    int insertOperationLog(SysOperationLog operationLog);

    /**
     * 统计符合条件的操作日志数量。
     *
     * @param username 用户名关键字，可为空
     * @param operationType 操作类型，可为空
     * @param startTime 开始时间（含）
     * @param endTimeExclusive 结束时间（不含）
     * @return 总条数
     */
    long countOperationLogs(@Param("username") String username,
                            @Param("operationType") String operationType,
                            @Param("startTime") LocalDateTime startTime,
                            @Param("endTimeExclusive") LocalDateTime endTimeExclusive);

    /**
     * 分页查询操作日志，默认按创建时间与 ID 倒序。
     *
     * @param username 用户名关键字，可为空
     * @param operationType 操作类型，可为空
     * @param startTime 开始时间（含）
     * @param endTimeExclusive 结束时间（不含）
     * @param offset 起始行号
     * @param pageSize 每页条数
     * @return 当前页日志
     */
    List<SysOperationLog> selectOperationLogs(@Param("username") String username,
                                              @Param("operationType") String operationType,
                                              @Param("startTime") LocalDateTime startTime,
                                              @Param("endTimeExclusive") LocalDateTime endTimeExclusive,
                                              @Param("offset") long offset,
                                              @Param("pageSize") int pageSize);
}
