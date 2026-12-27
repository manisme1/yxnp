package com.yxnp.service.impl;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.yxnp.dto.OperationLogPageResponse;
import com.yxnp.entity.SysOperationLog;
import com.yxnp.mapper.SysOperationLogMapper;
import com.yxnp.service.OperationLogService;
import java.lang.reflect.Method;
import java.time.LocalDateTime;
import java.util.Collections;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.aop.framework.ProxyFactory;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.annotation.AnnotationTransactionAttributeSource;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.interceptor.TransactionAttribute;
import org.springframework.transaction.interceptor.TransactionInterceptor;
import org.springframework.transaction.support.SimpleTransactionStatus;

/**
 * 验证独立日志服务的默认时间、事务标记与异常向上传递行为。
 */
class OperationLogServiceImplTest {

    @Test
    void recordFillsMissingCreateTimeAndInsertsLog() {
        SysOperationLogMapper mapper = mock(SysOperationLogMapper.class);
        OperationLogServiceImpl service = new OperationLogServiceImpl(mapper);
        SysOperationLog log = new SysOperationLog();
        log.setOperationType("TEST_OPERATOR");
        log.setDescription("测试操作");

        service.record(log);

        assertThat(log.getCreateTime()).isNotNull();
        verify(mapper).insertOperationLog(log);
    }

    @Test
    void recordKeepsExistingCreateTime() {
        SysOperationLogMapper mapper = mock(SysOperationLogMapper.class);
        OperationLogServiceImpl service = new OperationLogServiceImpl(mapper);
        LocalDateTime time = LocalDateTime.of(2026, 12, 27, 14, 30);
        SysOperationLog log = new SysOperationLog();
        log.setCreateTime(time);

        service.record(log);

        assertThat(log.getCreateTime()).isEqualTo(time);
        verify(mapper).insertOperationLog(log);
    }

    @Test
    void recordUsesRequiresNewTransactionAndRethrowsWriteFailureForAdviceIsolation() {
        AnnotationTransactionAttributeSource source = new AnnotationTransactionAttributeSource();
        Method method = findRecordMethod();
        TransactionAttribute attribute =
                source.getTransactionAttribute(method, OperationLogServiceImpl.class);

        assertThat(attribute).isNotNull();
        assertThat(attribute.getPropagationBehavior())
                .isEqualTo(Propagation.REQUIRES_NEW.value());

        SysOperationLogMapper mapper = mock(SysOperationLogMapper.class);
        doThrow(new IllegalStateException("数据库不可用")).when(mapper).insertOperationLog(any());
        OperationLogServiceImpl service = new OperationLogServiceImpl(mapper);

        assertThatThrownBy(() -> service.record(new SysOperationLog()))
                .isInstanceOf(IllegalStateException.class)
                .hasMessage("数据库不可用");
    }

