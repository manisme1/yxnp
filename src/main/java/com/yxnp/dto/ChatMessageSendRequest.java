package com.yxnp.dto;

/**
 * 文本消息发送请求。
 *
 * <p>请求只接收正文。发送者、发送者角色、消息类型和商品快照均由服务端确定，
 * 客户端即使提交同名字段也不会被绑定。</p>
 */
public class ChatMessageSendRequest {

    private String content;

    public String getContent() {
        return content;
    }

    public void setContent(String content) {
        this.content = content;
    }
}
