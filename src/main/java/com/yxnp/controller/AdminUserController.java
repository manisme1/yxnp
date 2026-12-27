package com.yxnp.controller;

import com.yxnp.common.ApiResponse;
import com.yxnp.dto.AdminUserPageResponse;
import com.yxnp.dto.AdminUserResponse;
import com.yxnp.dto.UpdateUserStatusRequest;
import com.yxnp.log.OperationLog;
import com.yxnp.security.AuthSessionConstants;
import com.yxnp.security.LoginUser;
import com.yxnp.security.RequireRole;
import com.yxnp.service.AdminUserService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestAttribute;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 管理员用户管理接口，仅管理员 Role=3 可访问。
 */
@RestController
@RequestMapping("/api/admin/users")
public class AdminUserController {

    private final AdminUserService adminUserService;

    public AdminUserController(AdminUserService adminUserService) {
        this.adminUserService = adminUserService;
    }

    @GetMapping
    @RequireRole(3)
    public ResponseEntity<ApiResponse<AdminUserPageResponse>> getAdminUsers(
            @RequestAttribute(AuthSessionConstants.LOGIN_USER_ATTRIBUTE) LoginUser loginUser,
            @RequestParam(required = false) String username,
            @RequestParam(required = false) Integer role,
            @RequestParam(required = false) Integer status,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "10") int pageSize) {
        AdminUserPageResponse result = adminUserService.getAdminUsers(
                loginUser.getUserId(), page, pageSize, username, role, status);
        return ResponseEntity.ok(ApiResponse.ok("管理员用户列表查询成功", result));
    }

    @GetMapping("/{userId}")
    @RequireRole(3)
    public ResponseEntity<ApiResponse<AdminUserResponse>> getUserDetail(
            @RequestAttribute(AuthSessionConstants.LOGIN_USER_ATTRIBUTE) LoginUser loginUser,
            @PathVariable Long userId) {
        AdminUserResponse result = adminUserService.getUserDetail(
                loginUser.getUserId(), userId);
        return ResponseEntity.ok(ApiResponse.ok("管理员用户详情查询成功", result));
    }

    @PatchMapping("/{userId}/status")
    @OperationLog(operationType = "USER_STATUS_CHANGE", description = "修改用户状态")
    @RequireRole(3)
    public ResponseEntity<ApiResponse<AdminUserResponse>> updateUserStatus(
            @RequestAttribute(AuthSessionConstants.LOGIN_USER_ATTRIBUTE) LoginUser loginUser,
            @PathVariable Long userId,
            @RequestBody UpdateUserStatusRequest request) {
        AdminUserResponse result = adminUserService.updateUserStatus(
                loginUser.getUserId(), userId, request);
        return ResponseEntity.ok(ApiResponse.ok("用户状态更新成功", result));
    }
}
