package com.yxnp.service.impl;

import com.yxnp.dto.ChatConversationResponse;
import com.yxnp.entity.ChatConversation;
import com.yxnp.entity.ChatConversationMember;
import com.yxnp.entity.SysUser;
import com.yxnp.exception.ChatBusinessException;
import com.yxnp.mapper.ChatConversationMapper;
import com.yxnp.mapper.SysUserMapper;
import com.yxnp.service.ChatConversationService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

/**
 * 聊天会话基础服务。
 *
 * <p>本服务只负责会话及成员的获取或创建，不读取、不发送聊天消息。
 * 会话获取或创建与成员补写在同一个 READ_COMMITTED 事务中完成，任何一步失败都回滚，
 * 避免留下缺少成员的会话。唯一索引负责最终唯一性，INSERT IGNORE 负责并发首次创建时
 * 不产生重复行；使用 READ_COMMITTED 是为了在并发事务提交后回查能看到胜出的会话。</p>
 */
@Service
public class ChatConversationServiceImpl implements ChatConversationService {

    private static final int ROLE_FARMER = 1;

    private static final int ROLE_BUYER = 2;

    private static final int ROLE_ADMIN = 3;

    private static final int ACTIVE_STATUS = 1;

    private static final String MEMBER_KEY_ADMIN_SUPPORT = "ADMIN_SUPPORT";

    private final ChatConversationMapper chatConversationMapper;

    private final SysUserMapper sysUserMapper;

    public ChatConversationServiceImpl(ChatConversationMapper chatConversationMapper,
                                       SysUserMapper sysUserMapper) {
        this.chatConversationMapper = chatConversationMapper;
        this.sysUserMapper = sysUserMapper;
    }

    @Override
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public ChatConversationResponse getOrCreateNormalConversation(Long currentUserId, Long buyerId,
                                                                  Long farmerId) {
        requirePositiveId(currentUserId, "当前用户ID必须为正整数");
        requirePositiveId(buyerId, "采购商ID必须为正整数");
        requirePositiveId(farmerId, "农户ID必须为正整数");
        if (buyerId.equals(farmerId)) {
            throw ChatBusinessException.invalidRequest("普通会话双方不能为同一用户");
        }
        if (!currentUserId.equals(buyerId) && !currentUserId.equals(farmerId)) {
            throw ChatBusinessException.conversationForbidden();
        }

        SysUser buyer = requireActiveUser(buyerId);
        if (!Integer.valueOf(ROLE_BUYER).equals(buyer.getRole())) {
            throw ChatBusinessException.userNotAvailable();
        }
        SysUser farmer = requireActiveUser(farmerId);
        if (!Integer.valueOf(ROLE_FARMER).equals(farmer.getRole())) {
            throw ChatBusinessException.userNotAvailable();
        }

        Long userLowId = Math.min(buyerId, farmerId);
        Long userHighId = Math.max(buyerId, farmerId);
        ChatConversation conversation =
                chatConversationMapper.selectNormalConversation(userLowId, userHighId);
        if (conversation == null) {
            ChatConversation candidate = new ChatConversation();
            candidate.setConversationType(ChatConversation.TYPE_NORMAL);
            candidate.setUserLowId(userLowId);
            candidate.setUserHighId(userHighId);
            chatConversationMapper.insertNormalConversationIfAbsent(candidate);
            conversation =
                    chatConversationMapper.selectNormalConversation(userLowId, userHighId);
        }
        if (conversation == null) {
            throw new IllegalStateException("普通会话创建后未能读取");
        }

        ensureUserMember(conversation.getId(), buyerId);
        ensureUserMember(conversation.getId(), farmerId);
        return ChatConversationResponse.from(conversation);
    }

    @Override
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public ChatConversationResponse getOrCreateSupportConversation(Long currentUserId) {
        requirePositiveId(currentUserId, "当前用户ID必须为正整数");
        SysUser user = requireActiveUser(currentUserId);
        if (!Integer.valueOf(ROLE_FARMER).equals(user.getRole())
                && !Integer.valueOf(ROLE_BUYER).equals(user.getRole())) {
            throw ChatBusinessException.roleNotAllowed("仅农户或采购商可以发起平台客服会话");
        }
        return ChatConversationResponse.from(getOrCreateSupportForUser(user));
    }

