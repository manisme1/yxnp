package com.yxnp.controller;

import com.yxnp.common.ApiResponse;
import com.yxnp.dto.ChatConversationResponse;
import com.yxnp.security.AuthSessionConstants;
import com.yxnp.security.LoginUser;
import com.yxnp.security.RequireRole;
import com.yxnp.service.ChatConversationService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestAttribute;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 管理员联系农户或采购商：按目标普通用户ID获取或创建其平台客服会话。
 */
@RestController
@RequestMapping("/api/admin/chat/support-conversations")
public class AdminChatSupportController {

    private final ChatConversationService chatConversationService;

    public AdminChatSupportController(ChatConversationService chatConversationService) {
        this.chatConversationService = chatConversationService;
    }

    @PostMapping("/users/{userId}")
    @RequireRole(3)
    public ResponseEntity<ApiResponse<ChatConversationResponse>> getOrCreateSupportConversation(
            @RequestAttribute(AuthSessionConstants.LOGIN_USER_ATTRIBUTE) LoginUser loginUser,
            @PathVariable("userId") Long userId) {
        ChatConversationResponse result = chatConversationService
                .getOrCreateSupportConversationForAdmin(loginUser.getUserId(), userId);
        return ResponseEntity.ok(ApiResponse.ok("平台客服会话获取或创建成功", result));
    }
}
