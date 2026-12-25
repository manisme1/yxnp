package com.yxnp.controller;

import com.yxnp.security.RequireRole;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;

/**
 * 管理员客服消息页面入口。会话与消息数据由页面脚本调用已有聊天接口获取。
 */
@Controller
@RequireRole(3)
public class AdminChatPageController {

    @GetMapping("/admin/messages")
    public String messages() {
        return "admin/messages";
    }
}
