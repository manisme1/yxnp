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
                    .contains("粤乡农品", "采购商首页", "供应浏览", "购物车",
                            "我的订单", "咨询消息", "采购需求", "个人资料",
                            "/buyer/supplies", "/buyer/profile");
            assertThat(html).as(template).doesNotContain("${", "th:", "~{/fragments/");
        }
    }

    @Test
    void detailTemplatesRenderTheirModelIdsIntoDataAttributes() {
        assertThat(render("buyer/supply-detail"))
                .contains("data-supply-id=\"15\"", "加入购物车", "向农户咨询");
        assertThat(render("buyer/order-detail"))
                .contains("data-order-id=\"27\"", "订单详情", "模拟支付");
    }

    @Test
    void homeTemplateRendersBuyerWelcomeAndAllBusinessLinks() {
        String html = render("buyer/home");
        assertThat(html).contains("采购商工作台", "/buyer/supplies", "/buyer/cart",
                "/buyer/orders", "/buyer/demands", "/buyer/messages", "/buyer/profile");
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
