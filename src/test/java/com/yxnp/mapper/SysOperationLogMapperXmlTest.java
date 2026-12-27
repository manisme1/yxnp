package com.yxnp.mapper;

import static org.assertj.core.api.Assertions.assertThat;

import com.yxnp.entity.SysOperationLog;
import java.io.InputStream;
import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.stream.Collectors;
import org.apache.ibatis.builder.xml.XMLMapperBuilder;
import org.apache.ibatis.executor.keygen.Jdbc3KeyGenerator;
import org.apache.ibatis.io.Resources;
import org.apache.ibatis.mapping.MappedStatement;
import org.apache.ibatis.mapping.ParameterMapping;
import org.apache.ibatis.session.Configuration;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/**
 * 直接解析 SysOperationLogMapper.xml，不加载 Spring、不创建数据库连接。
 */
class SysOperationLogMapperXmlTest {

    private static final String NAMESPACE = "com.yxnp.mapper.SysOperationLogMapper.";

    private static Configuration configuration;

    @BeforeAll
    static void parseMapperXml() throws Exception {
        configuration = new Configuration();
        try (InputStream inputStream =
                     Resources.getResourceAsStream("mapper/SysOperationLogMapper.xml")) {
            XMLMapperBuilder builder = new XMLMapperBuilder(inputStream, configuration,
                    "mapper/SysOperationLogMapper.xml", configuration.getSqlFragments());
            builder.parse();
        }
    }

    @Test
    void insertUsesGeneratedIdAndAllLogColumns() {
        MappedStatement insert = configuration
                .getMappedStatement(NAMESPACE + "insertOperationLog");
        SysOperationLog log = new SysOperationLog();
        log.setUserId(3L);
        log.setUsername("farmer01");
        log.setRole(1);
        log.setOperationType("SUPPLY_CREATE");
        log.setDescription("发布供应信息");
        log.setRequestMethod("POST");
        log.setRequestPath("/api/farmer/supplies");
        log.setIp("127.0.0.1");
        log.setCreateTime(LocalDateTime.of(2026, 12, 27, 14, 0));

        assertThat(insert.getKeyGenerator()).isInstanceOf(Jdbc3KeyGenerator.class);
        assertThat(insert.getKeyProperties()).containsExactly("id");
        assertThat(insert.getParameterMap().getType()).isEqualTo(SysOperationLog.class);

        String sql = normalize(insert.getBoundSql(log).getSql());
        assertThat(sql).isEqualTo("insert into sys_operation_log "
                + "(user_id, username, role, operation_type, description, request_method, "
                + "request_path, ip, create_time) values (?, ?, ?, ?, ?, ?, ?, ?, ?)");
        assertThat(sql).doesNotContain("${").doesNotContain("password")
                .doesNotContain("cookie").doesNotContain("token");
        List<String> properties = insert.getBoundSql(log).getParameterMappings().stream()
                .map(ParameterMapping::getProperty).collect(Collectors.toList());
        assertThat(properties).containsExactly("userId", "username", "role", "operationType",
                "description", "requestMethod", "requestPath", "ip", "createTime");
    }

    @Test
    void countAndSelectBindAllFiltersWithoutStringSubstitution() {
        LocalDateTime start = LocalDateTime.of(2026, 12, 1, 0, 0);
        LocalDateTime endExclusive = LocalDateTime.of(2026, 12, 28, 0, 0);
        Map<String, Object> parameters = new HashMap<>();
        parameters.put("username", "farmer");
        parameters.put("operationType", "SUPPLY_CREATE");
        parameters.put("startTime", start);
        parameters.put("endTimeExclusive", endExclusive);
        parameters.put("offset", 20L);
        parameters.put("pageSize", 10);

        MappedStatement count = configuration
                .getMappedStatement(NAMESPACE + "countOperationLogs");
        String countSql = normalize(count.getBoundSql(parameters).getSql());
        assertThat(countSql).contains("select count(*) from sys_operation_log",
                "username like concat('%', ?, '%')", "operation_type = ?",
                "create_time >= ?", "create_time < ?");
        assertThat(countSql).doesNotContain("${", "limit");
        assertThat(count.getBoundSql(parameters).getParameterMappings().stream()
                .map(ParameterMapping::getProperty).collect(Collectors.toList()))
                .containsExactly("username", "operationType", "startTime", "endTimeExclusive");

        MappedStatement select = configuration
                .getMappedStatement(NAMESPACE + "selectOperationLogs");
        String selectSql = normalize(select.getBoundSql(parameters).getSql());
        assertThat(selectSql).contains("select id, user_id, username, role, operation_type, description, "
                        + "request_method, request_path, ip, create_time from sys_operation_log",
                "where username like concat('%', ?, '%')", "operation_type = ?",
                "create_time >= ?", "create_time < ?",
                "order by create_time desc, id desc", "limit ?, ?");
        assertThat(selectSql).doesNotContain("${");
        assertThat(select.getBoundSql(parameters).getParameterMappings().stream()
                .map(ParameterMapping::getProperty).collect(Collectors.toList()))
                .containsExactly("username", "operationType", "startTime", "endTimeExclusive",
                        "offset", "pageSize");
    }

    @Test
    void optionalFiltersAreOmittedWhenNoConditionIsProvided() {
        Map<String, Object> parameters = new HashMap<>();
        parameters.put("offset", 0L);
        parameters.put("pageSize", 10);

        MappedStatement count = configuration
                .getMappedStatement(NAMESPACE + "countOperationLogs");
        assertThat(normalize(count.getBoundSql(parameters).getSql()))
                .isEqualTo("select count(*) from sys_operation_log");

        MappedStatement select = configuration
                .getMappedStatement(NAMESPACE + "selectOperationLogs");
        String selected = normalize(select.getBoundSql(parameters).getSql());
        assertThat(selected).doesNotContain("where");
        assertThat(selected).endsWith("order by create_time desc, id desc limit ?, ?");
        assertThat(select.getBoundSql(parameters).getParameterMappings().stream()
                .map(ParameterMapping::getProperty).collect(Collectors.toList()))
                .containsExactly("offset", "pageSize");
    }

    private static String normalize(String sql) {
        return sql.toLowerCase(Locale.ROOT).replaceAll("\\s+", " ").trim();
    }
}
