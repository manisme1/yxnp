package com.yxnp.mapper;

import com.yxnp.dto.ConsultMessageResponse;
import com.yxnp.entity.ConsultMessage;
import java.util.List;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

/**
 * 咨询消息 Mapper。双方查询都必须带有当前用户的归属条件。
 */
@Mapper
public interface ConsultMessageMapper {

    int insertMessage(ConsultMessage message);

    ConsultMessageResponse selectBuyerMessageById(@Param("id") Long id,
                                                  @Param("senderId") Long senderId);

    ConsultMessageResponse selectFarmerMessageById(@Param("id") Long id,
                                                   @Param("receiverId") Long receiverId);

    List<ConsultMessageResponse> selectBuyerMessages(@Param("senderId") Long senderId,
                                                     @Param("offset") long offset,
                                                     @Param("pageSize") int pageSize);

    long countBuyerMessages(@Param("senderId") Long senderId);

    List<ConsultMessageResponse> selectFarmerMessages(@Param("receiverId") Long receiverId,
                                                      @Param("isRead") Integer isRead,
                                                      @Param("offset") long offset,
                                                      @Param("pageSize") int pageSize);

    long countFarmerMessages(@Param("receiverId") Long receiverId,
                             @Param("isRead") Integer isRead);

    int replyMessage(@Param("id") Long id, @Param("receiverId") Long receiverId,
                     @Param("replyContent") String replyContent);

    int markMessageRead(@Param("id") Long id, @Param("receiverId") Long receiverId);
}
