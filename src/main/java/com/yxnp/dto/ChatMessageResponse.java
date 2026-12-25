package com.yxnp.dto;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * 聊天消息响应。商品快照字段为后续商品卡片能力保留，本阶段均为空。
 */
public class ChatMessageResponse {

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

    private LocalDateTime createTime;

    /** 是否为当前登录用户发送，当前用户由服务端会话传入。 */
    private boolean mine;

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

    public LocalDateTime getCreateTime() {
        return createTime;
    }

    public void setCreateTime(LocalDateTime createTime) {
        this.createTime = createTime;
    }

    public boolean isMine() {
        return mine;
    }

    public void setMine(boolean mine) {
        this.mine = mine;
    }
}
