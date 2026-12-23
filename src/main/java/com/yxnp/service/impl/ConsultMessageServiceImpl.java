package com.yxnp.service.impl;

import com.yxnp.dto.ConsultMessageCreateRequest;
import com.yxnp.dto.ConsultMessagePageResponse;
import com.yxnp.dto.ConsultMessageReplyRequest;
import com.yxnp.dto.ConsultMessageResponse;
import com.yxnp.dto.SupplyInfoResponse;
import com.yxnp.entity.ConsultMessage;
import com.yxnp.exception.ConsultMessageBusinessException;
import com.yxnp.mapper.ConsultMessageMapper;
import com.yxnp.mapper.SupplyInfoMapper;
import com.yxnp.service.ConsultMessageService;
import java.util.Collections;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 咨询消息服务实现。发送人来自登录用户，接收人来自供应信息真实所属农户。
 */
@Service
public class ConsultMessageServiceImpl implements ConsultMessageService {

    private static final int MAX_PAGE_SIZE = 50;

    private static final int MAX_CONTENT_LENGTH = 1000;

    private final ConsultMessageMapper consultMessageMapper;

    private final SupplyInfoMapper supplyInfoMapper;

    public ConsultMessageServiceImpl(ConsultMessageMapper consultMessageMapper,
                                     SupplyInfoMapper supplyInfoMapper) {
        this.consultMessageMapper = consultMessageMapper;
        this.supplyInfoMapper = supplyInfoMapper;
    }

    @Override
    @Transactional
    public ConsultMessageResponse createMessage(Long senderId,
                                                ConsultMessageCreateRequest request) {
        validateUserId(senderId);
        if (request == null) {
            throw ConsultMessageBusinessException.invalidRequest("咨询消息请求不能为空");
        }
        validateSupplyInfoId(request.getSupplyInfoId());
        String content = validateContent(request.getContent(), "咨询内容");
        SupplyInfoResponse supply = supplyInfoMapper.selectBuyerSupplyById(
                request.getSupplyInfoId());
        if (supply == null || supply.getFarmerId() == null) {
            throw ConsultMessageBusinessException.supplyNotAvailable();
        }

        ConsultMessage message = new ConsultMessage();
        message.setSupplyInfoId(request.getSupplyInfoId());
        message.setSenderId(senderId);
        message.setReceiverId(supply.getFarmerId());
        message.setContent(content);
        int inserted = consultMessageMapper.insertMessage(message);
        if (inserted != 1 || message.getId() == null) {
            throw new IllegalStateException("咨询消息新增失败");
        }
        ConsultMessageResponse saved = consultMessageMapper.selectBuyerMessageById(
                message.getId(), senderId);
        if (saved == null) {
            throw new IllegalStateException("咨询消息新增后查询失败");
        }
        return saved;
    }

    @Override
    public ConsultMessagePageResponse getBuyerMessages(Long senderId, int page, int pageSize) {
        validateUserId(senderId);
        validatePage(page, pageSize);
        long total = consultMessageMapper.countBuyerMessages(senderId);
        if (total <= 0L) {
            return emptyPage(page, pageSize, total);
        }
        long offset = (long) (page - 1) * pageSize;
        if (offset >= total) {
            return emptyPage(page, pageSize, total);
        }
        List<ConsultMessageResponse> messages = consultMessageMapper.selectBuyerMessages(
                senderId, offset, pageSize);
        return toPage(messages, total, page, pageSize);
    }

    @Override
    public ConsultMessageResponse getBuyerMessageDetail(Long senderId, Long messageId) {
        validateUserId(senderId);
        validateMessageId(messageId);
        ConsultMessageResponse message = consultMessageMapper.selectBuyerMessageById(
                messageId, senderId);
        if (message == null) {
            throw ConsultMessageBusinessException.messageNotFound();
        }
        return message;
    }

    @Override
    public ConsultMessagePageResponse getFarmerMessages(Long receiverId, Integer isRead,
                                                       int page, int pageSize) {
        validateUserId(receiverId);
        validatePage(page, pageSize);
        validateReadFilter(isRead);
        long total = consultMessageMapper.countFarmerMessages(receiverId, isRead);
        if (total <= 0L) {
            return emptyPage(page, pageSize, total);
        }
        long offset = (long) (page - 1) * pageSize;
        if (offset >= total) {
            return emptyPage(page, pageSize, total);
        }
        List<ConsultMessageResponse> messages = consultMessageMapper.selectFarmerMessages(
                receiverId, isRead, offset, pageSize);
        return toPage(messages, total, page, pageSize);
    }

    @Override
    public ConsultMessageResponse getFarmerMessageDetail(Long receiverId, Long messageId) {
        validateUserId(receiverId);
        validateMessageId(messageId);
        ConsultMessageResponse message = consultMessageMapper.selectFarmerMessageById(
                messageId, receiverId);
        if (message == null) {
            throw ConsultMessageBusinessException.messageNotFound();
        }
        return message;
    }

