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
 * 使用真实 Spring Thymeleaf 引擎检查农户模板及公共 Fragment 可以正常渲染。
 * 不启动 Spring Boot，不连接数据库。
 */
class FarmerTemplateRenderingTest {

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
    void allFarmerTemplatesRenderWithSharedNavigationAndNoUnresolvedExpressions() {
        String[] templates = {
                "farmer/home", "farmer/supplies", "farmer/supply-form", "farmer/orders",
                "farmer/order-detail", "farmer/messages", "farmer/profile"
        };
        for (String template : templates) {
            String html = render(template);
            assertThat(html).as(template).isNotBlank()
                    .contains("粤乡农品", "农户首页", "供应管理", "订单管理",
                            "咨询消息", "个人资料", "/farmer/supplies", "/farmer/orders",
                            "/farmer/messages", "/farmer/profile");
            assertThat(html).as(template).doesNotContain("${", "th:", "~{/fragments/");
        }
    }

    @Test
    void routeWithModelIdsRenderThemIntoDataAttributes() {
        assertThat(render("farmer/supply-form"))
                .contains("data-supply-id=\"15\"", "修改供应信息", "供应基本信息");
        assertThat(render("farmer/order-detail"))
                .contains("data-order-id=\"27\"", "订单详情", "商品信息");
    }

    @Test
    void homeTemplateRendersFarmerWelcomeAndBusinessOverview() {
        String html = render("farmer/home");
        assertThat(html).contains("农户", "业务概览", "overview-supply-total",
                "overview-order-pending", "overview-unread-message", "/farmer/supplies");
    }

    @Test
    void supplyFormRendersCategoryStockAndNoUploadInput() {
        String html = render("farmer/supply-form");
        assertThat(html).contains("id=\"supply-category\"", "id=\"supply-stock\"",
                "id=\"supply-stock-field\"", "id=\"supply-image-url\"");
        assertThat(html).doesNotContain("type=\"file\"", "multipart/form-data");
    }

    private String render(String template) {
        MockHttpServletRequest request = new MockHttpServletRequest(servletContext);
        request.setContextPath("");
        MockHttpServletResponse response = new MockHttpServletResponse();
        WebContext context = new WebContext(request, response, servletContext, Locale.CHINA);
        context.setVariable("supplyId", 15L);
        context.setVariable("orderId", 27L);
        return engine.process(template, context);
    }
}
