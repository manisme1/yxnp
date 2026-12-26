package com.yxnp.common;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

/**
 * 公共手机号校验规则测试。
 */
class MobilePhoneValidatorTest {

    @Test
    void acceptsEmptyOptionalPhone() {
        assertThat(MobilePhoneValidator.isValid(null)).isTrue();
        assertThat(MobilePhoneValidator.isValid("")).isTrue();
        assertThat(MobilePhoneValidator.isValid("   ")).isTrue();
    }

    @Test
    void acceptsMainlandMobilePhoneFormatsAndTrimsWhitespace() {
        String[] validPhones = new String[]{
                "13800000000", "13912345678", "15012345678", "17612345678",
                "18812345678", "19912345678", " 13800000000 "
        };
        for (String phone : validPhones) {
            assertThat(MobilePhoneValidator.isValid(phone))
                    .as("valid phone: %s", phone)
                    .isTrue();
        }
    }

    @Test
    void rejectsInvalidMobilePhoneFormats() {
        String[] invalidPhones = new String[]{
                "1380000000",
                "138000000000",
                "12800000000",
                "23800000000",
                "1380000000a",
                "138 0000 0000",
                "+8613800000000",
                "13800000000.0",
                "１３８００００００００"
        };
        for (String phone : invalidPhones) {
            assertThat(MobilePhoneValidator.isValid(phone))
                    .as("invalid phone: %s", phone)
                    .isFalse();
        }
    }
}
