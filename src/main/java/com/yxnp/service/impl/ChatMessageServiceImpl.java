package com.yxnp.service.impl;

import com.yxnp.dto.ChatConversationPageResponse;
import com.yxnp.dto.ChatConversationResponse;
import com.yxnp.dto.ChatConversationSummaryResponse;
import com.yxnp.dto.ChatMessagePageResponse;
import com.yxnp.dto.ChatMessageResponse;
import com.yxnp.dto.ChatMessageSendRequest;
import com.yxnp.dto.ChatProductCardSendRequest;
import com.yxnp.dto.ChatReadStateResponse;
import com.yxnp.dto.ChatReadUpdateRequest;
import com.yxnp.dto.SupplyInfoResponse;
import com.yxnp.dto.ChatUnreadCountResponse;
import com.yxnp.entity.ChatConversation;
import com.yxnp.entity.ChatConversationMember;
import com.yxnp.entity.ChatMessage;
import com.yxnp.entity.SysUser;
import com.yxnp.exception.ChatBusinessException;
import com.yxnp.mapper.ChatMessageMapper;
import com.yxnp.mapper.SupplyInfoMapper;
import com.yxnp.mapper.SysUserMapper;
import com.yxnp.service.ChatConversationService;
import com.yxnp.service.ChatMessageService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * 普通聊天服务和平台客服文字聊天服务。
 *
 * <p>商品卡片只允许在农户与采购商的普通会话中发送。卡片快照在发送时
 * 由服务端从当前可见供应信息生成，历史消息读取不再查询供应信息。</p>
 */
@Service
public class ChatMessageServiceImpl implements ChatMessageService {

    private static final int ROLE_FARMER = 1;
    private static final int ROLE_BUYER = 2;
    private static final int ROLE_ADMIN = 3;
    private static final int ACTIVE_STATUS = 1;
    private static final int MIN_PAGE_SIZE = 1;
    private static final int MAX_PAGE_SIZE = 100;
    private static final int MAX_CONTENT_LENGTH = 1000;
    private static final int SUMMARY_LENGTH = 80;

    private final ChatConversationService chatConversationService;
    private final ChatMessageMapper chatMessageMapper;
    private final SysUserMapper sysUserMapper;
    private final SupplyInfoMapper supplyInfoMapper;

    public ChatMessageServiceImpl(ChatConversationService chatConversationService,
                                  ChatMessageMapper chatMessageMapper,
                                  SysUserMapper sysUserMapper,
                                  SupplyInfoMapper supplyInfoMapper) {
        this.chatConversationService = chatConversationService;
        this.chatMessageMapper = chatMessageMapper;
        this.sysUserMapper = sysUserMapper;
        this.supplyInfoMapper = supplyInfoMapper;
    }

    @Override
    @Transactional
    public ChatMessageResponse sendTextMessage(Long currentUserId, Long conversationId,
                                               ChatMessageSendRequest request) {
        SysUser sender = requireActiveUser(currentUserId);
        requirePositiveId(conversationId, "会话ID必须为正整数");
        chatConversationService.getAccessibleConversation(currentUserId, conversationId);

        if (request == null) {
            throw ChatBusinessException.invalidRequest("聊天消息请求不能为空");
        }
        String content = validateContent(request.getContent());

        ChatMessage message = new ChatMessage();
        message.setConversationId(conversationId);
        message.setSenderId(currentUserId);
        message.setSenderRole(sender.getRole());
        message.setMessageType(ChatMessage.MESSAGE_TYPE_TEXT);
        message.setContent(content);

        int inserted = chatMessageMapper.insertTextMessage(message);
        if (inserted != 1 || message.getId() == null) {
            throw new IllegalStateException("聊天消息新增失败");
        }
        ChatMessage saved = chatMessageMapper.selectMessageById(message.getId());
        if (saved == null) {
            throw new IllegalStateException("聊天消息新增后查询失败");
        }
        int updated = chatMessageMapper.updateConversationLastMessage(
                conversationId, saved.getCreateTime());
        if (updated != 1) {
            throw new IllegalStateException("会话最新消息时间更新失败");
        }
        return toMessageResponse(saved, currentUserId);
    }

