package com.yxnp.controller;

import com.yxnp.common.ApiResponse;
import com.yxnp.dto.ChatConversationResponse;
import com.yxnp.dto.ChatDirectConversationRequest;
import com.yxnp.exception.ChatBusinessException;
import com.yxnp.security.AuthSessionConstants;
import com.yxnp.security.LoginUser;
import com.yxnp.security.RequireRole;
import com.yxnp.service.ChatConversationService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestAttribute;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 登录用户获取或创建聊天会话的基础接口。
 * 当前用户、角色和会话权限均由服务端 Session 与 Service 校验。
 */
@RestController
@RequestMapping("/api/chat/conversations")
public class ChatConversationController {

    private final ChatConversationService chatConversationService;

    public ChatConversationController(ChatConversationService chatConversationService) {
        this.chatConversationService = chatConversationService;
    }

    @PostMapping("/direct")
    @RequireRole({1, 2})
    public ResponseEntity<ApiResponse<ChatConversationResponse>> getOrCreateDirectConversation(
            @RequestAttribute(AuthSessionConstants.LOGIN_USER_ATTRIBUTE) LoginUser loginUser,
            @RequestBody ChatDirectConversationRequest request) {
        if (request == null) {
            throw ChatBusinessException.invalidRequest("请求体不能为空");
        }
        Long currentUserId = loginUser.getUserId();
        Long targetUserId = request.getTargetUserId();
        Long buyerId;
        Long farmerId;
        if (Integer.valueOf(2).equals(loginUser.getRole())) {
            buyerId = currentUserId;
            farmerId = targetUserId;
        } else if (Integer.valueOf(1).equals(loginUser.getRole())) {
            farmerId = currentUserId;
            buyerId = targetUserId;
        } else {
            throw ChatBusinessException.roleNotAllowed("当前角色不能发起普通会话");
        }
        ChatConversationResponse result = chatConversationService
                .getOrCreateNormalConversation(currentUserId, buyerId, farmerId);
        return ResponseEntity.ok(ApiResponse.ok("普通会话获取或创建成功", result));
    }

    @PostMapping("/support")
    @RequireRole({1, 2})
    public ResponseEntity<ApiResponse<ChatConversationResponse>> getOrCreateOwnSupportConversation(
            @RequestAttribute(AuthSessionConstants.LOGIN_USER_ATTRIBUTE) LoginUser loginUser) {
        ChatConversationResponse result =
                chatConversationService.getOrCreateSupportConversation(loginUser.getUserId());
        return ResponseEntity.ok(ApiResponse.ok("平台客服会话获取或创建成功", result));
    }

    @GetMapping("/{conversationId}")
    @RequireRole({1, 2, 3})
    public ResponseEntity<ApiResponse<ChatConversationResponse>> getConversation(
            @RequestAttribute(AuthSessionConstants.LOGIN_USER_ATTRIBUTE) LoginUser loginUser,
            @PathVariable("conversationId") Long conversationId) {
        ChatConversationResponse result = chatConversationService
                .getAccessibleConversation(loginUser.getUserId(), conversationId);
        return ResponseEntity.ok(ApiResponse.ok("会话查询成功", result));
    }
}
