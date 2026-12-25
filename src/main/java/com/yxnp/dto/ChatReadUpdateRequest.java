package com.yxnp.dto;

/**
 * 更新当前登录用户会话阅读位置的请求。
 */
public class ChatReadUpdateRequest {

    private Long lastReadMessageId;

    public Long getLastReadMessageId() {
        return lastReadMessageId;
    }

    public void setLastReadMessageId(Long lastReadMessageId) {
        this.lastReadMessageId = lastReadMessageId;
    }
}