    @Override
    @Transactional
    public ChatMessageResponse sendProductCard(Long currentUserId, Long conversationId,
                                               ChatProductCardSendRequest request) {
        SysUser sender = requireActiveUser(currentUserId);
        boolean buyer = Integer.valueOf(ROLE_BUYER).equals(sender.getRole());
        boolean farmer = Integer.valueOf(ROLE_FARMER).equals(sender.getRole());
        if (!buyer && !farmer) {
            throw ChatBusinessException.roleNotAllowed("仅农户和采购商可以发送商品卡片");
        }
        requirePositiveId(conversationId, "会话ID必须为正整数");
        ChatConversationResponse conversation =
                chatConversationService.getAccessibleConversation(currentUserId, conversationId);
        if (conversation == null || !Integer.valueOf(ChatConversation.TYPE_NORMAL)
                .equals(conversation.getConversationType())) {
            throw ChatBusinessException.roleNotAllowed("仅普通聊天会话可以发送商品卡片");
        }
        if (request == null) {
            throw ChatBusinessException.invalidRequest("商品卡片请求不能为空");
        }
        Long supplyInfoId = request.getSupplyInfoId();
        requirePositiveId(supplyInfoId, "供应信息ID必须为正整数");

        // 与采购商商品浏览使用同一可见性规则：已审核、已上架、农户与分类均启用。
        SupplyInfoResponse supply = supplyInfoMapper.selectBuyerSupplyById(supplyInfoId);
        if (supply == null) {
            throw ChatBusinessException.supplyNotAvailable();
        }
        Long userLowId = conversation.getUserLowId();
        Long userHighId = conversation.getUserHighId();
        if (supply.getFarmerId() == null
                || (!supply.getFarmerId().equals(userLowId)
                && !supply.getFarmerId().equals(userHighId))) {
            throw ChatBusinessException.supplyNotAvailable();
        }

        ChatMessage message = new ChatMessage();
        message.setConversationId(conversationId);
        message.setSenderId(currentUserId);
        message.setSenderRole(sender.getRole());
        message.setMessageType(ChatMessage.MESSAGE_TYPE_PRODUCT_CARD);
        message.setContent(null);
        message.setSupplyInfoId(supply.getId());
        message.setSupplyName(supply.getProductName());
        message.setSupplyImageUrl(supply.getImageUrl());
        message.setSupplyPrice(supply.getPrice());
        message.setSupplyUnit(supply.getUnit());
        message.setSupplyOrigin(supply.getOrigin());
        message.setSupplyCategoryName(supply.getCategoryName());
        message.setSupplyDescription(supply.getDescription());

        int inserted = chatMessageMapper.insertProductCardMessage(message);
        if (inserted != 1 || message.getId() == null) {
            throw new IllegalStateException("商品卡片消息新增失败");
        }
        ChatMessage saved = chatMessageMapper.selectMessageById(message.getId());
        if (saved == null) {
            throw new IllegalStateException("商品卡片消息新增后查询失败");
        }
        int updated = chatMessageMapper.updateConversationLastMessage(
                conversationId, saved.getCreateTime());
        if (updated != 1) {
            throw new IllegalStateException("会话最新消息时间更新失败");
        }
        return toMessageResponse(saved, currentUserId);
    }

    @Override
    public ChatMessagePageResponse getConversationMessages(Long currentUserId, Long conversationId,
                                                            int page, int pageSize) {
        requireActiveUser(currentUserId);
        requirePositiveId(conversationId, "会话ID必须为正整数");
        chatConversationService.getAccessibleConversation(currentUserId, conversationId);
        validatePage(page, pageSize);

        long total = chatMessageMapper.countMessagesByConversation(conversationId);
        if (total <= 0L) {
            return new ChatMessagePageResponse(Collections.<ChatMessageResponse>emptyList(),
                    total, page, pageSize, 0);
        }
        long offset = ((long) page - 1L) * pageSize;
        if (offset >= total) {
            return new ChatMessagePageResponse(Collections.<ChatMessageResponse>emptyList(),
                    total, page, pageSize, totalPages(total, pageSize));
        }
        List<ChatMessage> messages = chatMessageMapper.selectMessagesByConversation(
                conversationId, offset, pageSize);
        List<ChatMessageResponse> records = new ArrayList<ChatMessageResponse>();
        if (messages != null) {
            for (ChatMessage message : messages) {
                records.add(toMessageResponse(message, currentUserId));
            }
        }
        return new ChatMessagePageResponse(records, total, page, pageSize, totalPages(total, pageSize));
    }

