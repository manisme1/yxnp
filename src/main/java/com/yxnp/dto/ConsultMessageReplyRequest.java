package com.yxnp.dto;

/**
 * 农户回复咨询请求。
 */
public class ConsultMessageReplyRequest {

    private String content;

    public ConsultMessageReplyRequest() {
    }

    public ConsultMessageReplyRequest(String content) {
        this.content = content;
    }

    public String getContent() {
        return content;
    }

    public void setContent(String content) {
        this.content = content;
    }
}
