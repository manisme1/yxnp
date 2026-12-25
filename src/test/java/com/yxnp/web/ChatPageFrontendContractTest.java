package com.yxnp.web;

import org.junit.jupiter.api.Test;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 不启动浏览器，检查三端聊天页面的静态资源引用、请求契约、预选流程和响应式开关。
 * 权限、实际接口行为和真实数据库场景由对应的后端自动化测试覆盖。
 */
class ChatPageFrontendContractTest {

    private static final String CHAT_JS = resource("/static/js/chat.js");
    private static final String CHAT_CSS = resource("/static/css/chat.css");
    private static final String CHAT_PANEL = resource("/templates/fragments/chat-panel.html");

    @Test
    void threeRolePagesShareRoleAwareChatPanel() {
        assertPageUsesChat("buyer", "buyer");
        assertPageUsesChat("farmer", "farmer");
        assertPageUsesChat("admin", "admin");

        assertThat(CHAT_PANEL).contains("th:fragment=\"chatPanel(role)\"")
                .contains("th:if=\"${role == 'farmer'}\"")
                .contains("th:if=\"${role == 'buyer'}\"")
                .contains("th:if=\"${role == 'admin'}\"");
        assertThat(compact(resource("/templates/admin/messages.html")))
                .contains("fragments/admin-layout");
    }

    @Test
    void conversationListUsesFilterAndPagingParameters() {
        String js = compact(CHAT_JS);
        assertThat(js).contains("requestJson('/api/chat/conversations?'+params.toString())")
                .contains("params.set('page',String(page))")
                .contains("params.set('pageSize',String(CONVERSATION_PAGE_SIZE))")
                .contains("params.set('unread','true')")
                .contains("params.set('unread','false')")
                .contains("loadConversations({page:state.conversationPage+1,append:true})");
        assertThat(CHAT_PANEL).contains("data-chat-filter=\"all\"")
                .contains("data-chat-filter=\"unread\"")
                .contains("data-chat-filter=\"read\"")
                .contains("id=\"chat-conversation-more\"");
    }

    @Test
    void messageHistoryTextAndReadUseExpectedRequestBodies() {
        String js = compact(CHAT_JS);
        assertThat(js).contains("'/messages?page='+olderPage+'&pageSize='+MESSAGE_PAGE_SIZE")
                .contains("/messages',{method:'POST',body:{content:text}}")
                .contains("method:'PUT',body:{lastReadMessageId:maxId}")
                .contains("varid=toPositiveId(message.id)")
                .contains("state.lastMarkedReadId=toPositiveId(data.lastReadMessageId)||maxId")
                .contains("conversation.unreadCount=Number(data.unreadCount)||0")
                .contains("countCharacters(text)>MAX_TEXT_LENGTH")
                .contains("state.sending");
        assertThat(CHAT_PANEL).contains("maxlength=\"1000\"", "chat-load-more", "chat-send-message");
    }

    @Test
    void productCardSendsOnlySupplyIdAndPreselectionNeverAutoSends() {
        String sendCard = compact(section(CHAT_JS,
                "async function sendPendingProductCard()", "function clearPickerMessage()"));
        assertThat(sendCard).contains("if(isAdmin||state.sending)")
                .contains("/product-cards',{method:'POST',body:{supplyInfoId:supply.supplyInfoId}}")
                .doesNotContain("supplyName")
                .doesNotContain("supplyPrice")
                .doesNotContain("supplyImageUrl")
                .doesNotContain("senderId");

        String preselection = compact(section(CHAT_JS,
                "async function openPreselectedSupplyFromQuery()", "async function refreshCurrentMessages()"));
        assertThat(preselection).contains("if(role!=='buyer')")
                .contains("requestJson('/api/buyer/supplies/'")
                .contains("requestJson('/api/chat/conversations/direct',{method:'POST',body:{targetUserId:farmerId}})")
                .contains("setPendingSupply(supply)")
                .contains("openConversation(conversationId,fallback)")
                .doesNotContain("/product-cards")
                .doesNotContain("sendPendingProductCard");
        assertThat(compact(resource("/static/js/buyer-supply-detail.js")))
                .contains("/buyer/messages?supplyId=");
        assertThat(compact(CHAT_PANEL)).contains("chat-preselected-send")
                .contains("发送商品卡片")
                .contains("预选不会自动发送");
    }

