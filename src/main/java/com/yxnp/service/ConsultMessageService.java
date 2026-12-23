package com.yxnp.service;

import com.yxnp.dto.ConsultMessageCreateRequest;
import com.yxnp.dto.ConsultMessagePageResponse;
import com.yxnp.dto.ConsultMessageReplyRequest;
import com.yxnp.dto.ConsultMessageResponse;

/**
 * 咨询消息服务：采购商发送和查看自己的咨询，农户查看、回复并标记收到的咨询。
 */
public interface ConsultMessageService {

    ConsultMessageResponse createMessage(Long senderId, ConsultMessageCreateRequest request);

    ConsultMessagePageResponse getBuyerMessages(Long senderId, int page, int pageSize);

    ConsultMessageResponse getBuyerMessageDetail(Long senderId, Long messageId);

    ConsultMessagePageResponse getFarmerMessages(Long receiverId, Integer isRead,
                                                 int page, int pageSize);

    ConsultMessageResponse getFarmerMessageDetail(Long receiverId, Long messageId);

    ConsultMessageResponse replyMessage(Long receiverId, Long messageId,
                                        ConsultMessageReplyRequest request);

    ConsultMessageResponse markMessageRead(Long receiverId, Long messageId);
}
