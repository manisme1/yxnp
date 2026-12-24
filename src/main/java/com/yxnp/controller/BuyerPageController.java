package com.yxnp.controller;

import com.yxnp.security.RequireRole;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;

/**
 * 采购商业务页面入口。数据全部由页面 JavaScript 调用已有采购商接口获取。
 */
@Controller
@RequireRole(2)
public class BuyerPageController {

    @GetMapping("/buyer")
    public String home() {
        return "buyer/home";
    }

    @GetMapping("/buyer/supplies")
    public String supplies() {
        return "buyer/supplies";
    }

    @GetMapping("/buyer/supplies/{supplyId}")
    public String supplyDetail(@PathVariable Long supplyId, Model model) {
        model.addAttribute("supplyId", supplyId);
        return "buyer/supply-detail";
    }

    @GetMapping("/buyer/cart")
    public String cart() {
        return "buyer/cart";
    }

    @GetMapping("/buyer/orders")
    public String orders() {
        return "buyer/orders";
    }

    @GetMapping("/buyer/orders/{orderId}")
    public String orderDetail(@PathVariable Long orderId, Model model) {
        model.addAttribute("orderId", orderId);
        return "buyer/order-detail";
    }

    @GetMapping("/buyer/messages")
    public String messages() {
        return "buyer/messages";
    }

    @GetMapping("/buyer/demands")
    public String demands() {
        return "buyer/demands";
    }

    @GetMapping("/buyer/profile")
    public String profile() {
        return "buyer/profile";
    }
}
