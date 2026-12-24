package com.yxnp.mapper;

import static org.assertj.core.api.Assertions.assertThat;

import com.yxnp.entity.ProductCategory;
import java.io.InputStream;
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
import org.apache.ibatis.mapping.ResultMapping;
import org.apache.ibatis.session.Configuration;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/**
 * 直接解析 ProductCategoryMapper.xml，不加载 Spring、不创建数据库连接。
 */
class ProductCategoryMapperXmlTest {

    private static final String NAMESPACE = "com.yxnp.mapper.ProductCategoryMapper.";

    private static Configuration configuration;

    @BeforeAll
    static void parseMapperXml() throws Exception {
        configuration = new Configuration();
        try (InputStream inputStream =
                     Resources.getResourceAsStream("mapper/ProductCategoryMapper.xml")) {
            XMLMapperBuilder builder = new XMLMapperBuilder(inputStream, configuration,
                    "mapper/ProductCategoryMapper.xml", configuration.getSqlFragments());
            builder.parse();
        }
    }

    @Test
    void mybatisParsesAllCategoryStatementsAndResultMap() {
        assertThat(configuration.hasStatement(NAMESPACE + "selectAllCategories")).isTrue();
        assertThat(configuration.hasStatement(NAMESPACE + "selectEnabledCategories")).isTrue();
        assertThat(configuration.hasStatement(NAMESPACE + "selectCategoryById")).isTrue();
        assertThat(configuration.hasStatement(NAMESPACE + "selectCategoryByName")).isTrue();
        assertThat(configuration.hasStatement(NAMESPACE + "insertCategory")).isTrue();
        assertThat(configuration.hasStatement(NAMESPACE + "updateCategory")).isTrue();
        assertThat(configuration.hasStatement(NAMESPACE + "updateCategoryStatus")).isTrue();

        List<String> properties = configuration
                .getResultMap(NAMESPACE + "categoryResultMap")
                .getResultMappings()
                .stream()
                .map(ResultMapping::getProperty)
                .collect(Collectors.toList());
        assertThat(properties).containsExactly("id", "categoryName", "description",
                "sortOrder", "status", "createTime", "updateTime");
    }

    @Test
    void selectAllCategoriesUsesExplicitFieldsAndStableAdminOrdering() {
        String sql = normalize(boundSql("selectAllCategories", new HashMap<String, Object>()));

        assertThat(sql).isEqualTo("select id, category_name, description, sort_order, status, "
                + "create_time, update_time from product_category "
                + "order by sort_order asc, id asc");
        assertThat(sql).doesNotContain("select *").doesNotContain("${");
    }

    @Test
    void selectEnabledCategoriesFiltersEnabledStatusAndUsesStableOrdering() {
        String sql = normalize(boundSql("selectEnabledCategories", new HashMap<String, Object>()));

        assertThat(sql).isEqualTo("select id, category_name, description, sort_order, status, "
                + "create_time, update_time from product_category "
                + "where status = 1 order by sort_order asc, id asc");
        assertThat(sql).doesNotContain("select *").doesNotContain("${");
    }

    @Test
    void selectCategoryByIdUsesBoundIdAndLimitOne() {
        String sql = normalize(boundSql("selectCategoryById",
                singleParam("id", 9L)));

        assertThat(sql).contains("from product_category").contains("where id = ?")
                .contains("limit 1").doesNotContain("${");
        assertThat(parameterProperties("selectCategoryById", singleParam("id", 9L)))
                .containsExactly("id");
    }

    @Test
    void selectCategoryByNameUsesBoundNameAndLimitOne() {
        String sql = normalize(boundSql("selectCategoryByName",
                singleParam("categoryName", "水果")));

        assertThat(sql).contains("from product_category")
                .contains("where category_name = ?").contains("limit 1")
                .doesNotContain("${");
        assertThat(parameterProperties("selectCategoryByName",
                singleParam("categoryName", "水果"))).containsExactly("categoryName");
    }

    @Test
    void insertCategoryUsesGeneratedIdAndOnlyWritableFields() {
        MappedStatement insert = configuration.getMappedStatement(NAMESPACE + "insertCategory");
        ProductCategory category = new ProductCategory();
        category.setCategoryName("特色农产品");
        category.setDescription("特色分类");
        category.setSortOrder(6);
        category.setStatus(1);

        assertThat(insert.getKeyGenerator()).isInstanceOf(Jdbc3KeyGenerator.class);
        assertThat(insert.getKeyProperties()).containsExactly("id");
        assertThat(insert.getParameterMap().getType()).isEqualTo(ProductCategory.class);

        String sql = normalize(insert.getBoundSql(category).getSql());
        assertThat(sql).isEqualTo("insert into product_category "
                + "(category_name, description, sort_order, status) values (?, ?, ?, ?)");
        assertThat(sql).doesNotContain("${").doesNotContain("create_time")
                .doesNotContain("update_time");
        assertThat(parameterProperties(insert, category))
                .containsExactly("categoryName", "description", "sortOrder", "status");
    }

    @Test
    void updateCategoryUpdatesOnlyEditableFieldsByPrimaryKey() {
        ProductCategory category = new ProductCategory();
        category.setId(6L);
        category.setCategoryName("优质水果");
        category.setDescription("说明");
        category.setSortOrder(1);

        String sql = normalize(boundSql("updateCategory", category));
        assertThat(sql).isEqualTo("update product_category set category_name = ?, "
                + "description = ?, sort_order = ? where id = ?");
        assertThat(sql).doesNotContain("${").doesNotContain("status")
                .doesNotContain("create_time").doesNotContain("update_time");
        assertThat(parameterProperties("updateCategory", category))
                .containsExactly("categoryName", "description", "sortOrder", "id");
    }

    @Test
    void updateCategoryStatusUsesOnlyStatusAndPrimaryKeyBinding() {
        Map<String, Object> params = new HashMap<String, Object>();
        params.put("id", 6L);
        params.put("status", 0);

        String sql = normalize(boundSql("updateCategoryStatus", params));
        assertThat(sql).isEqualTo("update product_category set status = ? where id = ?");
        assertThat(sql).doesNotContain("${");
        assertThat(parameterProperties("updateCategoryStatus", params))
                .containsExactly("status", "id");
    }

    private static String boundSql(String statement, Object params) {
        return configuration.getMappedStatement(NAMESPACE + statement)
                .getBoundSql(params).getSql();
    }

    private static List<String> parameterProperties(String statement, Object params) {
        return parameterProperties(
                configuration.getMappedStatement(NAMESPACE + statement), params);
    }

    private static List<String> parameterProperties(MappedStatement statement, Object params) {
        List<ParameterMapping> mappings = statement.getBoundSql(params).getParameterMappings();
        return mappings.stream().map(ParameterMapping::getProperty).collect(Collectors.toList());
    }

    private static Map<String, Object> singleParam(String name, Object value) {
        Map<String, Object> params = new HashMap<String, Object>();
        params.put(name, value);
        return params;
    }

    private static String normalize(String sql) {
        return sql.toLowerCase(Locale.ROOT).replaceAll("\\s+", " ").trim();
    }
}
