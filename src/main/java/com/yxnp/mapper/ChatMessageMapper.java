package com.yxnp.mapper;

import com.yxnp.dto.ChatConversationSummaryResponse;
import com.yxnp.entity.ChatConversationMember;
import com.yxnp.entity.ChatMessage;
import org.apache.ibatis.annotations.Param;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 聊天消息与会话读取状态的数据访问接口。
 */
public interface ChatMessageMapper {

    int insertTextMessage(ChatMessage message);

    int insertProductCardMessage(ChatMessage message);

    ChatMessage selectMessageById(@Param("messageId") Long messageId);

    long countMessagesByConversation(@Param("conversationId") Long conversationId);

    List<ChatMessage> selectMessagesByConversation(@Param("conversationId") Long conversationId,
                                                   @Param("offset") long offset,
                                                   @Param("pageSize") int pageSize);

    long countUserConversations(@Param("userId") Long userId,
                                @Param("unread") Boolean unread);

    List<ChatConversationSummaryResponse> selectUserConversationSummaries(@Param("userId") Long userId,
                                                                           @Param("unread") Boolean unread,
                                                                           @Param("offset") long offset,
                                                                           @Param("pageSize") int pageSize);

    long countAdminSupportConversations(@Param("unread") Boolean unread);

    List<ChatConversationSummaryResponse> selectAdminSupportConversationSummaries(
            @Param("unread") Boolean unread,
            @Param("offset") long offset,
            @Param("pageSize") int pageSize);

    int updateConversationLastMessage(@Param("conversationId") Long conversationId,
                                      @Param("lastMessageTime") LocalDateTime lastMessageTime);

    ChatConversationMember selectUserConversationMember(@Param("conversationId") Long conversationId,
                                                        @Param("userId") Long userId);

    ChatConversationMember selectAdminSupportMember(@Param("conversationId") Long conversationId);

    ChatConversationMember selectConversationMemberById(@Param("memberId") Long memberId);

    int advanceLastReadMessage(@Param("memberId") Long memberId,
                               @Param("lastReadMessageId") Long lastReadMessageId);

    long countUnreadForUser(@Param("conversationId") Long conversationId,
                            @Param("userId") Long userId,
                            @Param("lastReadMessageId") Long lastReadMessageId);

    long countUnreadForAdmin(@Param("conversationId") Long conversationId,
                             @Param("lastReadMessageId") Long lastReadMessageId);

    long countUnreadMessagesForUser(@Param("userId") Long userId);

    long countUnreadMessagesForAdmin();
}
