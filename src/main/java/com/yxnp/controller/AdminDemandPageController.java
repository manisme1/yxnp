package com.yxnp.controller;

import com.yxnp.security.RequireRole;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;

/**
 * 管理员采购需求审核页面入口，页面通过现有管理员需求接口查询和审核。
 */
@Controller
public class AdminDemandPageController {

    @GetMapping("/admin/demands")
    @RequireRole(3)
    public String adminDemandPage() {
        return "admin/demands";
    }
}
