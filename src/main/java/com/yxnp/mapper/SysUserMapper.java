package com.yxnp.mapper;

import com.yxnp.entity.SysUser;
import org.apache.ibatis.annotations.Param;

/**
 * 系统用户查询 Mapper。
 * 只包含登录认证和当前用户查询所需的 SELECT。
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
}
