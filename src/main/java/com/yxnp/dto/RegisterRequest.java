package com.yxnp.dto;

/**
 * 用户注册请求 DTO。
 * 只允许注册农户或采购商；状态、头像等字段不由客户端控制。
 * 密码字段不得写入日志、响应或异常信息。
 */
public class RegisterRequest {

    /** 登录账号。 */
    private String username;

    /** 明文密码，仅用于本次 BCrypt 编码。 */
    private String password;

    /** 真实姓名。 */
    private String realName;

    /** 注册角色：1-农户，2-采购商。 */
    private Integer role;

    /** 手机号，可选。 */
    private String phone;

    /** 电子邮箱，可选。 */
    private String email;

    public RegisterRequest() {
    }

    public RegisterRequest(String username, String password, String realName,
                           Integer role, String phone, String email) {
        this.username = username;
        this.password = password;
        this.realName = realName;
        this.role = role;
        this.phone = phone;
        this.email = email;
    }

    public String getUsername() {
        return username;
    }

    public void setUsername(String username) {
        this.username = username;
    }

    public String getPassword() {
        return password;
    }

    public void setPassword(String password) {
        this.password = password;
    }

    public String getRealName() {
        return realName;
    }

    public void setRealName(String realName) {
        this.realName = realName;
    }

    public Integer getRole() {
        return role;
    }

    public void setRole(Integer role) {
        this.role = role;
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
