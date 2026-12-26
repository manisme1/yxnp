package com.yxnp.service;

import com.yxnp.dto.ChatConversationPageResponse;
import com.yxnp.dto.ChatMessagePageResponse;
import com.yxnp.dto.ChatMessageResponse;
import com.yxnp.dto.ChatMessageSendRequest;
import com.yxnp.dto.ChatProductCardSendRequest;
import com.yxnp.dto.ChatReadStateResponse;
import com.yxnp.dto.ChatReadUpdateRequest;
import com.yxnp.dto.ChatUnreadCountResponse;

/**
 * 普通聊天消息、会话列表、已读位置与未读统计服务。
 */
public interface ChatMessageService {

    ChatMessageResponse sendTextMessage(Long currentUserId, Long conversationId,
                                        ChatMessageSendRequest request);

    ChatMessageResponse sendProductCard(Long currentUserId, Long conversationId,
                                        ChatProductCardSendRequest request);

    ChatMessagePageResponse getConversationMessages(Long currentUserId, Long conversationId,
                                                    int page, int pageSize);

    ChatConversationPageResponse getCurrentUserConversations(Long currentUserId, Boolean unread,
                                                              int page, int pageSize);

    ChatReadStateResponse markConversationRead(Long currentUserId, Long conversationId,
                                               ChatReadUpdateRequest request);

    ChatUnreadCountResponse getUnreadMessageCount(Long currentUserId);
}