    @Override
    @Transactional
    public ConsultMessageResponse replyMessage(Long receiverId, Long messageId,
                                              ConsultMessageReplyRequest request) {
        validateUserId(receiverId);
        validateMessageId(messageId);
        if (request == null) {
            throw ConsultMessageBusinessException.invalidRequest("咨询回复请求不能为空");
        }
        ConsultMessageResponse existing = consultMessageMapper.selectFarmerMessageById(
                messageId, receiverId);
        if (existing == null) {
            throw ConsultMessageBusinessException.messageNotFound();
        }
        if (existing.getReplyContent() != null) {
            throw ConsultMessageBusinessException.alreadyReplied();
        }
        String replyContent = validateContent(request.getContent(), "回复内容");
        int updated = consultMessageMapper.replyMessage(messageId, receiverId, replyContent);
        if (updated == 0) {
            // 已确认消息存在且属于当前农户；此时条件更新未命中只能是并发请求已写入回复。
            // 不再用普通 SELECT 回查，避免 REPEATABLE READ 快照仍显示“未回复”。
            throw ConsultMessageBusinessException.alreadyReplied();
        }
        if (updated != 1) {
            throw new IllegalStateException("咨询消息回复更新失败");
        }
        ConsultMessageResponse saved = consultMessageMapper.selectFarmerMessageById(
                messageId, receiverId);
        if (saved == null) {
            throw ConsultMessageBusinessException.messageNotFound();
        }
        return saved;
    }

    @Override
    @Transactional
    public ConsultMessageResponse markMessageRead(Long receiverId, Long messageId) {
        validateUserId(receiverId);
        validateMessageId(messageId);
        int updated = consultMessageMapper.markMessageRead(messageId, receiverId);
        if (updated == 0) {
            ConsultMessageResponse latest = consultMessageMapper.selectFarmerMessageById(
                    messageId, receiverId);
            if (latest == null) {
                throw ConsultMessageBusinessException.messageNotFound();
            }
            if (!Integer.valueOf(1).equals(latest.getIsRead())) {
                throw new IllegalStateException("咨询消息已读状态更新失败");
            }
            return latest;
        }
        if (updated != 1) {
            throw new IllegalStateException("咨询消息已读状态更新失败");
        }
        ConsultMessageResponse saved = consultMessageMapper.selectFarmerMessageById(
                messageId, receiverId);
        if (saved == null) {
            throw ConsultMessageBusinessException.messageNotFound();
        }
        return saved;
    }

    private void validateUserId(Long userId) {
        if (userId == null || userId.longValue() <= 0L) {
            throw ConsultMessageBusinessException.invalidRequest("用户ID必须大于0");
        }
    }

    private void validateMessageId(Long messageId) {
        if (messageId == null || messageId.longValue() <= 0L) {
            throw ConsultMessageBusinessException.invalidRequest("咨询消息ID必须大于0");
        }
    }

    private void validateSupplyInfoId(Long supplyInfoId) {
        if (supplyInfoId == null || supplyInfoId.longValue() <= 0L) {
            throw ConsultMessageBusinessException.invalidRequest("供应信息ID必须大于0");
        }
    }

    private void validatePage(int page, int pageSize) {
        if (page < 1) {
            throw ConsultMessageBusinessException.invalidRequest("页码必须大于等于1");
        }
        if (pageSize < 1 || pageSize > MAX_PAGE_SIZE) {
            throw ConsultMessageBusinessException.invalidRequest("每页条数必须在1到50之间");
        }
    }

    private void validateReadFilter(Integer isRead) {
        if (isRead != null && isRead.intValue() != 0 && isRead.intValue() != 1) {
            throw ConsultMessageBusinessException.invalidRequest("已读状态只能是0或1");
        }
    }

    private String validateContent(String content, String label) {
        if (content == null || content.trim().isEmpty()) {
            throw ConsultMessageBusinessException.invalidContent(label + "不能为空");
        }
        String normalized = content.trim();
        if (normalized.length() > MAX_CONTENT_LENGTH) {
            throw ConsultMessageBusinessException.invalidContent(label + "长度不能超过1000");
        }
        return normalized;
    }

    private ConsultMessagePageResponse toPage(List<ConsultMessageResponse> messages, long total,
                                              int page, int pageSize) {
        List<ConsultMessageResponse> safeMessages = messages == null
                ? Collections.<ConsultMessageResponse>emptyList() : messages;
        return new ConsultMessagePageResponse(safeMessages, total, page, pageSize);
    }

    private ConsultMessagePageResponse emptyPage(int page, int pageSize, long total) {
        return new ConsultMessagePageResponse(
                Collections.<ConsultMessageResponse>emptyList(), total, page, pageSize);
    }
}
