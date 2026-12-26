package com.yxnp.controller;

import com.yxnp.security.RequireRole;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;

/**
 * 农户业务页面入口。页面数据由页面 JavaScript 调用现有农户接口获取。
 */
@Controller
@RequireRole(1)
public class FarmerPageController {

    @GetMapping("/farmer")
    public String home() {
        return "farmer/home";
    }

    @GetMapping("/farmer/supplies")
    public String supplies() {
        return "farmer/supplies";
    }

    @GetMapping("/farmer/demands")
    public String demands() {
        return "farmer/demands";
    }

    @GetMapping("/farmer/demands/{demandId}")
    public String demandDetail(@PathVariable Long demandId, Model model) {
        model.addAttribute("demandId", demandId);
        return "farmer/demand-detail";
    }

    @GetMapping("/farmer/supplies/new")
    public String createSupply() {
        return "farmer/supply-form";
    }

    @GetMapping("/farmer/supplies/{supplyId}/edit")
    public String editSupply(@PathVariable Long supplyId, Model model) {
        model.addAttribute("supplyId", supplyId);
        return "farmer/supply-form";
    }

    @GetMapping("/farmer/orders")
    public String orders() {
        return "farmer/orders";
    }

    @GetMapping("/farmer/orders/{orderId}")
    public String orderDetail(@PathVariable Long orderId, Model model) {
        model.addAttribute("orderId", orderId);
        return "farmer/order-detail";
    }

    @GetMapping("/farmer/messages")
    public String messages() {
        return "farmer/messages";
    }

    @GetMapping("/farmer/profile")
    public String profile() {
        return "farmer/profile";
    }
}
