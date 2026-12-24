package com.yxnp.controller;

import com.yxnp.security.RequireRole;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;

/**
 * 管理员分类管理页面入口，页面通过现有分类接口读写数据。
 */
@Controller
public class AdminCategoryPageController {

    @GetMapping("/admin/categories")
    @RequireRole(3)
    public String adminCategoryPage() {
        return "admin/categories";
    }
}
