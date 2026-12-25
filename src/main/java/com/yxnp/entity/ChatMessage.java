package com.yxnp.entity;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * 长期聊天消息，对应 chat_message 表。
 *
 * <p>senderId 是服务端确认后的真实发送者用户 ID：管理员回复时必须保存实际操作的
 * 管理员 ID。商品卡片字段是发送时快照，不依赖商品后续上下架状态。</p>
 */
public class ChatMessage {

    public static final String MESSAGE_TYPE_TEXT = "TEXT";

    /** 新消息统一使用的商品卡片类型。 */
    public static final String MESSAGE_TYPE_PRODUCT_CARD = "PRODUCT_CARD";

    /** 早期建表草案保留的兼容常量，历史数据及会话摘要仍识别该值。 */
    public static final String MESSAGE_TYPE_SUPPLY_CARD = "SUPPLY_CARD";

    /** 发送者角色快照：1-农户，2-采购商，3-管理员。 */
    public static final int SENDER_ROLE_FARMER = 1;

    public static final int SENDER_ROLE_BUYER = 2;

    public static final int SENDER_ROLE_ADMIN = 3;

    private Long id;

    private Long conversationId;

    private Long senderId;

    private Integer senderRole;

    private String messageType;

    private String content;

    private Long supplyInfoId;

    private String supplyName;

    private String supplyImageUrl;

    private BigDecimal supplyPrice;

    private String supplyUnit;

    private String supplyOrigin;

    private String supplyCategoryName;

    private String supplyDescription;

    /** 旧咨询迁移映射：旧 consult_message.id；非迁移消息为空。 */
    private Long legacyConsultMessageId;

    /** 旧咨询迁移映射类型：INITIAL 或 REPLY；非迁移消息为空。 */
    private String legacyMessageKind;

    private LocalDateTime createTime;

    private LocalDateTime updateTime;

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public Long getConversationId() {
        return conversationId;
    }

    public void setConversationId(Long conversationId) {
        this.conversationId = conversationId;
    }

    public Long getSenderId() {
        return senderId;
    }

    public void setSenderId(Long senderId) {
        this.senderId = senderId;
    }

    public Integer getSenderRole() {
        return senderRole;
    }

    public void setSenderRole(Integer senderRole) {
        this.senderRole = senderRole;
    }

    public String getMessageType() {
        return messageType;
    }

    public void setMessageType(String messageType) {
        this.messageType = messageType;
    }

    public String getContent() {
        return content;
    }

    public void setContent(String content) {
        this.content = content;
    }

    public Long getSupplyInfoId() {
        return supplyInfoId;
    }

    public void setSupplyInfoId(Long supplyInfoId) {
        this.supplyInfoId = supplyInfoId;
    }

    public String getSupplyName() {
        return supplyName;
    }

    public void setSupplyName(String supplyName) {
        this.supplyName = supplyName;
    }

    public String getSupplyImageUrl() {
        return supplyImageUrl;
    }

    public void setSupplyImageUrl(String supplyImageUrl) {
        this.supplyImageUrl = supplyImageUrl;
    }

    public BigDecimal getSupplyPrice() {
        return supplyPrice;
    }

    public void setSupplyPrice(BigDecimal supplyPrice) {
        this.supplyPrice = supplyPrice;
    }

    public String getSupplyUnit() {
        return supplyUnit;
    }

    public void setSupplyUnit(String supplyUnit) {
        this.supplyUnit = supplyUnit;
    }

    public String getSupplyOrigin() {
        return supplyOrigin;
    }

    public void setSupplyOrigin(String supplyOrigin) {
        this.supplyOrigin = supplyOrigin;
    }

    public String getSupplyCategoryName() {
        return supplyCategoryName;
    }

    public void setSupplyCategoryName(String supplyCategoryName) {
        this.supplyCategoryName = supplyCategoryName;
    }

    public String getSupplyDescription() {
        return supplyDescription;
    }

    public void setSupplyDescription(String supplyDescription) {
        this.supplyDescription = supplyDescription;
    }

    public Long getLegacyConsultMessageId() {
        return legacyConsultMessageId;
    }

    public void setLegacyConsultMessageId(Long legacyConsultMessageId) {
        this.legacyConsultMessageId = legacyConsultMessageId;
    }

    public String getLegacyMessageKind() {
        return legacyMessageKind;
    }

    public void setLegacyMessageKind(String legacyMessageKind) {
        this.legacyMessageKind = legacyMessageKind;
    }

    public LocalDateTime getCreateTime() {
        return createTime;
    }

    public void setCreateTime(LocalDateTime createTime) {
        this.createTime = createTime;
    }

    public LocalDateTime getUpdateTime() {
        return updateTime;
    }

    public void setUpdateTime(LocalDateTime updateTime) {
        this.updateTime = updateTime;
    }
}
