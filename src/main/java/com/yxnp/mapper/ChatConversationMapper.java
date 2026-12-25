package com.yxnp.mapper;

import com.yxnp.entity.ChatConversation;
import com.yxnp.entity.ChatConversationMember;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

/**
 * 聊天会话和成员的数据访问接口。
 * 会话的唯一性由数据库唯一键保护，写入使用 INSERT IGNORE 以支持并发首次创建。
 */
@Mapper
public interface ChatConversationMapper {

    ChatConversation selectNormalConversation(@Param("userLowId") Long userLowId,
                                              @Param("userHighId") Long userHighId);

    ChatConversation selectSupportConversationByUserId(
            @Param("supportUserId") Long supportUserId);

    ChatConversation selectConversationById(@Param("conversationId") Long conversationId);

    int insertNormalConversationIfAbsent(ChatConversation conversation);

    int insertSupportConversationIfAbsent(ChatConversation conversation);

    int insertMemberIfAbsent(ChatConversationMember member);

    int countUserMember(@Param("conversationId") Long conversationId,
                        @Param("userId") Long userId);

    int countAdminSupportMember(@Param("conversationId") Long conversationId);
}
