package com.yxnp.entity;

import java.time.LocalDateTime;

/**
 * 聊天会话，对应 chat_conversation 表。
 * 普通会话保存归一化后的双方用户 ID；平台客服会话保存所属普通用户 ID。
 */
public class ChatConversation {

    public static final int TYPE_NORMAL = 1;

    public static final int TYPE_SUPPORT = 2;

    private Long id;

    /** 1-农户与采购商普通会话，2-平台客服会话。 */
    private Integer conversationType;

    /** 普通会话双方中较小的用户 ID；平台客服会话为空。 */
    private Long userLowId;

    /** 普通会话双方中较大的用户 ID；平台客服会话为空。 */
    private Long userHighId;

    /** 平台客服会话所属的农户或采购商用户 ID；普通会话为空。 */
    private Long supportUserId;

    private LocalDateTime lastMessageTime;

    private LocalDateTime createTime;

    private LocalDateTime updateTime;

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public Integer getConversationType() {
        return conversationType;
    }

    public void setConversationType(Integer conversationType) {
        this.conversationType = conversationType;
    }

    public Long getUserLowId() {
        return userLowId;
    }

    public void setUserLowId(Long userLowId) {
        this.userLowId = userLowId;
    }

    public Long getUserHighId() {
        return userHighId;
    }

    public void setUserHighId(Long userHighId) {
        this.userHighId = userHighId;
    }

    public Long getSupportUserId() {
        return supportUserId;
    }

    public void setSupportUserId(Long supportUserId) {
        this.supportUserId = supportUserId;
    }

    public LocalDateTime getLastMessageTime() {
        return lastMessageTime;
    }

    public void setLastMessageTime(LocalDateTime lastMessageTime) {
        this.lastMessageTime = lastMessageTime;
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
