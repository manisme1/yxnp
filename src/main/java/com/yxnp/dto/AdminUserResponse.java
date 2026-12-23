package com.yxnp.dto;

import com.yxnp.entity.SysUser;
import java.time.LocalDateTime;
import java.util.Objects;

/**
 * 管理员查看用户时使用的非敏感用户 DTO。
 * 仅包含用户基本资料与账号状态，不包含密码或密码哈希。
 */
public class AdminUserResponse {

    private final Long userId;

    private final String username;

    private final String realName;

    private final Integer role;

    private final String roleName;

    private final String phone;

    private final String email;

    private final Integer status;

    private final LocalDateTime createTime;

    private final LocalDateTime updateTime;

    public AdminUserResponse(Long userId, String username, String realName,
                             Integer role, String roleName, String phone, String email,
                             Integer status, LocalDateTime createTime, LocalDateTime updateTime) {
        this.userId = userId;
        this.username = username;
        this.realName = realName;
        this.role = role;
        this.roleName = roleName;
        this.phone = phone;
        this.email = email;
        this.status = status;
        this.createTime = createTime;
        this.updateTime = updateTime;
    }

    /**
     * 从数据库实体构造对外响应 DTO，明确不复制 password 字段。
     *
     * @param user 数据库查询得到的用户
     * @return 不含敏感字段的用户 DTO
     */
    public static AdminUserResponse from(SysUser user) {
        Objects.requireNonNull(user, "user must not be null");
        return new AdminUserResponse(
                user.getId(),
                user.getUsername(),
                user.getRealName(),
                user.getRole(),
                roleName(user.getRole()),
                user.getPhone(),
                user.getEmail(),
                user.getStatus(),
                user.getCreateTime(),
                user.getUpdateTime());
    }

    private static String roleName(Integer role) {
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

    public String getPhone() {
        return phone;
    }

    public String getEmail() {
        return email;
    }

    public Integer getStatus() {
        return status;
    }

    public LocalDateTime getCreateTime() {
        return createTime;
    }

    public LocalDateTime getUpdateTime() {
        return updateTime;
    }
}
