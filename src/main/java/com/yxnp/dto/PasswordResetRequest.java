package com.yxnp.dto;

/**
 * 使用 Session 中的演示验证码重置密码的请求 DTO。
 * 不接收用户 ID，实际更新对象只能来自用户名与手机号同时匹配的用户。
 */
public class PasswordResetRequest {

    private String username;

    private String phone;

    private String verificationCode;

    private String newPassword;

    private String confirmPassword;

    public PasswordResetRequest() {
    }

    public PasswordResetRequest(String username, String phone, String verificationCode,
                                String newPassword, String confirmPassword) {
        this.username = username;
        this.phone = phone;
        this.verificationCode = verificationCode;
        this.newPassword = newPassword;
        this.confirmPassword = confirmPassword;
    }

    public String getUsername() {
        return username;
    }

    public void setUsername(String username) {
        this.username = username;
    }

    public String getPhone() {
        return phone;
    }

    public void setPhone(String phone) {
        this.phone = phone;
    }

    public String getVerificationCode() {
        return verificationCode;
    }

    public void setVerificationCode(String verificationCode) {
        this.verificationCode = verificationCode;
    }

    public String getNewPassword() {
        return newPassword;
    }

    public void setNewPassword(String newPassword) {
        this.newPassword = newPassword;
    }

    public String getConfirmPassword() {
        return confirmPassword;
    }

    public void setConfirmPassword(String confirmPassword) {
        this.confirmPassword = confirmPassword;
    }
}
