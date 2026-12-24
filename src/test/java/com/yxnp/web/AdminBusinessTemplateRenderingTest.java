package com.yxnp.web;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.File;
import java.util.Locale;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.mock.web.MockServletContext;
import org.thymeleaf.context.WebContext;
import org.thymeleaf.spring5.SpringTemplateEngine;
import org.thymeleaf.templatemode.TemplateMode;
import org.thymeleaf.templateresolver.FileTemplateResolver;

/**
 * 使用真实 Spring Thymeleaf 引擎检查三个管理员业务页面及公共导航。
 * 不启动 Spring Boot，不连接数据库。
 */
class AdminBusinessTemplateRenderingTest {

    private SpringTemplateEngine engine;

    private MockServletContext servletContext;

    @BeforeEach
    void setUp() {
        FileTemplateResolver resolver = new FileTemplateResolver();
        resolver.setPrefix(new File("src/main/resources/templates").getAbsolutePath()
                + File.separator);
        resolver.setSuffix(".html");
        resolver.setTemplateMode(TemplateMode.HTML);
        resolver.setCharacterEncoding("UTF-8");
        resolver.setCacheable(false);
        engine = new SpringTemplateEngine();
        engine.setTemplateResolver(resolver);
        servletContext = new MockServletContext();
    }

    @Test
    void allNewAdminTemplatesRenderWithCommonAdminNavigation() {
        String[] templates = {"admin/categories", "admin/supplies", "admin/demands"};
        for (String template : templates) {
            String html = render(template);
            assertThat(html).as(template).isNotBlank()
                    .contains("粤乡农品", "管理员工作台", "用户管理", "订单管理",
                            "业务统计", "分类管理", "供应审核", "需求审核",
                            "/admin/categories", "/admin/supplies", "/admin/demands",
                            "退出登录");
            assertThat(html).as(template).doesNotContain("${", "th:", "~{/fragments/");
        }
    }

    @Test
    void categoryPageRendersListFiltersAndFormFields() {
        String html = render("admin/categories");
        assertThat(html).contains("分类管理", "category-table-body", "category-dialog",
                "category-name", "category-sort-order", "category-description",
                "category-status-filter", "category-add-button");
    }

    @Test
    void supplyPageExplainsPendingOnlyApiAndRendersAuditControls() {
        String html = render("admin/supplies");
        assertThat(html).contains("待审核供应", "supply-table-body", "supply-detail-dialog",
                "audit-dialog", "audit-remark", "audit-submit-button",
                "当前接口提供待审核供应分页列表", "移出此列表", "显示本次审核结果");
    }

    @Test
    void demandPageRendersStatusFiltersDetailAndAuditControls() {
        String html = render("admin/demands");
        assertThat(html).contains("采购需求审核", "demand-status-filter",
                "demand-category-filter", "demand-table-body", "demand-detail-dialog",
                "demand-audit-dialog", "demand-audit-remark", "demand-audit-submit-button");
    }

    private String render(String template) {
        MockHttpServletRequest request = new MockHttpServletRequest(servletContext);
        request.setContextPath("");
        MockHttpServletResponse response = new MockHttpServletResponse();
        WebContext context = new WebContext(request, response, servletContext, Locale.CHINA);
        return engine.process(template, context);
    }
}