    @Test
    void adminInboxUsesSharedSupportEndpointsAndSupplyLookup() {
        String adminSupport = compact(section(CHAT_JS,
                "async function submitAdminSupport(event)", "function openAdminSupplyLookupDialog()"));
        assertThat(adminSupport).contains("requestJson('/api/admin/users/'")
                .contains("/api/admin/chat/support-conversations/users/")
                .contains("user.role");

        String lookup = compact(section(CHAT_JS,
                "async function submitAdminSupplyLookup(event)", "async function openPreselectedSupplyFromQuery()"));
        assertThat(lookup).contains("requestJson('/api/admin/supplies/'")
                .contains("toPositiveId(supply.farmerId)")
                .contains("/api/admin/chat/support-conversations/users/")
                .contains("openConversation(conversationId,fallback)");

        assertThat(compact(CHAT_JS))
                .contains("requestJson('/api/chat/conversations/support',{method:'POST'})");
        assertThat(CHAT_PANEL).contains("th:if=\"${role != 'admin'}\" class=\"chat-composer-toolbar\"");
    }

    @Test
    void productImageUsesContainFallbackAndMobileCanSwitchPanes() {
        String js = compact(CHAT_JS);
        assertThat(js).contains("'chat-product-card-placeholder','暂无图片'")
                .contains("image.addEventListener('error'")
                .contains("placeholder.hidden=false")
                .contains("image.alt='商品图片：'+(message.supplyName||'商品')")
                .contains("message.supplyName||'未命名商品'")
                .contains("message.supplyOrigin||'未填写'")
                .contains("message.supplyCategoryName||'未分类'")
                .contains("message.supplyDescription||'暂无商品描述'");
        assertThat(compact(CHAT_CSS)).contains("grid-template-columns:300pxminmax(0,1fr)")
                .contains("object-fit:contain")
                .contains("aspect-ratio:4/3")
                .contains("@media(max-width:900px)")
                .contains(".chat-app.is-detail-open.chat-list-pane{display:none;}")
                .contains(".chat-app.is-detail-open.chat-detail-pane{display:flex;}")
                .contains(".chat-back-button{display:inline-flex");
        assertThat(js).contains("app.classList.add('is-detail-open')")
                .contains("app.classList.remove('is-detail-open')");
    }

    @Test
    void pollingIsLimitedToVisiblePageAndCleansUpOnLeave() {
        String js = compact(CHAT_JS);
        assertThat(js).contains("POLL_INTERVAL_MS=20000")
                .contains("if(state.pollTimer!==null||document.hidden)")
                .contains("state.pollTimer=window.setInterval")
                .contains("window.clearInterval(state.pollTimer)")
                .contains("document.addEventListener('visibilitychange'")
                .contains("if(document.hidden){stopPolling();}")
                .contains("window.addEventListener('pagehide',stopPolling)")
                .contains("window.addEventListener('beforeunload',stopPolling)");
        assertThat(js).doesNotContain("WebSocket").doesNotContain("EventSource");
    }

    private static void assertPageUsesChat(String role, String folder) {
        String page = resource("/templates/" + folder + "/messages.html");
        String compactPage = compact(page);
        assertThat(compactPage).contains("/css/chat.css")
                .contains("/js/chat.js")
                .contains("fragments/chat-panel::chatPanel('" + role + "')")
                .doesNotContain("/js/buyer-messages.js")
                .doesNotContain("/js/farmer-messages.js")
                .doesNotContain("/js/admin-supplies.js");
    }

    private static String compact(String source) {
        return source.replaceAll("\\s+", "");
    }

    private static String section(String source, String startMarker, String endMarker) {
        int start = source.indexOf(startMarker);
        assertThat(start).as("start marker: %s", startMarker).isGreaterThanOrEqualTo(0);
        int end = source.indexOf(endMarker, start + startMarker.length());
        assertThat(end).as("end marker after start: %s", endMarker)
                .isGreaterThan(start);
        return source.substring(start, end);
    }

    private static String resource(String path) {
        try (InputStream input = ChatPageFrontendContractTest.class.getResourceAsStream(path)) {
            assertThat(input).as("classpath resource: %s", path).isNotNull();
            ByteArrayOutputStream output = new ByteArrayOutputStream();
            byte[] buffer = new byte[4096];
            int read;
            while ((read = input.read(buffer)) != -1) {
                output.write(buffer, 0, read);
            }
            return new String(output.toByteArray(), StandardCharsets.UTF_8);
        } catch (IOException error) {
            throw new IllegalStateException("读取前端测试资源失败: " + path, error);
        }
    }
}