    @Override
    public ChatConversationPageResponse getCurrentUserConversations(Long currentUserId, Boolean unread,
                                                                    int page, int pageSize) {
        SysUser viewer = requireActiveUser(currentUserId);
        validatePage(page, pageSize);

        boolean adminView = Integer.valueOf(ROLE_ADMIN).equals(viewer.getRole());
        if (!adminView
                && !Integer.valueOf(ROLE_FARMER).equals(viewer.getRole())
                && !Integer.valueOf(ROLE_BUYER).equals(viewer.getRole())) {
            throw ChatBusinessException.roleNotAllowed("只有农户、采购商和管理员可以使用聊天会话");
        }

        long total = adminView
                ? chatMessageMapper.countAdminSupportConversations(unread)
                : chatMessageMapper.countUserConversations(currentUserId, unread);
        if (total <= 0L) {
            return new ChatConversationPageResponse(
                    Collections.<ChatConversationSummaryResponse>emptyList(),
                    total, page, pageSize, 0);
        }
        long offset = ((long) page - 1L) * pageSize;
        if (offset >= total) {
            return new ChatConversationPageResponse(
                    Collections.<ChatConversationSummaryResponse>emptyList(),
                    total, page, pageSize, totalPages(total, pageSize));
        }

        List<ChatConversationSummaryResponse> rows = adminView
                ? chatMessageMapper.selectAdminSupportConversationSummaries(unread, offset, pageSize)
                : chatMessageMapper.selectUserConversationSummaries(
                        currentUserId, unread, offset, pageSize);
        List<ChatConversationSummaryResponse> records =
                new ArrayList<ChatConversationSummaryResponse>();
        if (rows != null) {
            for (ChatConversationSummaryResponse row : rows) {
                normalizeSummaryRow(row, adminView);
                records.add(row);
            }
        }
        return new ChatConversationPageResponse(records, total, page, pageSize, totalPages(total, pageSize));
    }

    @Override
    @Transactional
    public ChatReadStateResponse markConversationRead(Long currentUserId, Long conversationId,
                                                      ChatReadUpdateRequest request) {
        SysUser actor = requireActiveUser(currentUserId);
        requirePositiveId(conversationId, "会话ID必须为正整数");
        chatConversationService.getAccessibleConversation(currentUserId, conversationId);
        if (request == null) {
            throw ChatBusinessException.invalidRequest("已读请求不能为空");
        }
        Long lastReadMessageId = request.getLastReadMessageId();
        requirePositiveId(lastReadMessageId, "已读消息ID必须为正整数");

        ChatMessage message = chatMessageMapper.selectMessageById(lastReadMessageId);
        if (message == null || !conversationId.equals(message.getConversationId())) {
            throw ChatBusinessException.invalidRequest("已读消息不属于当前会话");
        }

        boolean adminView = Integer.valueOf(ROLE_ADMIN).equals(actor.getRole());
        ChatConversationMember member = adminView
                ? chatMessageMapper.selectAdminSupportMember(conversationId)
                : chatMessageMapper.selectUserConversationMember(conversationId, currentUserId);
        if (member == null) {
            throw ChatBusinessException.conversationForbidden();
        }

        Long previousReadId = member.getLastReadMessageId();
        if (previousReadId == null || lastReadMessageId.longValue() > previousReadId.longValue()) {
            chatMessageMapper.advanceLastReadMessage(member.getId(), lastReadMessageId);
            member = chatMessageMapper.selectConversationMemberById(member.getId());
            if (member == null) {
                throw new IllegalStateException("聊天成员已读状态更新后查询失败");
            }
        }

        long unreadCount = adminView
                ? chatMessageMapper.countUnreadForAdmin(conversationId, member.getLastReadMessageId())
                : chatMessageMapper.countUnreadForUser(
                        conversationId, currentUserId, member.getLastReadMessageId());
        return new ChatReadStateResponse(conversationId, member.getLastReadMessageId(),
                member.getLastReadTime(), unreadCount);
    }

