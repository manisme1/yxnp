package com.yxnp.service;

import com.yxnp.dto.ChatConversationResponse;
import com.yxnp.entity.ChatConversation;
import com.yxnp.entity.ChatConversationMember;
import com.yxnp.entity.SysUser;
import com.yxnp.exception.ChatBusinessException;
import com.yxnp.mapper.ChatConversationMapper;
import com.yxnp.mapper.SysUserMapper;
import com.yxnp.service.impl.ChatConversationServiceImpl;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import java.lang.reflect.Method;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ChatConversationServiceImplTest {

    @Mock
    private ChatConversationMapper chatConversationMapper;

    @Mock
    private SysUserMapper sysUserMapper;

    private ChatConversationServiceImpl service;

    @BeforeEach
    void setUp() {
        service = new ChatConversationServiceImpl(chatConversationMapper, sysUserMapper);
    }

    @Test
    void normalConversationNormalizesIdsAndReusesExistingConversation() {
        SysUser buyer = user(20L, 2, 1);
        SysUser farmer = user(7L, 1, 1);
        when(sysUserMapper.selectCurrentUserById(20L)).thenReturn(buyer);
        when(sysUserMapper.selectCurrentUserById(7L)).thenReturn(farmer);
        ChatConversation existing = conversation(11L, 1, 7L, 20L, null);
        when(chatConversationMapper.selectNormalConversation(7L, 20L)).thenReturn(existing);

        ChatConversationResponse result =
                service.getOrCreateNormalConversation(20L, 20L, 7L);

        assertThat(result.getId()).isEqualTo(11L);
        assertThat(result.getConversationType()).isEqualTo(1);
        assertThat(result.getUserLowId()).isEqualTo(7L);
        assertThat(result.getUserHighId()).isEqualTo(20L);
        verify(chatConversationMapper).selectNormalConversation(7L, 20L);
        verify(chatConversationMapper, never()).insertNormalConversationIfAbsent(any());

        ArgumentCaptor<ChatConversationMember> captor =
                ArgumentCaptor.forClass(ChatConversationMember.class);
        verify(chatConversationMapper, times(2)).insertMemberIfAbsent(captor.capture());
        List<ChatConversationMember> members = captor.getAllValues();
        assertThat(members).extracting(ChatConversationMember::getMemberKey)
                .containsExactlyInAnyOrder("USER:7", "USER:20");
        assertThat(members).extracting(ChatConversationMember::getUserId)
                .containsExactlyInAnyOrder(7L, 20L);
        assertThat(members).allMatch(member -> Integer.valueOf(1).equals(member.getMemberType()));
    }

    @Test
    void normalConversationCreatesAfterMissAndReadsItAgain() {
        SysUser buyer = user(20L, 2, 1);
        SysUser farmer = user(7L, 1, 1);
        when(sysUserMapper.selectCurrentUserById(20L)).thenReturn(buyer);
        when(sysUserMapper.selectCurrentUserById(7L)).thenReturn(farmer);
        ChatConversation created = conversation(11L, 1, 7L, 20L, null);
        when(chatConversationMapper.selectNormalConversation(7L, 20L))
                .thenReturn(null, created);
        when(chatConversationMapper.insertNormalConversationIfAbsent(any(ChatConversation.class)))
                .thenReturn(0);

        ChatConversationResponse result =
                service.getOrCreateNormalConversation(20L, 20L, 7L);

        assertThat(result.getId()).isEqualTo(11L);
        ArgumentCaptor<ChatConversation> captor =
                ArgumentCaptor.forClass(ChatConversation.class);
        verify(chatConversationMapper).insertNormalConversationIfAbsent(captor.capture());
        ChatConversation candidate = captor.getValue();
        assertThat(candidate.getConversationType()).isEqualTo(1);
        assertThat(candidate.getUserLowId()).isEqualTo(7L);
        assertThat(candidate.getUserHighId()).isEqualTo(20L);
        assertThat(candidate.getSupportUserId()).isNull();
        verify(chatConversationMapper, times(2)).selectNormalConversation(7L, 20L);
        verify(chatConversationMapper, times(2)).insertMemberIfAbsent(any());
    }

    @Test
    void differentUserPairsDoNotShareNormalConversation() {
        when(sysUserMapper.selectCurrentUserById(20L)).thenReturn(user(20L, 2, 1));
        when(sysUserMapper.selectCurrentUserById(7L)).thenReturn(user(7L, 1, 1));
        when(sysUserMapper.selectCurrentUserById(8L)).thenReturn(user(8L, 1, 1));
        when(chatConversationMapper.selectNormalConversation(7L, 20L))
                .thenReturn(conversation(11L, 1, 7L, 20L, null));
        when(chatConversationMapper.selectNormalConversation(8L, 20L))
                .thenReturn(null, conversation(12L, 1, 8L, 20L, null));

        ChatConversationResponse first =
                service.getOrCreateNormalConversation(20L, 20L, 7L);
        ChatConversationResponse second =
                service.getOrCreateNormalConversation(20L, 20L, 8L);

        assertThat(first.getId()).isEqualTo(11L);
        assertThat(second.getId()).isEqualTo(12L);
        ArgumentCaptor<ChatConversation> captor =
                ArgumentCaptor.forClass(ChatConversation.class);
        verify(chatConversationMapper).insertNormalConversationIfAbsent(captor.capture());
        assertThat(captor.getValue().getUserLowId()).isEqualTo(8L);
        assertThat(captor.getValue().getUserHighId()).isEqualTo(20L);
    }

    @Test
    void normalConversationRejectsSameUserAndNonParticipant() {
        assertThatThrownBy(() -> service.getOrCreateNormalConversation(20L, 20L, 20L))
                .isInstanceOf(ChatBusinessException.class)
                .hasMessage("普通会话双方不能为同一用户");
        assertThatThrownBy(() -> service.getOrCreateNormalConversation(99L, 20L, 7L))
                .isInstanceOf(ChatBusinessException.class)
                .hasMessage("无权访问该聊天会话")
                .satisfies(ex -> assertThat(((ChatBusinessException) ex).getCode())
                        .isEqualTo("CHAT_CONVERSATION_FORBIDDEN"));
        assertThatThrownBy(() -> service.getOrCreateNormalConversation(null, 20L, 7L))
                .isInstanceOf(ChatBusinessException.class)
                .hasMessage("当前用户ID必须为正整数");
        verifyNoInteractions(sysUserMapper, chatConversationMapper);
    }

    @Test
    void normalConversationRejectsDisabledOrWrongRoleUserWithoutWriting() {
        when(sysUserMapper.selectCurrentUserById(20L)).thenReturn(user(20L, 2, 1));
        when(sysUserMapper.selectCurrentUserById(7L)).thenReturn(user(7L, 1, 0));

        assertThatThrownBy(() -> service.getOrCreateNormalConversation(20L, 20L, 7L))
                .isInstanceOf(ChatBusinessException.class)
                .hasMessage("会话用户不存在或不可用")
                .satisfies(ex -> assertThat(((ChatBusinessException) ex).getCode())
                        .isEqualTo("CHAT_USER_NOT_AVAILABLE"));
        verifyNoInteractions(chatConversationMapper);
    }

    @Test
    void supportConversationCreatesSharedAdminMemberAndKeepsUserMember() {
        SysUser user = user(20L, 2, 1);
        when(sysUserMapper.selectCurrentUserById(20L)).thenReturn(user);
        ChatConversation support = conversation(21L, 2, null, null, 20L);
        when(chatConversationMapper.selectSupportConversationByUserId(20L))
                .thenReturn(null, support);

        ChatConversationResponse result = service.getOrCreateSupportConversation(20L);

        assertThat(result.getId()).isEqualTo(21L);
        assertThat(result.getConversationType()).isEqualTo(2);
        assertThat(result.getSupportUserId()).isEqualTo(20L);
        ArgumentCaptor<ChatConversation> conversationCaptor =
                ArgumentCaptor.forClass(ChatConversation.class);
        verify(chatConversationMapper).insertSupportConversationIfAbsent(
                conversationCaptor.capture());
        assertThat(conversationCaptor.getValue().getConversationType()).isEqualTo(2);
        assertThat(conversationCaptor.getValue().getSupportUserId()).isEqualTo(20L);
        assertThat(conversationCaptor.getValue().getUserLowId()).isNull();
        assertThat(conversationCaptor.getValue().getUserHighId()).isNull();

        ArgumentCaptor<ChatConversationMember> memberCaptor =
                ArgumentCaptor.forClass(ChatConversationMember.class);
        verify(chatConversationMapper, times(2)).insertMemberIfAbsent(memberCaptor.capture());
        List<ChatConversationMember> members = memberCaptor.getAllValues();
        ChatConversationMember userMember = members.stream()
                .filter(member -> "USER:20".equals(member.getMemberKey()))
                .findFirst().orElse(null);
        ChatConversationMember adminMember = members.stream()
                .filter(member -> "ADMIN_SUPPORT".equals(member.getMemberKey()))
                .findFirst().orElse(null);
        assertThat(userMember).isNotNull();
        assertThat(userMember.getMemberType()).isEqualTo(1);
        assertThat(userMember.getUserId()).isEqualTo(20L);
        assertThat(adminMember).isNotNull();
        assertThat(adminMember.getMemberType()).isEqualTo(2);
        assertThat(adminMember.getUserId()).isNull();
        assertThat(adminMember.getConversationId()).isEqualTo(21L);
    }

    @Test
    void supportConversationReusesSameUserConversation() {
        when(sysUserMapper.selectCurrentUserById(20L)).thenReturn(user(20L, 2, 1));
        ChatConversation support = conversation(21L, 2, null, null, 20L);
        when(chatConversationMapper.selectSupportConversationByUserId(20L))
                .thenReturn(support);

        ChatConversationResponse result = service.getOrCreateSupportConversation(20L);

        assertThat(result.getId()).isEqualTo(21L);
        verify(chatConversationMapper, never()).insertSupportConversationIfAbsent(any());
        verify(chatConversationMapper, times(2)).insertMemberIfAbsent(any());
    }

    @Test
    void supportConversationsAreSeparateForDifferentOwners() {
        when(sysUserMapper.selectCurrentUserById(20L)).thenReturn(user(20L, 2, 1));
        when(sysUserMapper.selectCurrentUserById(21L)).thenReturn(user(21L, 1, 1));
        when(chatConversationMapper.selectSupportConversationByUserId(20L))
                .thenReturn(conversation(21L, 2, null, null, 20L));
        when(chatConversationMapper.selectSupportConversationByUserId(21L))
                .thenReturn(null, conversation(22L, 2, null, null, 21L));

        ChatConversationResponse first = service.getOrCreateSupportConversation(20L);
        ChatConversationResponse second = service.getOrCreateSupportConversation(21L);

        assertThat(first.getId()).isEqualTo(21L);
        assertThat(second.getId()).isEqualTo(22L);
        assertThat(first.getSupportUserId()).isEqualTo(20L);
        assertThat(second.getSupportUserId()).isEqualTo(21L);
        ArgumentCaptor<ChatConversation> captor =
                ArgumentCaptor.forClass(ChatConversation.class);
        verify(chatConversationMapper).insertSupportConversationIfAbsent(captor.capture());
        ChatConversation candidate = captor.getValue();
        assertThat(candidate.getConversationType()).isEqualTo(2);
        assertThat(candidate.getSupportUserId()).isEqualTo(21L);
        assertThat(candidate.getUserLowId()).isNull();
        assertThat(candidate.getUserHighId()).isNull();
        verify(chatConversationMapper).selectSupportConversationByUserId(20L);
        verify(chatConversationMapper, times(2)).selectSupportConversationByUserId(21L);
    }

    @Test
    void supportConversationRejectsAdminAndInactiveUsers() {
        when(sysUserMapper.selectCurrentUserById(1L)).thenReturn(user(1L, 3, 1));
        assertThatThrownBy(() -> service.getOrCreateSupportConversation(1L))
                .isInstanceOf(ChatBusinessException.class)
                .hasMessage("仅农户或采购商可以发起平台客服会话");

        when(sysUserMapper.selectCurrentUserById(20L)).thenReturn(user(20L, 2, 0));
        assertThatThrownBy(() -> service.getOrCreateSupportConversation(20L))
                .isInstanceOf(ChatBusinessException.class)
                .hasMessage("会话用户不存在或不可用");
        verifyNoInteractions(chatConversationMapper);
    }

    @Test
    void adminSupportConversationTargetsAnotherUsersSupportBoxWithoutCreatingOneForAdmin() {
        when(sysUserMapper.selectCurrentUserById(1L)).thenReturn(user(1L, 3, 1));
        when(sysUserMapper.selectCurrentUserById(9L)).thenReturn(user(9L, 1, 1));
        ChatConversation support = conversation(22L, 2, null, null, 9L);
        when(chatConversationMapper.selectSupportConversationByUserId(9L))
                .thenReturn(support);

        ChatConversationResponse result =
                service.getOrCreateSupportConversationForAdmin(1L, 9L);

        assertThat(result.getId()).isEqualTo(22L);
        verify(chatConversationMapper).selectSupportConversationByUserId(9L);
        verify(chatConversationMapper, never()).selectSupportConversationByUserId(1L);
        verify(chatConversationMapper, never()).insertSupportConversationIfAbsent(any());
    }

    @Test
    void nonAdminCannotUseAdminSupportCreation() {
        when(sysUserMapper.selectCurrentUserById(20L)).thenReturn(user(20L, 2, 1));

        assertThatThrownBy(() -> service.getOrCreateSupportConversationForAdmin(20L, 9L))
                .isInstanceOf(ChatBusinessException.class)
                .hasMessage("仅管理员可以联系农户或采购商")
                .satisfies(ex -> assertThat(((ChatBusinessException) ex).getCode())
                        .isEqualTo("CHAT_ROLE_NOT_ALLOWED"));
        verifyNoInteractions(chatConversationMapper);
    }

    @Test
    void adminSupportTargetMustBeOrdinaryUserAndAdminMustBeActive() {
        when(sysUserMapper.selectCurrentUserById(1L)).thenReturn(user(1L, 3, 1));
        when(sysUserMapper.selectCurrentUserById(5L)).thenReturn(user(5L, 3, 1));
        assertThatThrownBy(() -> service.getOrCreateSupportConversationForAdmin(1L, 5L))
                .isInstanceOf(ChatBusinessException.class)
                .hasMessage("会话用户不存在或不可用");

        when(sysUserMapper.selectCurrentUserById(6L)).thenReturn(user(6L, 3, 0));
        assertThatThrownBy(() -> service.getOrCreateSupportConversationForAdmin(6L, 9L))
                .isInstanceOf(ChatBusinessException.class)
                .hasMessage("会话用户不存在或不可用");
        verifyNoInteractions(chatConversationMapper);
    }

    @Test
    void normalUserCanAccessOwnConversationButNotAnotherConversation() {
        when(sysUserMapper.selectCurrentUserById(20L)).thenReturn(user(20L, 2, 1));
        ChatConversation own = conversation(11L, 1, 7L, 20L, null);
        when(chatConversationMapper.selectConversationById(11L)).thenReturn(own);
        when(chatConversationMapper.countUserMember(11L, 20L)).thenReturn(1);
        when(chatConversationMapper.selectConversationById(12L))
                .thenReturn(conversation(12L, 1, 8L, 20L, null));
        when(chatConversationMapper.countUserMember(12L, 20L)).thenReturn(0);

        assertThat(service.getAccessibleConversation(20L, 11L).getId()).isEqualTo(11L);
        assertThatThrownBy(() -> service.getAccessibleConversation(20L, 12L))
                .isInstanceOf(ChatBusinessException.class)
                .hasMessage("无权访问该聊天会话");
    }

    @Test
    void adminCanAccessOnlySupportConversationWithSharedAdminMember() {
        when(sysUserMapper.selectCurrentUserById(1L)).thenReturn(user(1L, 3, 1));
        ChatConversation support = conversation(21L, 2, null, null, 20L);
        when(chatConversationMapper.selectConversationById(21L)).thenReturn(support);
        when(chatConversationMapper.countAdminSupportMember(21L)).thenReturn(1);
        ChatConversation normal = conversation(11L, 1, 7L, 20L, null);
        when(chatConversationMapper.selectConversationById(11L)).thenReturn(normal);

        assertThat(service.getAccessibleConversation(1L, 21L).getId()).isEqualTo(21L);
        assertThatThrownBy(() -> service.getAccessibleConversation(1L, 11L))
                .isInstanceOf(ChatBusinessException.class)
                .hasMessage("无权访问该聊天会话");
        verify(chatConversationMapper, never()).countAdminSupportMember(11L);
    }

    @Test
    void missingConversationAndDisabledCurrentUserAreRejected() {
        when(sysUserMapper.selectCurrentUserById(20L)).thenReturn(user(20L, 2, 1));
        when(chatConversationMapper.selectConversationById(404L)).thenReturn(null);
        assertThatThrownBy(() -> service.getAccessibleConversation(20L, 404L))
                .isInstanceOf(ChatBusinessException.class)
                .hasMessage("聊天会话不存在")
                .satisfies(ex -> assertThat(((ChatBusinessException) ex).getCode())
                        .isEqualTo("CHAT_CONVERSATION_NOT_FOUND"));

        when(sysUserMapper.selectCurrentUserById(21L)).thenReturn(user(21L, 2, 0));
        assertThatThrownBy(() -> service.getAccessibleConversation(21L, 11L))
                .isInstanceOf(ChatBusinessException.class)
                .hasMessage("会话用户不存在或不可用");
        verify(chatConversationMapper, never()).selectConversationById(11L);
    }

    @Test
    void conversationCreationMethodsUseReadCommittedTransactions() throws Exception {
        assertReadCommittedTransaction("getOrCreateNormalConversation",
                Long.class, Long.class, Long.class);
        assertReadCommittedTransaction("getOrCreateSupportConversation", Long.class);
        assertReadCommittedTransaction("getOrCreateSupportConversationForAdmin",
                Long.class, Long.class);
    }

    private void assertReadCommittedTransaction(String methodName, Class<?>... parameterTypes)
            throws Exception {
        Method method = ChatConversationServiceImpl.class.getMethod(methodName, parameterTypes);
        Transactional transactional = method.getAnnotation(Transactional.class);
        assertThat(transactional).as(methodName + " transaction").isNotNull();
        assertThat(transactional.isolation()).isEqualTo(Isolation.READ_COMMITTED);
    }

    private SysUser user(Long id, int role, int status) {
        SysUser user = new SysUser();
        user.setId(id);
        user.setRole(role);
        user.setStatus(status);
        return user;
    }

    private ChatConversation conversation(Long id, int type, Long userLowId, Long userHighId,
                                          Long supportUserId) {
        ChatConversation conversation = new ChatConversation();
        conversation.setId(id);
        conversation.setConversationType(type);
        conversation.setUserLowId(userLowId);
        conversation.setUserHighId(userHighId);
        conversation.setSupportUserId(supportUserId);
        return conversation;
    }
}
