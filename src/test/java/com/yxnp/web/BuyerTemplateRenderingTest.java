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
 * 使用真实 Spring Thymeleaf 引擎检查采购商模板及公共 Fragment 可以正常渲染。
 * 不启动 Spring Boot，不连接数据库。
 */
class BuyerTemplateRenderingTest {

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
    void allBuyerTemplatesRenderWithSharedNavigationAndNoUnresolvedExpressions() {
        String[] templates = {
                "buyer/home", "buyer/supplies", "buyer/supply-detail", "buyer/cart",
                "buyer/orders", "buyer/order-detail", "buyer/messages",
                "buyer/demands", "buyer/profile"
        };
        for (String template : templates) {
            String html = render(template);
            assertThat(html).as(template).isNotBlank()
                    .contains("粤乡农品", "采购商后台", "工作台", "商品浏览", "购物车",
                            "订单管理", "采购需求", "咨询消息", "个人中心", "返回首页",
                            "/buyer/supplies", "/buyer/orders", "/buyer/messages",
                            "/buyer/profile", "class=\"portal-layout buyer-portal\"",
                            "class=\"portal-sidebar buyer-sidebar\"",
                            "class=\"portal-topbar buyer-topbar\"", "data-auth-area",
                            "data-current-user", "data-logout", "/css/app.css",
                            "/css/buyer.css", "/css/portal-layout.css",
                            "/css/buyer-layout.css", "class=\"buyer-shell portal-content\"");
            assertThat(html).as(template).doesNotContain("${", "th:", "~{/fragments/");
        }
    }

    @Test
    void detailTemplatesRenderTheirModelIdsIntoDataAttributes() {
        assertThat(render("buyer/supplies"))
                .contains("id=\"supply-list\"", "class=\"supply-grid buyer-supply-grid\"");
        assertThat(render("buyer/messages"))
                .contains("chat-app", "chat-conversation-list", "chat-message-list",
                        "chat-composer-form", "chat-product-picker-button",
                        "data-chat-role=\"buyer\"", "联系平台客服");
        assertThat(render("buyer/supply-detail"))
                .contains("data-supply-id=\"15\"", "加入购物车", "向农户咨询",
                        "id=\"supply-detail-image\"", "class=\"supply-detail-image\"");
        assertThat(render("buyer/order-detail"))
                .contains("data-order-id=\"27\"", "订单详情",
                        "id=\"order-detail-pay-button\"", ">支付</button>");
    }

    @Test
    void homeTemplateRendersBuyerWelcomeAndAllBusinessLinks() {
        String html = render("buyer/home");
        assertThat(html).contains("采购商工作台", "buyer-portal-dashboard",
                "/buyer/supplies", "/buyer/cart", "/buyer/orders", "/buyer/demands",
                "/buyer/messages", "/buyer/profile", "/js/buyer-dashboard.js",
                "buyer-overview-supply-total", "buyer-overview-cart-items",
                "buyer-overview-order-total", "buyer-overview-demand-total",
                "buyer-overview-demand-pending", "buyer-overview-message-total");
    }

    @Test
    void loginTemplateAndCommonHeaderStillRenderAfterBuyerNavWasAdded() {
        String html = render("auth/login");
        assertThat(html).contains("id=\"login-form\"", "粤乡农品");
        assertThat(render("index")).contains("粤乡农品", "/login", "/register");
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
