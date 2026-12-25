package com.yxnp.dto;

import java.time.LocalDateTime;

/**
 * 当前用户可见的会话列表项。只包含聊天列表所需的公开信息。
 */
public class ChatConversationSummaryResponse {

    private Long conversationId;

    private Integer conversationType;

    private String conversationTypeName;

    /** 普通会话为对方用户 ID；管理员查看客服会话时为客户用户 ID；普通用户查看客服会话时为空。 */
    private Long peerUserId;

    private String peerUsername;

    private String peerDisplayName;

    /** 普通会话为对方角色；管理员查看客服会话时为客户角色；平台客服会话不返回管理员角色。 */
    private Integer peerRole;

    private Long latestMessageId;

    private String latestMessageType;

    private String latestMessageSummary;

    private LocalDateTime latestMessageTime;

    private Long latestMessageSenderId;

    private Long lastReadMessageId;

    private long unreadCount;

    public boolean isUnread() {
        return unreadCount > 0L;
    }

    public Long getConversationId() {
        return conversationId;
    }

    public void setConversationId(Long conversationId) {
        this.conversationId = conversationId;
    }

    public Integer getConversationType() {
        return conversationType;
    }

    public void setConversationType(Integer conversationType) {
        this.conversationType = conversationType;
    }

    public String getConversationTypeName() {
        return conversationTypeName;
    }

    public void setConversationTypeName(String conversationTypeName) {
        this.conversationTypeName = conversationTypeName;
    }

    public Long getPeerUserId() {
        return peerUserId;
    }

    public void setPeerUserId(Long peerUserId) {
        this.peerUserId = peerUserId;
    }

    public String getPeerUsername() {
        return peerUsername;
    }

    public void setPeerUsername(String peerUsername) {
        this.peerUsername = peerUsername;
    }

    public String getPeerDisplayName() {
        return peerDisplayName;
    }

    public void setPeerDisplayName(String peerDisplayName) {
        this.peerDisplayName = peerDisplayName;
    }

    public Integer getPeerRole() {
        return peerRole;
    }

    public void setPeerRole(Integer peerRole) {
        this.peerRole = peerRole;
    }

    public Long getLatestMessageId() {
        return latestMessageId;
    }

    public void setLatestMessageId(Long latestMessageId) {
        this.latestMessageId = latestMessageId;
    }

    public String getLatestMessageType() {
        return latestMessageType;
    }

    public void setLatestMessageType(String latestMessageType) {
        this.latestMessageType = latestMessageType;
    }

    public String getLatestMessageSummary() {
        return latestMessageSummary;
    }

    public void setLatestMessageSummary(String latestMessageSummary) {
        this.latestMessageSummary = latestMessageSummary;
    }

    public LocalDateTime getLatestMessageTime() {
        return latestMessageTime;
    }

    public void setLatestMessageTime(LocalDateTime latestMessageTime) {
        this.latestMessageTime = latestMessageTime;
    }

    public Long getLatestMessageSenderId() {
        return latestMessageSenderId;
    }

    public void setLatestMessageSenderId(Long latestMessageSenderId) {
        this.latestMessageSenderId = latestMessageSenderId;
    }

    public Long getLastReadMessageId() {
        return lastReadMessageId;
    }

    public void setLastReadMessageId(Long lastReadMessageId) {
        this.lastReadMessageId = lastReadMessageId;
    }

    public long getUnreadCount() {
        return unreadCount;
    }

    public void setUnreadCount(long unreadCount) {
        this.unreadCount = unreadCount;
    }
}
