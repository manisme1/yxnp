package com.yxnp.dto;

/**
 * 当前登录用户修改密码的请求 DTO。
 * 只承载旧密码、新密码及确认密码；目标用户只能来自当前登录会话。
 */
public class ChangePasswordRequest {

    /** 当前密码。 */
    private String oldPassword;

    /** 新密码。 */
    private String newPassword;

    /** 再次输入的新密码，必须与 newPassword 完全一致。 */
    private String confirmPassword;

    public ChangePasswordRequest() {
    }

    public ChangePasswordRequest(String oldPassword, String newPassword, String confirmPassword) {
        this.oldPassword = oldPassword;
        this.newPassword = newPassword;
        this.confirmPassword = confirmPassword;
    }

    public String getOldPassword() {
        return oldPassword;
    }

    public void setOldPassword(String oldPassword) {
        this.oldPassword = oldPassword;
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
