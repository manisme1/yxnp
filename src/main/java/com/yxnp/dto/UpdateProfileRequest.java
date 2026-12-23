package com.yxnp.dto;

/**
 * 当前用户修改个人资料的请求 DTO。
 * 只承载允许修改的 realName、phone、email；严格 PUT 下可选字段缺省即清空。
 */
public class UpdateProfileRequest {

    /** 真实姓名，必填。 */
    private String realName;

    /** 联系电话，可选；未传、null、空字符串或纯空白均清空。 */
    private String phone;

    /** 电子邮箱，可选；未传、null、空字符串或纯空白均清空。 */
    private String email;

    public UpdateProfileRequest() {
    }

    public UpdateProfileRequest(String realName, String phone, String email) {
        this.realName = realName;
        this.phone = phone;
        this.email = email;
    }

    public String getRealName() {
        return realName;
    }

    public void setRealName(String realName) {
        this.realName = realName;
    }

    public String getPhone() {
        return phone;
    }

    public void setPhone(String phone) {
        this.phone = phone;
    }

    public String getEmail() {
        return email;
    }

    public void setEmail(String email) {
        this.email = email;
    }
}
