package com.yxnp.controller;

import com.yxnp.security.RequireRole;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;

/**
 * 管理员业务统计页面入口，页面和页面内调用的统计接口均由拦截器校验管理员角色。
 */
@Controller
public class AdminStatisticsPageController {

    @GetMapping("/admin/statistics")
    @RequireRole(3)
    public String adminStatisticsPage() {
        return "admin/statistics";
    }
}
