package com.yxnp.dto;

/**
 * 当前登录用户业务待处理或新事件提示数量。
 */
public class BusinessUnreadCountResponse {

    private final long unreadCount;

    public BusinessUnreadCountResponse(long unreadCount) {
        this.unreadCount = unreadCount;
    }

    public long getUnreadCount() {
        return unreadCount;
    }
}