    @Override
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public ChatConversationResponse getOrCreateSupportConversationForAdmin(Long adminId,
                                                                           Long targetUserId) {
        requirePositiveId(adminId, "管理员ID必须为正整数");
        requirePositiveId(targetUserId, "用户ID必须为正整数");
        SysUser admin = requireActiveUser(adminId);
        if (!Integer.valueOf(ROLE_ADMIN).equals(admin.getRole())) {
            throw ChatBusinessException.roleNotAllowed("仅管理员可以联系农户或采购商");
        }
        SysUser target = requireActiveUser(targetUserId);
        if (!Integer.valueOf(ROLE_FARMER).equals(target.getRole())
                && !Integer.valueOf(ROLE_BUYER).equals(target.getRole())) {
            throw ChatBusinessException.userNotAvailable();
        }
        return ChatConversationResponse.from(getOrCreateSupportForUser(target));
    }

    @Override
    public ChatConversationResponse getAccessibleConversation(Long currentUserId,
                                                               Long conversationId) {
        requirePositiveId(currentUserId, "当前用户ID必须为正整数");
        requirePositiveId(conversationId, "会话ID必须为正整数");
        SysUser currentUser = requireActiveUser(currentUserId);
        ChatConversation conversation =
                chatConversationMapper.selectConversationById(conversationId);
        if (conversation == null) {
            throw ChatBusinessException.conversationNotFound();
        }

        Integer role = currentUser.getRole();
        if (Integer.valueOf(ROLE_ADMIN).equals(role)) {
            if (Integer.valueOf(ChatConversation.TYPE_SUPPORT)
                    .equals(conversation.getConversationType())
                    && chatConversationMapper.countAdminSupportMember(conversationId) > 0) {
                return ChatConversationResponse.from(conversation);
            }
            throw ChatBusinessException.conversationForbidden();
        }
        if (Integer.valueOf(ROLE_FARMER).equals(role)
                || Integer.valueOf(ROLE_BUYER).equals(role)) {
            if (chatConversationMapper.countUserMember(conversationId, currentUserId) > 0) {
                return ChatConversationResponse.from(conversation);
            }
            throw ChatBusinessException.conversationForbidden();
        }
        throw ChatBusinessException.roleNotAllowed("当前角色无权访问聊天会话");
    }

    private ChatConversation getOrCreateSupportForUser(SysUser user) {
        Long userId = user.getId();
        ChatConversation conversation =
                chatConversationMapper.selectSupportConversationByUserId(userId);
        if (conversation == null) {
            ChatConversation candidate = new ChatConversation();
            candidate.setConversationType(ChatConversation.TYPE_SUPPORT);
            candidate.setSupportUserId(userId);
            chatConversationMapper.insertSupportConversationIfAbsent(candidate);
            conversation =
                    chatConversationMapper.selectSupportConversationByUserId(userId);
        }
        if (conversation == null) {
            throw new IllegalStateException("平台客服会话创建后未能读取");
        }

        ensureUserMember(conversation.getId(), userId);
        ensureAdminSupportMember(conversation.getId());
        return conversation;
    }

    private SysUser requireActiveUser(Long userId) {
        SysUser user = sysUserMapper.selectCurrentUserById(userId);
        if (user == null || !Integer.valueOf(ACTIVE_STATUS).equals(user.getStatus())) {
            throw ChatBusinessException.userNotAvailable();
        }
        return user;
    }

    private void ensureUserMember(Long conversationId, Long userId) {
        ChatConversationMember member = new ChatConversationMember();
        member.setConversationId(conversationId);
        member.setMemberKey("USER:" + userId);
        member.setMemberType(ChatConversationMember.MEMBER_TYPE_USER);
        member.setUserId(userId);
        chatConversationMapper.insertMemberIfAbsent(member);
    }

    private void ensureAdminSupportMember(Long conversationId) {
        ChatConversationMember member = new ChatConversationMember();
        member.setConversationId(conversationId);
        member.setMemberKey(MEMBER_KEY_ADMIN_SUPPORT);
        member.setMemberType(ChatConversationMember.MEMBER_TYPE_ADMIN_SUPPORT);
        chatConversationMapper.insertMemberIfAbsent(member);
    }

    private void requirePositiveId(Long id, String message) {
        if (id == null || id.longValue() <= 0L) {
            throw ChatBusinessException.invalidRequest(message);
        }
    }
}
