package com.yxnp.entity;

import java.time.LocalDateTime;

/**
 * 聊天会话成员及最后已读位置，对应 chat_conversation_member 表。
 *
 * <p>平台客服会话的管理员侧只有一条 memberType=2、userId 为空的共享成员记录，
 * 所有管理员共用该记录的阅读位置。</p>
 */
public class ChatConversationMember {

    public static final int MEMBER_TYPE_USER = 1;

    public static final int MEMBER_TYPE_ADMIN_SUPPORT = 2;

    private Long id;

    private Long conversationId;

    /** 会话内成员唯一键：USER:&lt;用户ID&gt; 或 ADMIN_SUPPORT。 */
    private String memberKey;

    private Integer memberType;

    /** 普通用户成员的用户 ID；管理员共享成员为空。 */
    private Long userId;

    private Long lastReadMessageId;

    private LocalDateTime lastReadTime;

    private LocalDateTime createTime;

    private LocalDateTime updateTime;

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public Long getConversationId() {
        return conversationId;
    }

    public void setConversationId(Long conversationId) {
        this.conversationId = conversationId;
    }

    public String getMemberKey() {
        return memberKey;
    }

    public void setMemberKey(String memberKey) {
        this.memberKey = memberKey;
    }

    public Integer getMemberType() {
        return memberType;
    }

    public void setMemberType(Integer memberType) {
        this.memberType = memberType;
    }

    public Long getUserId() {
        return userId;
    }

    public void setUserId(Long userId) {
        this.userId = userId;
    }

    public Long getLastReadMessageId() {
        return lastReadMessageId;
    }

    public void setLastReadMessageId(Long lastReadMessageId) {
        this.lastReadMessageId = lastReadMessageId;
    }

    public LocalDateTime getLastReadTime() {
        return lastReadTime;
    }

    public void setLastReadTime(LocalDateTime lastReadTime) {
        this.lastReadTime = lastReadTime;
    }

    public LocalDateTime getCreateTime() {
        return createTime;
    }

    public void setCreateTime(LocalDateTime createTime) {
        this.createTime = createTime;
    }

    public LocalDateTime getUpdateTime() {
        return updateTime;
    }

    public void setUpdateTime(LocalDateTime updateTime) {
        this.updateTime = updateTime;
    }
}
