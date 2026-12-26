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
                "farmer/order-detail", "farmer/demands", "farmer/demand-detail",
                "farmer/messages", "farmer/profile"
        };
        for (String template : templates) {
            String html = render(template);
            assertThat(html).as(template).isNotBlank()
                    .contains("粤乡农品", "农户后台", "工作台", "供应管理", "订单管理",
                            "采购需求", "咨询消息", "个人中心", "返回首页", "/farmer/supplies",
                            "/farmer/orders", "/farmer/messages", "/farmer/profile",
                            "/farmer/demands",
                            "class=\"portal-layout\"", "class=\"portal-sidebar\"",
                            "class=\"portal-topbar\"", "data-auth-area",
                            "data-current-user", "data-logout",
                            "class=\"portal-nav-badge\"", "data-unread-badge",
                            "/css/app.css", "/css/buyer.css", "/css/farmer.css",
                            "/css/portal-layout.css", "class=\"buyer-shell portal-content\"");
            assertThat(html).as(template).doesNotContain("${", "th:", "~{/fragments/");
        }
    }

    @Test
    void routeWithModelIdsRenderThemIntoDataAttributes() {
        assertThat(render("farmer/supply-form"))
                .contains("data-supply-id=\"15\"", "修改供应信息", "供应基本信息");
        assertThat(render("farmer/order-detail"))
                .contains("data-order-id=\"27\"", "订单详情", "商品信息");
        assertThat(render("farmer/demand-detail"))
                .contains("data-demand-id=\"31\"", "采购需求详情", "咨询采购商");
    }

    @Test
    void homeTemplateRendersFarmerWelcomeAndBusinessOverview() {
        String html = render("farmer/home");
        assertThat(html).contains("农户", "业务概览", "portal-dashboard-page",
                "/css/portal-dashboard.css", "overview-supply-total",
                "overview-supply-pending", "overview-supply-approved",
                "overview-order-pending", "overview-order-shipping",
                "overview-unread-message", "/farmer/supplies");
    }

    @Test
    void suppliesOrdersMessagesAndProfileRenderFarmerSpecificLayoutContainers() {
        assertThat(render("farmer/supplies"))
                .contains("supply-grid farmer-supply-grid");
        assertThat(render("farmer/orders"))
                .contains("order-list farmer-order-list");
        assertThat(render("farmer/demands"))
                .contains("demand-list farmer-demand-list", "demand-filter-form",
                        "demand-category-filter");
        assertThat(render("farmer/demand-detail"))
                .contains("demand-detail-content", "demand-contact-button");
        assertThat(render("farmer/messages"))
                .contains("chat-app", "chat-conversation-list", "chat-message-list",
                        "chat-composer-form", "chat-product-picker-button",
                        "data-chat-role=\"farmer\"", "联系平台客服");
        assertThat(render("farmer/profile"))
                .contains("farmer-profile-forms", "farmer-profile-edit",
                        "farmer-profile-password");
    }

    @Test
    void supplyFormRendersCategoryStockAndImageUploadControls() {
        String html = render("farmer/supply-form");
        assertThat(html).contains("id=\"supply-category\"", "id=\"supply-stock\"",
                "id=\"supply-stock-field\"", "id=\"supply-image-url\"",
                "id=\"supply-image-file\"", "type=\"file\"",
                "accept=\".jpg,.jpeg,.png,image/jpeg,image/png\"",
                "id=\"supply-image-preview\"", "id=\"supply-image-placeholder\"",
                "id=\"supply-image-clear\"", "class=\"supply-image-preview\"",
                "单张不超过 2MB");
        assertThat(html).doesNotContain("multipart/form-data", "type=\"text\" name=\"imageUrl\"");
    }

    private String render(String template) {
        MockHttpServletRequest request = new MockHttpServletRequest(servletContext);
        request.setContextPath("");
        MockHttpServletResponse response = new MockHttpServletResponse();
        WebContext context = new WebContext(request, response, servletContext, Locale.CHINA);
        context.setVariable("supplyId", 15L);
        context.setVariable("orderId", 27L);
        context.setVariable("demandId", 31L);
        return engine.process(template, context);
    }
}
