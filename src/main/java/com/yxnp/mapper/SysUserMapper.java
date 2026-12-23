package com.yxnp.mapper;

import com.yxnp.entity.SysUser;
import java.util.List;
import org.apache.ibatis.annotations.Param;

/**
 * 系统用户 Mapper。
 * 包含登录认证、当前用户查询以及注册所需的 SELECT/INSERT。
 */
public interface SysUserMapper {

    /**
     * 根据用户名查询登录认证所需的用户信息（包含 password 哈希）。
     *
     * @param username 登录账号
     * @return 用户信息；不存在时返回 null
     */
    SysUser selectByUsernameForLogin(@Param("username") String username);

    /**
     * 根据用户 ID 查询当前用户信息。
     * SQL 明确列出的字段不包含 password，不得读取密码哈希。
     *
     * @param id 用户 ID
     * @return 用户信息；不存在时返回 null
     */
    SysUser selectCurrentUserById(@Param("id") Long id);

    /**
     * 插入新注册用户，并把数据库生成的自增 ID 回填到 user.id。
     *
     * @param user 待插入的用户；password 必须已是 BCrypt 哈希
     * @return 受影响的行数
     */
    int insertSysUser(SysUser user);

    /**
     * 按用户 ID 更新个人资料白名单字段。
     * 仅更新 real_name、phone、email；phone/email 允许写 NULL。
     *
     * @param id 当前登录用户 ID
     * @param realName 真实姓名
     * @param phone 联系电话，可为 null
     * @param email 电子邮箱，可为 null
     * @return 受影响的行数
     */
    int updateProfileById(@Param("id") Long id,
                          @Param("realName") String realName,
                          @Param("phone") String phone,
                          @Param("email") String email);

    /**
     * 按用户 ID 查询修改密码所需的旧密码 BCrypt 哈希。
     *
     * @param id 当前登录用户 ID
     * @return 密码哈希；用户不存在时返回 null
     */
    String selectPasswordHashById(@Param("id") Long id);

    /**
     * 按用户 ID 更新密码 BCrypt 哈希；只更新 password 字段。
     *
     * @param id 当前登录用户 ID
     * @param password BCrypt 密码哈希
     * @return 受影响的行数
     */
    int updatePasswordById(@Param("id") Long id, @Param("password") String password);

    /**
     * 管理员用户列表的总记录数查询。
     * username 为已去空白后的关键字；角色和状态为空表示不筛选。
     *
     * @param username 用户名关键字，可为 null
     * @param role 角色筛选，可为 null
     * @param status 状态筛选，可为 null
     * @return 符合条件的用户总数
     */
    long countAdminUsers(@Param("username") String username,
                         @Param("role") Integer role,
                         @Param("status") Integer status);

    /**
     * 管理员用户列表分页查询，只读取非敏感字段，默认按 id 降序。
     *
     * @param username 用户名关键字，可为 null
     * @param role 角色筛选，可为 null
     * @param status 状态筛选，可为 null
     * @param offset 起始偏移量
     * @param pageSize 每页条数
     * @return 当前页用户；无记录时为空列表
     */
    List<SysUser> selectAdminUsers(@Param("username") String username,
                                   @Param("role") Integer role,
                                   @Param("status") Integer status,
                                   @Param("offset") long offset,
                                   @Param("pageSize") int pageSize);

    /**
     * 仅更新普通用户（Role 1/2）的 status 字段。
     * SQL 级排除管理员记录，不修改密码、角色或用户名。
     *
     * @param userId 目标用户 ID
     * @param status 目标状态 0 或 1
     * @return 受影响的行数
     */
    int updateRegularUserStatus(@Param("userId") Long userId,
                                @Param("status") Integer status);
}
