package com.yxnp.controller;

import com.yxnp.common.ApiResponse;
import com.yxnp.dto.ConsultMessagePageResponse;
import com.yxnp.dto.ConsultMessageReplyRequest;
import com.yxnp.dto.ConsultMessageResponse;
import com.yxnp.security.AuthSessionConstants;
import com.yxnp.security.LoginUser;
import com.yxnp.security.RequireRole;
import com.yxnp.service.ConsultMessageService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestAttribute;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 农户咨询消息接口，仅农户 Role=1 可访问。
 */
@RestController
@RequestMapping("/api/farmer/consult-messages")
@RequireRole(1)
public class FarmerConsultMessageController {

    private final ConsultMessageService consultMessageService;

    public FarmerConsultMessageController(ConsultMessageService consultMessageService) {
        this.consultMessageService = consultMessageService;
    }

    @GetMapping
    public ResponseEntity<ApiResponse<ConsultMessagePageResponse>> getMyMessages(
            @RequestAttribute(AuthSessionConstants.LOGIN_USER_ATTRIBUTE) LoginUser loginUser,
            @RequestParam(required = false) Integer isRead,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "10") int pageSize) {
        ConsultMessagePageResponse result = consultMessageService.getFarmerMessages(
                loginUser.getUserId(), isRead, page, pageSize);
        return ResponseEntity.ok(ApiResponse.ok("农户咨询消息列表查询成功", result));
    }

    @GetMapping("/{messageId}")
    public ResponseEntity<ApiResponse<ConsultMessageResponse>> getMessageDetail(
            @RequestAttribute(AuthSessionConstants.LOGIN_USER_ATTRIBUTE) LoginUser loginUser,
            @PathVariable Long messageId) {
        ConsultMessageResponse result = consultMessageService.getFarmerMessageDetail(
                loginUser.getUserId(), messageId);
        return ResponseEntity.ok(ApiResponse.ok("农户咨询消息详情查询成功", result));
    }

    @PutMapping("/{messageId}/reply")
    public ResponseEntity<ApiResponse<ConsultMessageResponse>> replyMessage(
            @RequestAttribute(AuthSessionConstants.LOGIN_USER_ATTRIBUTE) LoginUser loginUser,
            @PathVariable Long messageId,
            @RequestBody ConsultMessageReplyRequest request) {
        ConsultMessageResponse result = consultMessageService.replyMessage(
                loginUser.getUserId(), messageId, request);
        return ResponseEntity.ok(ApiResponse.ok("咨询回复成功", result));
    }

    @PutMapping("/{messageId}/read")
    public ResponseEntity<ApiResponse<ConsultMessageResponse>> markMessageRead(
            @RequestAttribute(AuthSessionConstants.LOGIN_USER_ATTRIBUTE) LoginUser loginUser,
            @PathVariable Long messageId) {
        ConsultMessageResponse result = consultMessageService.markMessageRead(
                loginUser.getUserId(), messageId);
        return ResponseEntity.ok(ApiResponse.ok("咨询消息已标记为已读", result));
    }
}
