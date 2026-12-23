package com.yxnp.controller;

import com.yxnp.common.ApiResponse;
import com.yxnp.dto.ConsultMessageCreateRequest;
import com.yxnp.dto.ConsultMessagePageResponse;
import com.yxnp.dto.ConsultMessageResponse;
import com.yxnp.security.AuthSessionConstants;
import com.yxnp.security.LoginUser;
import com.yxnp.security.RequireRole;
import com.yxnp.service.ConsultMessageService;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestAttribute;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 采购商咨询消息接口，仅采购商 Role=2 可访问。
 */
@RestController
@RequestMapping("/api/buyer/consult-messages")
@RequireRole(2)
public class BuyerConsultMessageController {

    private final ConsultMessageService consultMessageService;

    public BuyerConsultMessageController(ConsultMessageService consultMessageService) {
        this.consultMessageService = consultMessageService;
    }

    @PostMapping
    public ResponseEntity<ApiResponse<ConsultMessageResponse>> createMessage(
            @RequestAttribute(AuthSessionConstants.LOGIN_USER_ATTRIBUTE) LoginUser loginUser,
            @RequestBody ConsultMessageCreateRequest request) {
        ConsultMessageResponse result = consultMessageService.createMessage(
                loginUser.getUserId(), request);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.ok("咨询消息发送成功", result));
    }

    @GetMapping
    public ResponseEntity<ApiResponse<ConsultMessagePageResponse>> getMyMessages(
            @RequestAttribute(AuthSessionConstants.LOGIN_USER_ATTRIBUTE) LoginUser loginUser,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "10") int pageSize) {
        ConsultMessagePageResponse result = consultMessageService.getBuyerMessages(
                loginUser.getUserId(), page, pageSize);
        return ResponseEntity.ok(ApiResponse.ok("咨询消息列表查询成功", result));
    }

    @GetMapping("/{messageId}")
    public ResponseEntity<ApiResponse<ConsultMessageResponse>> getMessageDetail(
            @RequestAttribute(AuthSessionConstants.LOGIN_USER_ATTRIBUTE) LoginUser loginUser,
            @PathVariable Long messageId) {
        ConsultMessageResponse result = consultMessageService.getBuyerMessageDetail(
                loginUser.getUserId(), messageId);
        return ResponseEntity.ok(ApiResponse.ok("咨询消息详情查询成功", result));
    }
}