    @Test
    void proxiedSeparateBeanStartsAndCommitsRequiresNewTransaction() {
        SysOperationLogMapper mapper = mock(SysOperationLogMapper.class);
        PlatformTransactionManager transactionManager = mock(PlatformTransactionManager.class);
        SimpleTransactionStatus transactionStatus = new SimpleTransactionStatus();
        when(transactionManager.getTransaction(any(TransactionDefinition.class)))
                .thenReturn(transactionStatus);

        ProxyFactory proxyFactory = new ProxyFactory(new OperationLogServiceImpl(mapper));
        proxyFactory.addInterface(OperationLogService.class);
        proxyFactory.addAdvice(new TransactionInterceptor(transactionManager,
                new AnnotationTransactionAttributeSource()));
        OperationLogService proxy = (OperationLogService) proxyFactory.getProxy();

        proxy.record(new SysOperationLog());

        ArgumentCaptor<TransactionDefinition> definitionCaptor =
                ArgumentCaptor.forClass(TransactionDefinition.class);
        verify(transactionManager).getTransaction(definitionCaptor.capture());
        assertThat(definitionCaptor.getValue().getPropagationBehavior())
                .isEqualTo(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
        verify(transactionManager).commit(transactionStatus);
        verify(mapper).insertOperationLog(any(SysOperationLog.class));
    }

    @Test
    void getOperationLogsNormalizesFiltersUsesExclusiveEndAndMapsRecords() {
        SysOperationLogMapper mapper = mock(SysOperationLogMapper.class);
        LocalDateTime start = LocalDateTime.of(2026, 12, 1, 0, 0);
        LocalDateTime endExclusive = LocalDateTime.of(2026, 12, 28, 0, 0);
        when(mapper.countOperationLogs("farmer01", "SUPPLY_CREATE", start, endExclusive))
                .thenReturn(25L);
        SysOperationLog log = new SysOperationLog();
        log.setId(8L);
        log.setUserId(2L);
        log.setUsername("farmer01");
        log.setRole(1);
        log.setOperationType("SUPPLY_CREATE");
        log.setDescription("发布供应信息");
        log.setRequestMethod("POST");
        log.setRequestPath("/api/farmer/supplies");
        log.setIp("127.0.0.1");
        log.setCreateTime(LocalDateTime.of(2026, 12, 27, 14, 30));
        when(mapper.selectOperationLogs("farmer01", "SUPPLY_CREATE", start, endExclusive,
                10L, 10)).thenReturn(Collections.singletonList(log));

        OperationLogPageResponse result = new OperationLogServiceImpl(mapper)
                .getOperationLogs(" farmer01 ", " SUPPLY_CREATE ", "2026-12-01",
                        "2026-12-27", 2, 10);

        assertThat(result.getTotal()).isEqualTo(25L);
        assertThat(result.getPage()).isEqualTo(2);
        assertThat(result.getPageSize()).isEqualTo(10);
        assertThat(result.getTotalPages()).isEqualTo(3);
        assertThat(result.getRecords()).singleElement().satisfies(record -> {
            assertThat(record.getUserId()).isEqualTo(2L);
            assertThat(record.getUsername()).isEqualTo("farmer01");
            assertThat(record.getRoleName()).isEqualTo("农户");
            assertThat(record.getOperationType()).isEqualTo("SUPPLY_CREATE");
            assertThat(record.getRequestPath()).isEqualTo("/api/farmer/supplies");
            assertThat(record.getCreateTime())
                    .isEqualTo(LocalDateTime.of(2026, 12, 27, 14, 30));
        });
        verify(mapper).selectOperationLogs("farmer01", "SUPPLY_CREATE", start, endExclusive,
                10L, 10);
    }

    @Test
    void getOperationLogsUsesDefaultsAndDoesNotSelectWhenEmpty() {
        SysOperationLogMapper mapper = mock(SysOperationLogMapper.class);
        when(mapper.countOperationLogs(isNull(), isNull(), isNull(), isNull())).thenReturn(0L);

        OperationLogPageResponse result = new OperationLogServiceImpl(mapper)
                .getOperationLogs(" ", "", "  ", "", 1, 10);

        assertThat(result.getRecords()).isEmpty();
        assertThat(result.getTotal()).isZero();
        assertThat(result.getTotalPages()).isZero();
        assertThat(result.getPage()).isEqualTo(1);
        assertThat(result.getPageSize()).isEqualTo(10);
        verify(mapper, never()).selectOperationLogs(any(), any(), any(), any(), anyLong(),
                anyInt());
    }

    @Test
    void getOperationLogsReturnsEmptyPageWhenPageStartsPastLastRecord() {
        SysOperationLogMapper mapper = mock(SysOperationLogMapper.class);
        when(mapper.countOperationLogs(isNull(), isNull(), isNull(), isNull())).thenReturn(20L);

        OperationLogPageResponse result = new OperationLogServiceImpl(mapper)
                .getOperationLogs(null, null, null, null, 3, 10);

        assertThat(result.getRecords()).isEmpty();
        assertThat(result.getTotal()).isEqualTo(20L);
        assertThat(result.getTotalPages()).isEqualTo(2);
        assertThat(result.getPage()).isEqualTo(3);
        verify(mapper, never()).selectOperationLogs(any(), any(), any(), any(), anyLong(),
                anyInt());
    }

    @Test
    void getOperationLogsRejectsInvalidPageSizeAndDateBeforeCallingMapper() {
        SysOperationLogMapper mapper = mock(SysOperationLogMapper.class);
        OperationLogServiceImpl service = new OperationLogServiceImpl(mapper);

        assertThatThrownBy(() -> service.getOperationLogs(null, null, null, null, 0, 10))
                .isInstanceOf(RuntimeException.class)
                .hasMessage("页码必须大于等于1");
        assertThatThrownBy(() -> service.getOperationLogs(null, null, null, null, 1, 0))
                .hasMessage("每页条数必须在1到50之间");
        assertThatThrownBy(() -> service.getOperationLogs(null, null, "2026-13-01", null, 1, 10))
                .hasMessage("开始日期格式必须为 yyyy-MM-dd");
        assertThatThrownBy(() -> service.getOperationLogs(null, null, null, "2026-02-30", 1, 10))
                .hasMessage("结束日期格式必须为 yyyy-MM-dd");
        assertThatThrownBy(() -> service.getOperationLogs(null, null, "2026-12-28", "2026-12-27",
                1, 10)).hasMessage("开始日期不能晚于结束日期");
        assertThatThrownBy(() -> service.getOperationLogs(repeat('a', 51), null, null, null,
                1, 10)).hasMessage("用户名关键字长度不能超过50");
        assertThatThrownBy(() -> service.getOperationLogs(null, repeat('B', 51), null, null,
                1, 10)).hasMessage("操作类型长度不能超过50");

        verifyNoInteractions(mapper);
    }

    @Test
    void getOperationLogsAllowsPageSizeAtUpperBound() {
        SysOperationLogMapper mapper = mock(SysOperationLogMapper.class);
        when(mapper.countOperationLogs(isNull(), isNull(), isNull(), isNull())).thenReturn(0L);

        OperationLogPageResponse result = new OperationLogServiceImpl(mapper)
                .getOperationLogs("", "", "", "", 1, 50);

        assertThat(result.getPageSize()).isEqualTo(50);
        assertThat(result.getRecords()).isEmpty();
    }

    private static String repeat(char value, int times) {
        StringBuilder builder = new StringBuilder(times);
        for (int i = 0; i < times; i++) {
            builder.append(value);
        }
        return builder.toString();
    }

    private static Method findRecordMethod() {
        try {
            Method method = OperationLogServiceImpl.class.getMethod("record",
                    SysOperationLog.class);
            assertThat(method.getAnnotation(Transactional.class)).isNotNull();
            return method;
        } catch (NoSuchMethodException ex) {
            throw new AssertionError(ex);
        }
    }
}
