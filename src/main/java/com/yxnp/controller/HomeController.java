package com.yxnp.controller;

import com.yxnp.common.DatabaseHealthResult;
import com.yxnp.service.DatabaseHealthService;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;

/**
 * 系统首页控制器，仅用于验证 Thymeleaf 与基础环境状态展示。
 */
@Controller
public class HomeController {

    private final DatabaseHealthService databaseHealthService;

    /**
     * 注入数据库健康检查服务。
     *
     * @param databaseHealthService 数据库健康检查服务
     */
    public HomeController(DatabaseHealthService databaseHealthService) {
        this.databaseHealthService = databaseHealthService;
    }

    /**
     * 打开最小化系统首页，并根据真实数据库状态展示环境信息。
     *
     * @param model Spring MVC 模型
     * @return Thymeleaf 首页模板名称
     */
    @GetMapping("/")
    public String index(Model model) {
        DatabaseHealthResult databaseHealth = databaseHealthService.check();
        model.addAttribute("systemName", "粤乡农品农产品供需对接管理系统");
        model.addAttribute("databaseHealth", databaseHealth);
        return "index";
    }
}