    @Override
    public ChatUnreadCountResponse getUnreadMessageCount(Long currentUserId) {
        SysUser viewer = requireActiveUser(currentUserId);
        boolean farmer = Integer.valueOf(ROLE_FARMER).equals(viewer.getRole());
        boolean buyer = Integer.valueOf(ROLE_BUYER).equals(viewer.getRole());
        boolean admin = Integer.valueOf(ROLE_ADMIN).equals(viewer.getRole());
        if (!farmer && !buyer && !admin) {
            throw ChatBusinessException.roleNotAllowed(
                    "仅农户、采购商和管理员可以查询未读消息数量");
        }
        long unreadCount = admin
                ? chatMessageMapper.countUnreadMessagesForAdmin()
                : chatMessageMapper.countUnreadMessagesForUser(currentUserId);
        return new ChatUnreadCountResponse(unreadCount);
    }

    private SysUser requireActiveUser(Long currentUserId) {
        requirePositiveId(currentUserId, "当前用户ID必须为正整数");
        SysUser user = sysUserMapper.selectCurrentUserById(currentUserId);
        if (user == null || !Integer.valueOf(ACTIVE_STATUS).equals(user.getStatus())
                || user.getRole() == null) {
            throw ChatBusinessException.userNotAvailable();
        }
        return user;
    }

    private void requirePositiveId(Long id, String message) {
        if (id == null || id <= 0L) {
            throw ChatBusinessException.invalidRequest(message);
        }
    }

    private void validatePage(int page, int pageSize) {
        if (page < 1) {
            throw ChatBusinessException.invalidRequest("页码必须大于等于1");
        }
        if (pageSize < MIN_PAGE_SIZE || pageSize > MAX_PAGE_SIZE) {
            throw ChatBusinessException.invalidRequest("每页数量必须在1到100之间");
        }
    }

    private String validateContent(String content) {
        if (content == null || content.trim().isEmpty()) {
            throw ChatBusinessException.invalidRequest("消息内容不能为空");
        }
        String normalized = content.trim();
        if (normalized.codePointCount(0, normalized.length()) > MAX_CONTENT_LENGTH) {
            throw ChatBusinessException.invalidRequest("消息内容长度不能超过1000个字符");
        }
        return normalized;
    }

    private int totalPages(long total, int pageSize) {
        if (total <= 0L) {
            return 0;
        }
        long pages = (total + pageSize - 1L) / pageSize;
        return pages > Integer.MAX_VALUE ? Integer.MAX_VALUE : (int) pages;
    }

    private void normalizeSummaryRow(ChatConversationSummaryResponse row, boolean adminView) {
        if (row == null) {
            return;
        }
        if (Integer.valueOf(ChatConversation.TYPE_NORMAL).equals(row.getConversationType())) {
            row.setConversationTypeName("普通会话");
        } else if (Integer.valueOf(ChatConversation.TYPE_SUPPORT).equals(row.getConversationType())) {
            row.setConversationTypeName("平台客服");
            if (!adminView) {
                // 普通用户只看到统一客服身份，不暴露具体管理员账号。
                row.setPeerUserId(null);
                row.setPeerUsername(null);
                row.setPeerDisplayName("平台客服");
            }
        } else {
            row.setConversationTypeName("未知会话");
        }

        String summary = row.getLatestMessageSummary();
        if (summary != null) {
            String singleLine = summary.replace('\r', ' ').replace('\n', ' ').trim();
            if (singleLine.length() > SUMMARY_LENGTH) {
                singleLine = singleLine.substring(0, SUMMARY_LENGTH);
            }
            row.setLatestMessageSummary(singleLine);
        }
    }

    private ChatMessageResponse toMessageResponse(ChatMessage message, Long currentUserId) {
        ChatMessageResponse response = new ChatMessageResponse();
        response.setId(message.getId());
        response.setConversationId(message.getConversationId());
        response.setSenderId(message.getSenderId());
        response.setSenderRole(message.getSenderRole());
        response.setMessageType(message.getMessageType());
        response.setContent(message.getContent());
        response.setSupplyInfoId(message.getSupplyInfoId());
        response.setSupplyName(message.getSupplyName());
        response.setSupplyImageUrl(message.getSupplyImageUrl());
        response.setSupplyPrice(message.getSupplyPrice());
        response.setSupplyUnit(message.getSupplyUnit());
        response.setSupplyOrigin(message.getSupplyOrigin());
        response.setSupplyCategoryName(message.getSupplyCategoryName());
        response.setSupplyDescription(message.getSupplyDescription());
        response.setCreateTime(message.getCreateTime());
        response.setMine(currentUserId != null && currentUserId.equals(message.getSenderId()));
        return response;
    }
}
