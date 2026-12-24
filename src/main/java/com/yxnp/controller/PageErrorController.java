package com.yxnp.controller;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ResponseStatus;

/**
 * 简洁的页面访问提示页。API 请求仍由拦截器返回 JSON。
 */
@Controller
public class PageErrorController {

    @GetMapping("/forbidden")
    @ResponseStatus(HttpStatus.FORBIDDEN)
    public String forbiddenPage() {
        return "error/403";
    }
}
