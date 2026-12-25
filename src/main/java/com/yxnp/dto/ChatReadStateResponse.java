package com.yxnp.dto;

import java.time.LocalDateTime;

/**
 * 当前登录用户（或共享管理员客服侧）在指定会话中的阅读状态。
 */
public class ChatReadStateResponse {

    private final Long conversationId;

    private final Long lastReadMessageId;

    private final LocalDateTime lastReadTime;

    private final long unreadCount;

    public ChatReadStateResponse(Long conversationId, Long lastReadMessageId,
                                 LocalDateTime lastReadTime, long unreadCount) {
        this.conversationId = conversationId;
        this.lastReadMessageId = lastReadMessageId;
        this.lastReadTime = lastReadTime;
        this.unreadCount = unreadCount;
    }

    public Long getConversationId() {
        return conversationId;
    }

    public Long getLastReadMessageId() {
        return lastReadMessageId;
    }

    public LocalDateTime getLastReadTime() {
        return lastReadTime;
    }

    public long getUnreadCount() {
        return unreadCount;
    }

    public boolean isUnread() {
        return unreadCount > 0L;
    }
}
