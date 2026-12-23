package com.yxnp.security;

import com.yxnp.entity.SysUser;
import java.util.Objects;

/**
 * 服务端可信的登录用户身份。
 * 字段不可变，只能由服务端从数据库查询结果构造；不包含密码或密码哈希。
 */
public final class LoginUser {

    private final Long userId;

    private final String username;

    private final String realName;

    private final Integer role;

    private final Integer status;

    private final String phone;

    private final String email;

    public LoginUser(Long userId, String username, String realName, Integer role, Integer status) {
        this(userId, username, realName, role, status, null, null);
    }

    public LoginUser(Long userId, String username, String realName, Integer role, Integer status,
                     String phone, String email) {
        this.userId = userId;
        this.username = username;
        this.realName = realName;
        this.role = role;
        this.status = status;
        this.phone = phone;
        this.email = email;
    }

    /**
     * 从数据库用户记录构造服务端登录身份。
     * 只复制非敏感身份字段，明确不读取密码哈希。
     *
     * @param user 数据库查询得到的 SysUser
     * @return 不包含密码的 LoginUser
     */
    public static LoginUser fromSysUser(SysUser user) {
        Objects.requireNonNull(user, "user must not be null");
        return new LoginUser(
                user.getId(),
                user.getUsername(),
                user.getRealName(),
                user.getRole(),
                user.getStatus(),
                user.getPhone(),
                user.getEmail());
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

    public Integer getStatus() {
        return status;
    }

    public String getPhone() {
        return phone;
    }

    public String getEmail() {
        return email;
    }

    /**
     * 返回角色名称，仅用于展示。
     *
     * @return 角色名称；未知角色返回“未知角色”
     */
    public String getRoleName() {
        if (role == null) {
            return "未知角色";
        }
        switch (role.intValue()) {
            case 1:
                return "农户";
            case 2:
                return "采购商";
            case 3:
                return "管理员";
            default:
                return "未知角色";
        }
    }
}
