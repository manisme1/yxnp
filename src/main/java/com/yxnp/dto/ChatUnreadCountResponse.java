package com.yxnp.dto;

/**
 * 当前登录用户在所有会话中的未读消息总数。
 */
public class ChatUnreadCountResponse {

    private final long unreadCount;

    public ChatUnreadCountResponse(long unreadCount) {
        this.unreadCount = unreadCount;
    }

    public long getUnreadCount() {
        return unreadCount;
    }
}
