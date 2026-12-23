package com.yxnp.dto;

import com.yxnp.security.LoginUser;
import java.util.Objects;

/**
 * 对外返回的用户资料 DTO。
 * 仅包含非敏感字段，不包含密码、密码哈希或数据库内部信息。
 */
public class UserProfileResponse {

    private final Long userId;

    private final String username;

    private final String realName;

    private final Integer role;

    private final String roleName;

    private final Integer status;

    private final String phone;

    private final String email;

    public UserProfileResponse(Long userId, String username, String realName,
                               Integer role, String roleName, Integer status,
                               String phone, String email) {
        this.userId = userId;
        this.username = username;
        this.realName = realName;
        this.role = role;
        this.roleName = roleName;
        this.status = status;
        this.phone = phone;
        this.email = email;
    }

    /**
     * 从服务端可信的 LoginUser 构造对外响应 DTO。
     *
     * @param loginUser 服务端已认证的用户身份
     * @return 不含敏感信息的用户资料 DTO
     */
    public static UserProfileResponse from(LoginUser loginUser) {
        Objects.requireNonNull(loginUser, "loginUser must not be null");
        return new UserProfileResponse(
                loginUser.getUserId(),
                loginUser.getUsername(),
                loginUser.getRealName(),
                loginUser.getRole(),
                loginUser.getRoleName(),
                loginUser.getStatus(),
                loginUser.getPhone(),
                loginUser.getEmail());
    }

    public Long getUserId() {
        return userId;
    }

    public String getUsername() {
        return username;
    }

    public String getRealName() {
        return realName;
    }

    public Integer getRole() {
        return role;
    }

    public String getRoleName() {
        return roleName;
    }

    public Integer getStatus() {
        return status;
    }

    public String getPhone() {
        return phone;
    }

    public String getEmail() {
        return email;
    }
}
