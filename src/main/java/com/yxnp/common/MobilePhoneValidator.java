package com.yxnp.common;

import java.util.regex.Pattern;

/**
 * 中国大陆手机号统一校验工具。
 *
 * 手机号为选填项：null、空字符串或纯空白视为未填写；非空时必须是 11 位
 * 中国大陆手机号。
 */
public final class MobilePhoneValidator {

    /** 手机号格式错误时统一使用的提示。 */
    public static final String INVALID_MESSAGE =
            "手机号格式不正确，请输入 11 位中国大陆手机号";

    private static final Pattern MOBILE_PHONE_PATTERN =
            Pattern.compile("^1[3-9]\\d{9}$");

    private MobilePhoneValidator() {
    }

    /**
     * 校验手机号是否为空或符合中国大陆手机号格式。
     *
     * @param phone 待校验手机号，允许为 null 或空白
     * @return 未填写或格式正确时返回 true，否则返回 false
     */
    public static boolean isValid(String phone) {
        if (phone == null) {
            return true;
        }
        String normalized = phone.trim();
        return normalized.isEmpty() || MOBILE_PHONE_PATTERN.matcher(normalized).matches();
    }
}
