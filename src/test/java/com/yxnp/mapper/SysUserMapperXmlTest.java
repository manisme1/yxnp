package com.yxnp.mapper;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.InputStream;
import java.util.HashMap;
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
import org.apache.ibatis.type.JdbcType;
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
        assertThat(configuration.hasStatement(NAMESPACE + "updateProfileById")).isTrue();
        assertThat(configuration.hasStatement(NAMESPACE + "selectPasswordHashById")).isTrue();
        assertThat(configuration.hasStatement(NAMESPACE + "updatePasswordById")).isTrue();
        assertThat(configuration.hasStatement(NAMESPACE + "countAdminUsers")).isTrue();
        assertThat(configuration.hasStatement(NAMESPACE + "selectAdminUsers")).isTrue();
        assertThat(configuration.hasStatement(NAMESPACE + "updateRegularUserStatus")).isTrue();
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

    @Test
    void updateProfileSqlOnlyUpdatesThreeAllowedFieldsAndUsesIdCondition() {
        MappedStatement update = configuration.getMappedStatement(NAMESPACE + "updateProfileById");
        HashMap<String, Object> params = new HashMap<String, Object>();
        params.put("id", 4L);
        params.put("realName", "张三");
        params.put("phone", null);
        params.put("email", null);

        String sql = update.getBoundSql(params).getSql()
                .toLowerCase(Locale.ROOT).replaceAll("\\s+", " ").trim();
        assertThat(sql).isEqualTo(
                "update sys_user set real_name = ?, phone = ?, email = ? where id = ?");
        assertThat(sql).doesNotContain("username", "password", "role", "status", "avatar",
                "create_time", "update_time").doesNotContain("${");

        List<ParameterMapping> mappings = update.getBoundSql(params).getParameterMappings();
        assertThat(mappings).extracting(ParameterMapping::getProperty)
                .containsExactly("realName", "phone", "email", "id");
        assertThat(mappings.get(1).getJdbcType()).isEqualTo(JdbcType.VARCHAR);
        assertThat(mappings.get(2).getJdbcType()).isEqualTo(JdbcType.VARCHAR);
    }

    @Test
    void passwordHashQueryOnlyReadsPasswordAndBindsCurrentUserId() {
        MappedStatement query = configuration.getMappedStatement(
                NAMESPACE + "selectPasswordHashById");
        String sql = boundSql("selectPasswordHashById",
                Collections.<String, Object>singletonMap("id", 4L))
                .toLowerCase(Locale.ROOT).replaceAll("\\s+", " ").trim();

        assertThat(query.getResultMaps().get(0).getType()).isEqualTo(String.class);
        assertThat(sql).isEqualTo(
                "select password from sys_user where id = ? limit 1");
        assertThat(sql).doesNotContain("${").doesNotContain("username")
                .doesNotContain("real_name").doesNotContain("phone")
                .doesNotContain("email").doesNotContain("role")
                .doesNotContain("status").doesNotContain("avatar")
                .doesNotContain("create_time").doesNotContain("update_time");

        List<ParameterMapping> mappings = query.getBoundSql(
                Collections.<String, Object>singletonMap("id", 4L)).getParameterMappings();
        assertThat(mappings).extracting(ParameterMapping::getProperty)
                .containsExactly("id");
    }

    @Test
    void updatePasswordSqlOnlyUpdatesPasswordAndUsesIdCondition() {
        MappedStatement update = configuration.getMappedStatement(NAMESPACE + "updatePasswordById");
        HashMap<String, Object> params = new HashMap<String, Object>();
        params.put("id", 4L);
        params.put("password", "$2a$10$storedHashPlaceholder");

        String sql = update.getBoundSql(params).getSql()
                .toLowerCase(Locale.ROOT).replaceAll("\\s+", " ").trim();
        assertThat(sql).isEqualTo("update sys_user set password = ? where id = ?");
        assertThat(sql).doesNotContain("username", "real_name", "phone", "email", "role",
                "status", "avatar", "create_time", "update_time").doesNotContain("${");

        List<ParameterMapping> mappings = update.getBoundSql(params).getParameterMappings();
        assertThat(mappings).extracting(ParameterMapping::getProperty)
                .containsExactly("password", "id");
    }

    @Test
    void adminUserCountSqlBindsAllOptionalFiltersAndHasNoDynamicText() {
        MappedStatement count = configuration.getMappedStatement(NAMESPACE + "countAdminUsers");
        HashMap<String, Object> params = new HashMap<String, Object>();
        params.put("username", "张");
        params.put("role", 1);
        params.put("status", 1);

        String sql = count.getBoundSql(params).getSql()
                .toLowerCase(Locale.ROOT).replaceAll("\\s+", " ").trim();
        assertThat(sql).isEqualTo(
                "select count(*) from sys_user where username like concat('%', ?, '%') "
                        + "and role = ? and status = ?");
        assertThat(sql).doesNotContain("${");
        assertThat(count.getBoundSql(params).getParameterMappings())
                .extracting(ParameterMapping::getProperty)
                .containsExactly("username", "role", "status");

        String unfiltered = boundSql("countAdminUsers", new HashMap<String, Object>())
                .toLowerCase(Locale.ROOT).replaceAll("\\s+", " ").trim();
        assertThat(unfiltered).isEqualTo("select count(*) from sys_user");
    }

    @Test
    void adminUserPageSqlSelectsOnlyExplicitNonSensitiveColumnsAndLimitsWithBindings() {
        MappedStatement query = configuration.getMappedStatement(NAMESPACE + "selectAdminUsers");
        HashMap<String, Object> params = new HashMap<String, Object>();
        params.put("username", "张");
        params.put("role", 1);
        params.put("status", 1);
        params.put("offset", 10L);
        params.put("pageSize", 20);

        String sql = query.getBoundSql(params).getSql()
                .toLowerCase(Locale.ROOT).replaceAll("\\s+", " ").trim();
        assertThat(sql).startsWith("select id, username, real_name, role, phone, email, avatar, "
                + "status, create_time, update_time from sys_user");
        assertThat(sql).contains("username like concat('%', ?, '%')");
        assertThat(sql).contains("and role = ?").contains("and status = ?");
        assertThat(sql).endsWith("order by id desc limit ?, ?");
        assertThat(sql).doesNotContain("password").doesNotContain("select *").doesNotContain("${");
        assertThat(query.getBoundSql(params).getParameterMappings())
                .extracting(ParameterMapping::getProperty)
                .containsExactly("username", "role", "status", "offset", "pageSize");
        assertThat(query.getResultMaps().get(0).getResultMappings())
                .extracting(ResultMapping::getProperty)
                .doesNotContain("password");
    }

    @Test
    void updateRegularUserStatusOnlyChangesStatusAndRestrictsTargetToRegularUsers() {
        MappedStatement update = configuration.getMappedStatement(
                NAMESPACE + "updateRegularUserStatus");
        HashMap<String, Object> params = new HashMap<String, Object>();
        params.put("userId", 4L);
        params.put("status", 0);

        String sql = update.getBoundSql(params).getSql()
                .toLowerCase(Locale.ROOT).replaceAll("\\s+", " ").trim();
        assertThat(sql).isEqualTo(
                "update sys_user set status = ? where id = ? and role in (1, 2)");
        assertThat(sql).doesNotContain("password", "username", "real_name", "avatar",
                "create_time", "update_time").doesNotContain("${");
        assertThat(update.getBoundSql(params).getParameterMappings())
                .extracting(ParameterMapping::getProperty)
                .containsExactly("status", "userId");
    }

    private static String boundSql(String statementId, java.util.Map<String, Object> parameterObject) {
        MappedStatement statement = configuration.getMappedStatement(NAMESPACE + statementId);
        return statement.getBoundSql(parameterObject).getSql();
    }
}
