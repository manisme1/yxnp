package com.yxnp.dto;

/**
 * 普通会话获取或创建请求。
 * 只允许客户端指定对方用户 ID；当前用户身份由登录 Session 决定。
 */
public class ChatDirectConversationRequest {

    private Long targetUserId;

    public ChatDirectConversationRequest() {
    }

    public ChatDirectConversationRequest(Long targetUserId) {
        this.targetUserId = targetUserId;
    }

    public Long getTargetUserId() {
        return targetUserId;
    }

    public void setTargetUserId(Long targetUserId) {
        this.targetUserId = targetUserId;
    }
}
