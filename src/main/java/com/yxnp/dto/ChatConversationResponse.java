package com.yxnp.dto;

import com.yxnp.entity.ChatConversation;
import java.time.LocalDateTime;

/**
 * 聊天会话基础响应。只返回会话本身信息，不包含用户手机号、邮箱或密码。
 */
public class ChatConversationResponse {

    private final Long id;

    private final Integer conversationType;

    private final String conversationTypeName;

    private final Long userLowId;

    private final Long userHighId;

    private final Long supportUserId;

    private final LocalDateTime lastMessageTime;

    private final LocalDateTime createTime;

    private final LocalDateTime updateTime;

    public ChatConversationResponse(Long id, Integer conversationType,
                                    String conversationTypeName, Long userLowId,
                                    Long userHighId, Long supportUserId,
                                    LocalDateTime lastMessageTime,
                                    LocalDateTime createTime,
                                    LocalDateTime updateTime) {
        this.id = id;
        this.conversationType = conversationType;
        this.conversationTypeName = conversationTypeName;
        this.userLowId = userLowId;
        this.userHighId = userHighId;
        this.supportUserId = supportUserId;
        this.lastMessageTime = lastMessageTime;
        this.createTime = createTime;
        this.updateTime = updateTime;
    }

    public static ChatConversationResponse from(ChatConversation conversation) {
        return new ChatConversationResponse(
                conversation.getId(),
                conversation.getConversationType(),
                typeName(conversation.getConversationType()),
                conversation.getUserLowId(),
                conversation.getUserHighId(),
                conversation.getSupportUserId(),
                conversation.getLastMessageTime(),
                conversation.getCreateTime(),
                conversation.getUpdateTime());
    }

    private static String typeName(Integer conversationType) {
        if (Integer.valueOf(ChatConversation.TYPE_NORMAL).equals(conversationType)) {
            return "普通会话";
        }
        if (Integer.valueOf(ChatConversation.TYPE_SUPPORT).equals(conversationType)) {
            return "平台客服";
        }
        return "未知会话";
    }

    public Long getId() {
        return id;
    }

    public Integer getConversationType() {
        return conversationType;
    }

    public String getConversationTypeName() {
        return conversationTypeName;
    }

    public Long getUserLowId() {
        return userLowId;
    }

    public Long getUserHighId() {
        return userHighId;
    }

    public Long getSupportUserId() {
        return supportUserId;
    }

    public LocalDateTime getLastMessageTime() {
        return lastMessageTime;
    }

    public LocalDateTime getCreateTime() {
        return createTime;
    }

    public LocalDateTime getUpdateTime() {
        return updateTime;
    }
}
