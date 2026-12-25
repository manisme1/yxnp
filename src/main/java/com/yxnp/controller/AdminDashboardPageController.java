package com.yxnp.controller;

import com.yxnp.security.RequireRole;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;

/**
 * 管理员工作台页面入口。页面本身和页面内调用的接口均由拦截器校验管理员角色。
 */
@Controller
public class AdminDashboardPageController {

    @GetMapping("/admin")
    @RequireRole(3)
    public String adminDashboardPage() {
        return "admin/dashboard";
    }
}
