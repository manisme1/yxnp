package com.yxnp.controller;

import com.yxnp.security.RequireRole;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;

/**
 * 管理员供应审核页面入口，页面通过现有管理员供应接口查询待审核记录。
 */
@Controller
public class AdminSupplyPageController {

    @GetMapping("/admin/supplies")
    @RequireRole(3)
    public String adminSupplyPage() {
        return "admin/supplies";
    }
}
