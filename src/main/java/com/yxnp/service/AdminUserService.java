package com.yxnp.service;

import com.yxnp.dto.AdminUserPageResponse;
import com.yxnp.dto.AdminUserResponse;
import com.yxnp.dto.UpdateUserStatusRequest;

/**
 * 管理员用户管理服务，仅提供列表、详情以及普通用户的启用/禁用。
 */
public interface AdminUserService {

    /**
     * 分页查询用户，可按用户名关键字、角色、状态筛选，默认按用户 ID 降序。
     *
     * @param currentAdminId 当前登录管理员 ID，只能来自服务端 Session
     * @param page 页码，从 1 开始
     * @param pageSize 每页数量，1 到 50
     * @param username 用户名关键字，可为空
     * @param role 角色筛选，可为空
     * @param status 状态筛选，可为空
     * @return 用户分页结果
     */
    AdminUserPageResponse getAdminUsers(Long currentAdminId, int page, int pageSize,
                                       String username, Integer role, Integer status);

    /**
     * 查询任意存在用户的非敏感详情，管理员可查看农户、采购商和管理员。
     *
     * @param currentAdminId 当前登录管理员 ID
     * @param userId 目标用户 ID
     * @return 用户详情
     */
    AdminUserResponse getUserDetail(Long currentAdminId, Long userId);

    /**
     * 管理员启用或禁用普通用户。不能修改自己的状态，也不能管理其他管理员。
     *
     * @param currentAdminId 当前登录管理员 ID
     * @param userId 目标用户 ID
     * @param request 只包含目标状态 0 或 1 的请求体
     * @return 更新后重新查询得到的用户详情
     */
    AdminUserResponse updateUserStatus(Long currentAdminId, Long userId,
                                      UpdateUserStatusRequest request);
}
