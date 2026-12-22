package com.yxnp.mapper;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.InputStream;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.stream.Collectors;
import com.yxnp.entity.SysUser;
import org.apache.ibatis.builder.xml.XMLMapperBuilder;
import org.apache.ibatis.executor.keygen.Jdbc3KeyGenerator;
import org.apache.ibatis.io.Resources;
import org.apache.ibatis.mapping.MappedStatement;
import org.apache.ibatis.mapping.ParameterMapping;
import org.apache.ibatis.mapping.ResultMapping;
import org.apache.ibatis.session.Configuration;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/**
 * 直接使用 MyBatis 解析 Mapper XML，不加载 Spring、不创建数据库连接。
 */
class SysUserMapperXmlTest {

    private static final String NAMESPACE = "com.yxnp.mapper.SysUserMapper.";

    private static Configuration configuration;

    @BeforeAll
    static void parseMapperXml() throws Exception {
        configuration = new Configuration();
        try (InputStream inputStream = Resources.getResourceAsStream("mapper/SysUserMapper.xml")) {
            XMLMapperBuilder builder = new XMLMapperBuilder(
                    inputStream,
                    configuration,
                    "mapper/SysUserMapper.xml",
                    configuration.getSqlFragments());
            builder.parse();
        }
    }

    @Test
    void mybatisParsesAllMapperStatements() {
        assertThat(configuration.hasStatement(NAMESPACE + "selectByUsernameForLogin")).isTrue();
        assertThat(configuration.hasStatement(NAMESPACE + "selectCurrentUserById")).isTrue();
        assertThat(configuration.hasStatement(NAMESPACE + "insertSysUser")).isTrue();
    }

    @Test
    void loginQueryReadsPasswordAndBindsUsername() {
        String sql = boundSql("selectByUsernameForLogin",
                Collections.<String, Object>singletonMap("username", "buyer01"));

        assertThat(sql).contains("password");
        assertThat(sql).contains("FROM sys_user");
        assertThat(sql).contains("WHERE username = ?");
        assertThat(sql).doesNotContain("${");
    }

    @Test
    void currentUserQueryDoesNotReadPasswordAndUsesSafeBindings() {
        String sql = boundSql("selectCurrentUserById",
                Collections.<String, Object>singletonMap("id", 4L));

        assertThat(sql.toLowerCase(Locale.ROOT)).doesNotContain("password");
        assertThat(sql).contains("FROM sys_user");
        assertThat(sql).contains("WHERE id = ?");
        assertThat(sql).contains("username").contains("real_name").contains("role").contains("status");
        assertThat(sql).doesNotContain("SELECT *").doesNotContain("${");

        List<ResultMapping> currentMappings = configuration
                .getResultMap(NAMESPACE + "currentUserResultMap")
                .getResultMappings();
        assertThat(currentMappings).extracting(ResultMapping::getProperty).doesNotContain("password");

        List<ResultMapping> loginMappings = configuration
                .getResultMap(NAMESPACE + "loginUserResultMap")
                .getResultMappings();
        assertThat(loginMappings).extracting(ResultMapping::getProperty).contains("password");
    }

    @Test
    void insertSqlExplicitlyListsRegistrationFieldsAndUsesGeneratedKeys() {
        MappedStatement insert = configuration.getMappedStatement(NAMESPACE + "insertSysUser");
        assertThat(insert.getKeyGenerator()).isInstanceOf(Jdbc3KeyGenerator.class);
        assertThat(insert.getKeyProperties()).containsExactly("id");
        assertThat(insert.getParameterMap().getType()).isEqualTo(SysUser.class);

        String sql = insert.getBoundSql(new SysUser()).getSql()
                .toLowerCase(Locale.ROOT).replaceAll("\\s+", " ");
        assertThat(sql).contains("insert into sys_user");
        assertThat(sql).contains(
                "(username, password, real_name, role, phone, email, status)");
        assertThat(sql).contains("values (?, ?, ?, ?, ?, ?, ?)");
        assertThat(sql).doesNotContain("${");
        assertThat(sql).doesNotContain("avatar")
                .doesNotContain("create_time")
                .doesNotContain("update_time");

        List<String> properties = insert.getBoundSql(new SysUser()).getParameterMappings()
                .stream().map(ParameterMapping::getProperty).collect(Collectors.toList());
        assertThat(properties).containsExactly(
                "username", "password", "realName", "role", "phone", "email", "status");
    }

    private static String boundSql(String statementId, java.util.Map<String, Object> parameterObject) {
        MappedStatement statement = configuration.getMappedStatement(NAMESPACE + statementId);
        return statement.getBoundSql(parameterObject).getSql();
    }
}
