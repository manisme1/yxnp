package com.yxnp.service;

import com.yxnp.dto.ChatConversationResponse;

/**
 * 聊天会话获取或创建服务。
 * 普通会话按采购商ID、农户ID归一化；平台客服会话按所属普通用户唯一。
 */
public interface ChatConversationService {

    ChatConversationResponse getOrCreateNormalConversation(Long currentUserId, Long buyerId,
                                                           Long farmerId);

    ChatConversationResponse getOrCreateSupportConversation(Long currentUserId);

    ChatConversationResponse getOrCreateSupportConversationForAdmin(Long adminId,
                                                                    Long targetUserId);

    ChatConversationResponse getAccessibleConversation(Long currentUserId,
                                                       Long conversationId);
}
