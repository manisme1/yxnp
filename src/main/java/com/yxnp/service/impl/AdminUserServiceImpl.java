package com.yxnp.service.impl;

import com.yxnp.dto.AdminUserPageResponse;
import com.yxnp.dto.AdminUserResponse;
import com.yxnp.dto.UpdateUserStatusRequest;
import com.yxnp.entity.SysUser;
import com.yxnp.exception.AdminUserBusinessException;
import com.yxnp.mapper.SysUserMapper;
import com.yxnp.service.AdminUserService;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 管理员用户管理服务实现。
 * 复用现有 Session 认证、SysUserMapper 和数据库字段，不修改表结构。
 */
@Service
public class AdminUserServiceImpl implements AdminUserService {

    private static final int ROLE_FARMER = 1;

    private static final int ROLE_BUYER = 2;

    private static final int ROLE_ADMIN = 3;

    private static final int STATUS_DISABLED = 0;

    private static final int STATUS_ENABLED = 1;

    private static final int MAX_PAGE_SIZE = 50;

    private static final int MAX_USERNAME_LENGTH = 50;

    private final SysUserMapper sysUserMapper;

    public AdminUserServiceImpl(SysUserMapper sysUserMapper) {
        this.sysUserMapper = sysUserMapper;
    }

    @Override
    public AdminUserPageResponse getAdminUsers(Long currentAdminId, int page, int pageSize,
                                               String username, Integer role, Integer status) {
        requireActiveAdmin(currentAdminId);
        if (page < 1) {
            throw AdminUserBusinessException.invalidRequest("页码必须大于等于1");
        }
        if (pageSize < 1 || pageSize > MAX_PAGE_SIZE) {
            throw AdminUserBusinessException.invalidRequest("每页条数必须在1到50之间");
        }
        if (role != null && role.intValue() != ROLE_FARMER
                && role.intValue() != ROLE_BUYER && role.intValue() != ROLE_ADMIN) {
            throw AdminUserBusinessException.invalidRequest("用户角色只能是1、2或3");
        }
        if (status != null && status.intValue() != STATUS_DISABLED
                && status.intValue() != STATUS_ENABLED) {
            throw AdminUserBusinessException.invalidRequest("用户状态只能是0或1");
        }
        String normalizedUsername = normalizeUsername(username);

        long total = sysUserMapper.countAdminUsers(normalizedUsername, role, status);
        long offset = ((long) page - 1L) * (long) pageSize;
        if (total <= 0L || offset >= total) {
            return new AdminUserPageResponse(
                    Collections.<AdminUserResponse>emptyList(), total, page, pageSize);
        }

        List<SysUser> users = sysUserMapper.selectAdminUsers(
                normalizedUsername, role, status, offset, pageSize);
        List<AdminUserResponse> records = new ArrayList<AdminUserResponse>(users.size());
        for (SysUser user : users) {
            records.add(AdminUserResponse.from(user));
        }
        return new AdminUserPageResponse(records, total, page, pageSize);
    }

    @Override
    public AdminUserResponse getUserDetail(Long currentAdminId, Long userId) {
        requireActiveAdmin(currentAdminId);
        validateUserId(userId);
        SysUser user = sysUserMapper.selectCurrentUserById(userId);
        if (user == null) {
            throw AdminUserBusinessException.userNotFound();
        }
        return AdminUserResponse.from(user);
    }

    @Override
    @Transactional
    public AdminUserResponse updateUserStatus(Long currentAdminId, Long userId,
                                              UpdateUserStatusRequest request) {
        requireActiveAdmin(currentAdminId);
        validateUserId(userId);
        if (request == null || request.getStatus() == null
                || (request.getStatus().intValue() != STATUS_DISABLED
                && request.getStatus().intValue() != STATUS_ENABLED)) {
            throw AdminUserBusinessException.invalidRequest("用户状态只能是0或1");
        }
        if (currentAdminId.equals(userId)) {
            throw AdminUserBusinessException.cannotDisableSelf();
        }

        SysUser target = sysUserMapper.selectCurrentUserById(userId);
        if (target == null) {
            throw AdminUserBusinessException.userNotFound();
        }
        if (!Integer.valueOf(ROLE_FARMER).equals(target.getRole())
                && !Integer.valueOf(ROLE_BUYER).equals(target.getRole())) {
            throw AdminUserBusinessException.cannotManageAdmin();
        }

        sysUserMapper.updateRegularUserStatus(userId, request.getStatus());
        SysUser latest = sysUserMapper.selectCurrentUserById(userId);
        if (latest == null) {
            throw AdminUserBusinessException.userNotFound();
        }
        if (!request.getStatus().equals(latest.getStatus())) {
            throw new IllegalStateException("用户状态更新失败");
        }
        return AdminUserResponse.from(latest);
    }

    private SysUser requireActiveAdmin(Long currentAdminId) {
        if (currentAdminId == null) {
            throw AdminUserBusinessException.unauthorized();
        }
        SysUser admin = sysUserMapper.selectCurrentUserById(currentAdminId);
        if (admin == null) {
            throw AdminUserBusinessException.unauthorized();
        }
        if (!Integer.valueOf(STATUS_ENABLED).equals(admin.getStatus())) {
            throw AdminUserBusinessException.accountDisabled();
        }
        if (!Integer.valueOf(ROLE_ADMIN).equals(admin.getRole())) {
            throw AdminUserBusinessException.forbiddenRole();
        }
        return admin;
    }

    private String normalizeUsername(String username) {
        if (username == null) {
            return null;
        }
        String trimmed = username.trim();
        if (trimmed.length() > MAX_USERNAME_LENGTH) {
            throw AdminUserBusinessException.invalidRequest("用户名关键字长度不能超过50");
        }
        return trimmed.isEmpty() ? null : trimmed;
    }

    private void validateUserId(Long userId) {
        if (userId == null || userId.longValue() <= 0L) {
            throw AdminUserBusinessException.invalidRequest("用户ID必须大于0");
        }
    }
}
