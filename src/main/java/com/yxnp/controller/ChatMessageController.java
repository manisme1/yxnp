package com.yxnp.controller;

import com.yxnp.common.ApiResponse;
import com.yxnp.dto.ChatConversationPageResponse;
import com.yxnp.dto.ChatMessagePageResponse;
import com.yxnp.dto.ChatMessageResponse;
import com.yxnp.dto.ChatMessageSendRequest;
import com.yxnp.dto.ChatProductCardSendRequest;
import com.yxnp.dto.ChatReadStateResponse;
import com.yxnp.dto.ChatReadUpdateRequest;
import com.yxnp.dto.ChatUnreadCountResponse;
import com.yxnp.log.OperationLog;
import com.yxnp.security.AuthSessionConstants;
import com.yxnp.security.LoginUser;
import com.yxnp.security.RequireRole;
import com.yxnp.service.ChatMessageService;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestAttribute;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 普通文字聊天消息、会话列表和已读状态接口。
 * 当前用户由 Session 提供，所有会话访问权限由 Service 再次校验。
 */
@RestController
@RequestMapping("/api/chat")
public class ChatMessageController {

    private final ChatMessageService chatMessageService;

    public ChatMessageController(ChatMessageService chatMessageService) {
        this.chatMessageService = chatMessageService;
    }

    @PostMapping("/conversations/{conversationId}/messages")
    @OperationLog(operationType = "CHAT_SEND_TEXT", description = "发送聊天文字消息")
    @RequireRole({1, 2, 3})
    public ResponseEntity<ApiResponse<ChatMessageResponse>> sendTextMessage(
            @RequestAttribute(AuthSessionConstants.LOGIN_USER_ATTRIBUTE) LoginUser loginUser,
            @PathVariable("conversationId") Long conversationId,
            @RequestBody ChatMessageSendRequest request) {
        ChatMessageResponse result = chatMessageService.sendTextMessage(
                loginUser.getUserId(), conversationId, request);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.ok("消息发送成功", result));
    }

    @PostMapping("/conversations/{conversationId}/product-cards")
    @OperationLog(operationType = "CHAT_SEND_PRODUCT_CARD", description = "发送商品卡片消息")
    @RequireRole({1, 2})
    public ResponseEntity<ApiResponse<ChatMessageResponse>> sendProductCard(
            @RequestAttribute(AuthSessionConstants.LOGIN_USER_ATTRIBUTE) LoginUser loginUser,
            @PathVariable("conversationId") Long conversationId,
            @RequestBody ChatProductCardSendRequest request) {
        ChatMessageResponse result = chatMessageService.sendProductCard(
                loginUser.getUserId(), conversationId, request);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.ok("商品卡片发送成功", result));
    }

    @GetMapping("/conversations/{conversationId}/messages")
    @RequireRole({1, 2, 3})
    public ResponseEntity<ApiResponse<ChatMessagePageResponse>> getConversationMessages(
            @RequestAttribute(AuthSessionConstants.LOGIN_USER_ATTRIBUTE) LoginUser loginUser,
            @PathVariable("conversationId") Long conversationId,
            @RequestParam(value = "page", defaultValue = "1") int page,
            @RequestParam(value = "pageSize", defaultValue = "20") int pageSize) {
        ChatMessagePageResponse result = chatMessageService.getConversationMessages(
                loginUser.getUserId(), conversationId, page, pageSize);
        return ResponseEntity.ok(ApiResponse.ok("聊天消息查询成功", result));
    }

    @GetMapping("/conversations")
    @RequireRole({1, 2, 3})
    public ResponseEntity<ApiResponse<ChatConversationPageResponse>> getCurrentUserConversations(
            @RequestAttribute(AuthSessionConstants.LOGIN_USER_ATTRIBUTE) LoginUser loginUser,
            @RequestParam(value = "unread", required = false) Boolean unread,
            @RequestParam(value = "page", defaultValue = "1") int page,
            @RequestParam(value = "pageSize", defaultValue = "20") int pageSize) {
        ChatConversationPageResponse result = chatMessageService.getCurrentUserConversations(
                loginUser.getUserId(), unread, page, pageSize);
        return ResponseEntity.ok(ApiResponse.ok("会话列表查询成功", result));
    }

    @PutMapping("/conversations/{conversationId}/read")
    @RequireRole({1, 2, 3})
    public ResponseEntity<ApiResponse<ChatReadStateResponse>> markConversationRead(
            @RequestAttribute(AuthSessionConstants.LOGIN_USER_ATTRIBUTE) LoginUser loginUser,
            @PathVariable("conversationId") Long conversationId,
            @RequestBody ChatReadUpdateRequest request) {
        ChatReadStateResponse result = chatMessageService.markConversationRead(
                loginUser.getUserId(), conversationId, request);
        return ResponseEntity.ok(ApiResponse.ok("已读状态更新成功", result));
    }

    @GetMapping("/unread-count")
    @RequireRole({1, 2, 3})
    public ResponseEntity<ApiResponse<ChatUnreadCountResponse>> getUnreadMessageCount(
            @RequestAttribute(AuthSessionConstants.LOGIN_USER_ATTRIBUTE) LoginUser loginUser) {
        ChatUnreadCountResponse result =
                chatMessageService.getUnreadMessageCount(loginUser.getUserId());
        return ResponseEntity.ok(ApiResponse.ok("未读消息数量查询成功", result));
    }
}
