package com.yxnp.web;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;

/**
 * 不启动浏览器，检查注册和两种个人资料页面的手机号前端校验契约。
 */
class MobilePhoneFrontendContractTest {

    private static final String COMMON_JS =
            compact(resource("/static/js/common.js"));

    @Test
    void commonJsExposesSharedMainlandMobilePhoneRule() {
        assertThat(COMMON_JS)
                .contains("varMOBILE_PHONE_PATTERN=/^1[3-9]\\d{9}$/;")
                .contains("functionisValidMobilePhone(value){")
                .contains("if(value===null||value===undefined){returntrue;}")
                .contains("varphone=String(value).trim();")
                .contains("returnphone===''||MOBILE_PHONE_PATTERN.test(phone);")
                .contains("isValidMobilePhone:isValidMobilePhone,");
    }

    @Test
    void registrationValidatesPhoneBeforeSendingRequest() {
        String registerJs = compact(resource("/static/js/auth-register.js"));
        assertThat(registerJs)
                .contains("varphone=phoneInput.value.trim();")
                .contains("if(!window.Yxnp.isValidMobilePhone(phone)){")
                .contains("手机号格式不正确，请输入11位中国大陆手机号。")
                .contains("phone:phone,");
    }

    @Test
    void bothRoleProfilesValidatePhoneBeforeSaving() {
        String[] profileScripts = new String[]{
                "/static/js/farmer-profile.js", "/static/js/buyer-profile.js"
        };
        for (String script : profileScripts) {
            String source = compact(resource(script));
            assertThat(source)
                    .as(script)
                    .contains("varphone=phoneInput.value.trim();")
                    .contains("if(!api.isValidMobilePhone(phone)){")
                    .contains("手机号格式不正确，请输入11位中国大陆手机号。")
                    .contains("phone:phone||null,");
        }
    }

    @Test
    void registrationAndBothProfilesExplainTheOptionalMainlandFormat() {
        String[] pages = new String[]{
                "/templates/auth/register.html",
                "/templates/farmer/profile.html",
                "/templates/buyer/profile.html"
        };
        for (String page : pages) {
            String source = resource(page);
            assertThat(source)
                    .as(page)
                    .contains("maxlength=\"11\"", "inputmode=\"numeric\"",
                            "placeholder=\"11 位中国大陆手机号\"",
                            "选填，填写时须为 11 位中国大陆手机号。",
                            "phone-hint");
            assertThat(compact(source))
                    .as(page)
                    .contains("手机号<spanclass=\"optional\">选填</span>");
        }
    }

    @Test
    void checkoutContactPhoneKeepsItsExistingRule() {
        String cart = compact(resource("/templates/buyer/cart.html"));
        String cartJs = compact(resource("/static/js/buyer-cart.js"));
        assertThat(cart)
                .contains("id=\"checkout-contact-phone\"")
                .contains("name=\"contactPhone\"")
                .contains("maxlength=\"20\"");
        assertThat(cartJs).doesNotContain("isValidMobilePhone");
    }

    private static String compact(String source) {
        return source.replaceAll("\\s+", "");
    }

    private static String resource(String path) {
        try (InputStream input = MobilePhoneFrontendContractTest.class.getResourceAsStream(path)) {
            assertThat(input).as("classpath resource: %s", path).isNotNull();
            ByteArrayOutputStream output = new ByteArrayOutputStream();
            byte[] buffer = new byte[4096];
            int read;
            while ((read = input.read(buffer)) != -1) {
                output.write(buffer, 0, read);
            }
            return new String(output.toByteArray(), StandardCharsets.UTF_8);
        } catch (IOException error) {
            throw new IllegalStateException("读取前端测试资源失败: " + path, error);
        }
    }
}
