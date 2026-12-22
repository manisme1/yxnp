package com.yxnp.mapper;

import com.yxnp.entity.SysUser;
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
}
