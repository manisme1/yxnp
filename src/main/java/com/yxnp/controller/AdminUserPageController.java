package com.yxnp.controller;

import com.yxnp.security.RequireRole;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;

/**
 * 管理员用户管理页面入口，页面本身和页面内调用的接口均由拦截器校验管理员角色。
 */
@Controller
public class AdminUserPageController {

    @GetMapping("/admin/users")
    @RequireRole(3)
    public String adminUsersPage() {
        return "admin/users";
    }
}
