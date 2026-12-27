package com.yxnp.service.impl;

import com.yxnp.dto.OperationLogPageResponse;
import com.yxnp.dto.OperationLogResponse;
import com.yxnp.entity.SysOperationLog;
import com.yxnp.exception.OperationLogBusinessException;
import com.yxnp.mapper.SysOperationLogMapper;
import com.yxnp.service.OperationLogService;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * 独立用户操作日志写入实现。
 * 日志使用独立事务，业务事务回滚不影响日志；日志写入失败也不会影响业务响应。
 */
@Service
public class OperationLogServiceImpl implements OperationLogService {

    private static final Logger LOGGER = LoggerFactory.getLogger(OperationLogServiceImpl.class);

    private static final int MAX_PAGE_SIZE = 50;

    private static final int MAX_USERNAME_LENGTH = 50;

    private static final int MAX_OPERATION_TYPE_LENGTH = 50;

    private final SysOperationLogMapper sysOperationLogMapper;

    public OperationLogServiceImpl(SysOperationLogMapper sysOperationLogMapper) {
        this.sysOperationLogMapper = sysOperationLogMapper;
    }

    /**
     * 在 REQUIRES_NEW 独立事务中写入操作日志，并在 IDEA 控制台输出中文日志。
     *
     * @param operationLog 操作日志实体
     */
    @Override
    @Transactional(propagation = Propagation.REQUIRES_NEW, rollbackFor = Exception.class)
    public void record(SysOperationLog operationLog) {
        if (operationLog.getCreateTime() == null) {
            operationLog.setCreateTime(LocalDateTime.now());
        }
        LOGGER.info("操作日志｜类型={}｜描述={}｜用户ID={}｜用户名={}｜角色={}｜请求={} {}｜IP={}",
                operationLog.getOperationType(), operationLog.getDescription(),
                operationLog.getUserId(), operationLog.getUsername(), operationLog.getRole(),
                operationLog.getRequestMethod(), operationLog.getRequestPath(),
                operationLog.getIp());
        sysOperationLogMapper.insertOperationLog(operationLog);
    }

    /**
     * 查询操作日志。日期按自然日处理，结束日期次日零点作为不含上界的查询条件。
     */
    @Override
    public OperationLogPageResponse getOperationLogs(String username, String operationType,
                                                      String startTime, String endTime,
                                                      int page, int pageSize) {
        if (page < 1) {
            throw OperationLogBusinessException.invalidRequest("页码必须大于等于1");
        }
        if (pageSize < 1 || pageSize > MAX_PAGE_SIZE) {
            throw OperationLogBusinessException.invalidRequest("每页条数必须在1到50之间");
        }
        String normalizedUsername = normalizeUsername(username);
        String normalizedOperationType = normalizeOperationType(operationType);
        LocalDate startDate = parseDate(startTime, "开始日期");
        LocalDate endDate = parseDate(endTime, "结束日期");
        if (startDate != null && endDate != null && startDate.isAfter(endDate)) {
            throw OperationLogBusinessException.invalidRequest("开始日期不能晚于结束日期");
        }
        LocalDateTime start = startDate == null ? null : startDate.atStartOfDay();
        LocalDateTime endExclusive = null;
        if (endDate != null) {
            try {
                endExclusive = endDate.plusDays(1L).atStartOfDay();
            } catch (RuntimeException ex) {
                throw OperationLogBusinessException.invalidRequest("结束日期超出支持范围");
            }
        }

        long total = sysOperationLogMapper.countOperationLogs(
                normalizedUsername, normalizedOperationType, start, endExclusive);
        long offset = ((long) page - 1L) * (long) pageSize;
        if (total <= 0L || offset >= total) {
            return new OperationLogPageResponse(
                    Collections.<OperationLogResponse>emptyList(), total, page, pageSize);
        }
        List<SysOperationLog> logs = sysOperationLogMapper.selectOperationLogs(
                normalizedUsername, normalizedOperationType, start, endExclusive,
                offset, pageSize);
        if (logs == null || logs.isEmpty()) {
            logs = Collections.emptyList();
        }
        List<OperationLogResponse> records = new ArrayList<OperationLogResponse>(logs.size());
        for (SysOperationLog log : logs) {
            records.add(OperationLogResponse.from(log));
        }
        return new OperationLogPageResponse(records, total, page, pageSize);
    }

    private String normalizeUsername(String username) {
        if (username == null) {
            return null;
        }
        String trimmed = username.trim();
        if (trimmed.length() > MAX_USERNAME_LENGTH) {
            throw OperationLogBusinessException.invalidRequest("用户名关键字长度不能超过50");
        }
        return trimmed.isEmpty() ? null : trimmed;
    }

    private String normalizeOperationType(String operationType) {
        if (operationType == null) {
            return null;
        }
        String trimmed = operationType.trim();
        if (trimmed.length() > MAX_OPERATION_TYPE_LENGTH) {
            throw OperationLogBusinessException.invalidRequest("操作类型长度不能超过50");
        }
        return trimmed.isEmpty() ? null : trimmed;
    }

    private LocalDate parseDate(String value, String label) {
        if (value == null || value.trim().isEmpty()) {
            return null;
        }
        try {
            return LocalDate.parse(value.trim(), DateTimeFormatter.ISO_LOCAL_DATE);
        } catch (DateTimeParseException ex) {
            throw OperationLogBusinessException.invalidRequest(
                    label + "格式必须为 yyyy-MM-dd");
        }
    }
}
