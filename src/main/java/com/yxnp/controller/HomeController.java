package com.yxnp.controller;

import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;

/**
 * 系统正式门户入口。
 */
@Controller
public class HomeController {

    /**
     * 打开正式系统首页。登录身份由页面公共脚本读取，不在服务端访问数据库。
     *
     * @return Thymeleaf 首页模板名称
     */
    @GetMapping("/")
    public String index() {
        return "index";
    }
}
