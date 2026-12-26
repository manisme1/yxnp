package com.yxnp.web;

import org.junit.jupiter.api.Test;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 不启动浏览器，检查全局未读数量、三端侧边栏徽标与聊天高度的前端契约。
 */
class UnreadCountFrontendContractTest {

    private static final String COMMON_JS = compact(resource("/static/js/common.js"));
    private static final String FARMER_HOME_JS =
            compact(resource("/static/js/farmer-home.js"));
    private static final String CHAT_JS = compact(resource("/static/js/chat.js"));
    private static final String FARMER_LAYOUT =
            compact(resource("/templates/fragments/farmer-layout.html"));
    private static final String BUYER_LAYOUT =
            compact(resource("/templates/fragments/buyer-layout.html"));
    private static final String ADMIN_LAYOUT =
            compact(resource("/templates/fragments/admin-layout.html"));
    private static final String PORTAL_LAYOUT_CSS =
            compact(resource("/static/css/portal-layout.css"));
    private static final String ADMIN_LAYOUT_CSS =
            compact(resource("/static/css/admin-layout.css"));
    private static final String CHAT_CSS = compact(resource("/static/css/chat.css"));

    @Test
    void commonUnreadBadgeIsOptInAndFormatsHiddenNumberAndOverflow() {
        assertThat(COMMON_JS)
                .contains("asyncfunctionrefreshUnreadCount()")
                .contains("functionhasUnreadBadge(){returnBoolean(document.querySelector('[data-unread-badge]'));}")
                .contains("if(!hasUnreadBadge()){returnnull;}")
                .contains("requestJson('/api/chat/unread-count')")
                .contains("typeofcount!=='number'||!Number.isFinite(count)||count<0")
                .contains("requestVersion!==unreadRequestVersion")
                .contains("functionunreadBadgeText(value)")
                .contains("count<=0")
                .contains("return'';")
                .contains("count>99?'99+':String(count)")
                .contains("badge.textContent=text")
                .contains("badge.hidden=text===''")
                .contains("refreshUnreadCount:refreshUnreadCount")
                .contains("initializeUnreadBadge();")
                .doesNotContain("innerHTML");
    }

    @Test
    void ordinaryPagesRequestOnceThenPollEveryTwentySeconds() {
        String badgeInit = section(COMMON_JS,
                "functioninitializeUnreadBadge(){", "window.Yxnp={");
        assertThat(badgeInit)
                .contains("if(unreadBadgeInitialized||!hasUnreadBadge()){return;}")
                .contains("unreadBadgeInitialized=true;")
                .contains("if(!hasChatComponent()){"
                        + "document.addEventListener('visibilitychange',handleUnreadVisibilityChange);"
                        + "startUnreadPolling();}")
                .contains("refreshUnreadCount();");
        String polling = section(COMMON_JS,
                "functionstartUnreadPolling(){", "asyncfunctionrefreshUnreadCount(){");
        assertThat(polling)
                .contains("unreadPollTimer=window.setInterval(function(){"
                        + "if(!document.hidden){refreshUnreadCount();refreshBusinessBadges();}"
                        + "},UNREAD_POLL_INTERVAL_MS);");
        assertThat(COMMON_JS).contains("varUNREAD_POLL_INTERVAL_MS=20000;");
    }

    @Test
    void ordinaryPagesPauseWhenHiddenAndRefreshImmediatelyWhenVisible() {
        String visibility = section(COMMON_JS,
                "functionhandleUnreadVisibilityChange(){", "functioninitializeUnreadBadge(){");
        assertThat(visibility)
                .contains("if(document.hidden){stopUnreadPolling();return;}")
                .contains("refreshUnreadCount();startUnreadPolling();");
        assertThat(COMMON_JS)
                .contains("functionstopUnreadPolling(){if(unreadPollTimer!==null){"
                        + "window.clearInterval(unreadPollTimer);unreadPollTimer=null;}}");
    }

    @Test
    void unreadPollingRequiresABadgeAndDoesNotRunBesideChatPolling() {
        String polling = section(COMMON_JS,
                "functionstartUnreadPolling(){", "asyncfunctionrefreshUnreadCount(){");
        assertThat(polling)
                .contains("if(unreadPollTimer!==null||document.hidden||hasChatComponent()"
                        + "||!hasUnreadBadge()){return;}")
                .contains("if(!document.hidden){refreshUnreadCount();refreshBusinessBadges();}");
        assertThat(COMMON_JS)
                .contains("functionhasChatComponent(){"
                        + "returnBoolean(document.getElementById('chat-app'));}")
                .contains("functioninitializeUnreadBadge(){"
                        + "if(unreadBadgeInitialized||!hasUnreadBadge()){return;}");
    }

    @Test
    void unreadBadgeInitializationIsIdempotentAndKeepsOneTimer() {
        assertThat(COMMON_JS)
                .contains("varunreadPollTimer=null;")
                .contains("varunreadBadgeInitialized=false;")
                .contains("unreadBadgeInitialized=true;")
                .contains("if(unreadPollTimer!==null||document.hidden||hasChatComponent()"
                        + "||!hasUnreadBadge()){return;}")
                .contains("window.clearInterval(unreadPollTimer);unreadPollTimer=null;");
        assertThat(occurrences(COMMON_JS, "window.setInterval")).isEqualTo(1);
        assertThat(occurrences(COMMON_JS, "setInterval")).isEqualTo(1);
        assertThat(occurrences(COMMON_JS,
                "document.addEventListener('visibilitychange',")).isEqualTo(1);
    }

    @Test
    void failedUnreadRefreshHidesStaleBadgeWithoutClearingANewerRequest() {
        String refresh = section(COMMON_JS,
                "asyncfunctionrefreshUnreadCount(){", "functionhandleUnreadVisibilityChange(){");
        assertThat(refresh)
                .contains("if(typeofcount!=='number'||!Number.isFinite(count)||count<0"
                        + "||requestVersion!==unreadRequestVersion){"
                        + "if(requestVersion===unreadRequestVersion){applyUnreadBadgeCount(null);}"
                        + "returnnull;}")
                .contains("}catch(ignored){if(requestVersion===unreadRequestVersion){"
                        + "applyUnreadBadgeCount(null);}returnnull;}");
    }

    @Test
    void chatPollRefreshesUnreadCountOnceAndLeavesReadRefreshImmediate() {
        String markRead = section(CHAT_JS,
                "asyncfunctionmarkReadIfNeeded(conversationId,silent)",
                "asyncfunctionloadMessages(options)");
        assertThat(markRead)
                .contains("awaitui.refreshUnreadCount();returntrue;")
                .contains("returnfalse;");
        String loadMessages = section(CHAT_JS,
                "asyncfunctionloadMessages(options){", "asyncfunctionopenConversation(");
        assertThat(loadMessages)
                .contains("varunreadRefreshed=false;")
                .contains("unreadRefreshed=awaitmarkReadIfNeeded(conversationId,options.silent===true);")
                .contains("returnunreadRefreshed;");
        String pollNow = section(CHAT_JS,
                "asyncfunctionpollNow(){", "functionstartPolling(){");
        assertThat(pollNow)
                .contains("varunreadRefreshed=false;")
                .contains("unreadRefreshed=awaitloadMessages({silent:true});")
                .contains("if(!unreadRefreshed&&typeofui.refreshUnreadCount==='function'){"
                        + "awaitui.refreshUnreadCount();}");
        assertThat(occurrences(pollNow, "ui.refreshUnreadCount()")).isEqualTo(1);
    }

    @Test
    void chatPageKeepsItsSinglePollingTimerAndVisibilityCleanup() {
        assertThat(CHAT_JS)
                .contains("POLL_INTERVAL_MS=20000")
                .contains("state.pollTimer=window.setInterval(function(){pollNow();},POLL_INTERVAL_MS);")
                .contains("window.clearInterval(state.pollTimer);state.pollTimer=null;")
                .contains("document.addEventListener('visibilitychange',function(){"
                        + "if(document.hidden){stopPolling();}else{pollNow();startPolling();}});")
                .contains("window.addEventListener('pagehide',stopPolling);")
                .contains("window.addEventListener('beforeunload',stopPolling);")
                .doesNotContain("setInterval(ui.refreshUnreadCount")
                .doesNotContain("setInterval(refreshUnreadCount");
        assertThat(occurrences(CHAT_JS, "window.setInterval")).isEqualTo(1);
        assertThat(occurrences(CHAT_JS, "setInterval")).isEqualTo(1);
    }

    @Test
    void farmerHomeUsesGlobalChatUnreadCountAndKeepsPerCardFallback() {
        assertThat(FARMER_HOME_JS)
                .contains("ui.requestJson('/api/chat/unread-count')")
                .contains("functionunreadOf(body)")
                .contains("data.unreadCount")
                .contains("name==='unreadMessage'?unreadOf(result.value):totalOf(result.value)")
                .contains("return'—'")
                .contains("Promise.allSettled")
                .contains("result.status!=='fulfilled'")
                .contains("ui.showError(firstError,'部分业务概览加载失败，请稍后重试。')")
                .doesNotContain("/api/farmer/consult-messages")
                .doesNotContain("Promise.all(");
    }

    @Test
    void allSidebarsShowTheSharedUnreadBadgeOnTheirMessagesNavigation() {
        String messagesLink = section(FARMER_LAYOUT,
                "th:href=\"@{/farmer/messages}\"", "th:href=\"@{/farmer/profile}\"");
        assertThat(messagesLink)
                .contains("咨询消息<spanclass=\"portal-nav-badge\"data-unread-badgehidden></span></a>");
        String buyerMessagesLink = section(BUYER_LAYOUT,
                "th:href=\"@{/buyer/messages}\"", "th:href=\"@{/buyer/profile}\"");
        assertThat(buyerMessagesLink)
                .contains("咨询消息<spanclass=\"portal-nav-badge\"data-unread-badgehidden></span></a>");
        String adminMessagesLink = section(ADMIN_LAYOUT,
                "th:href=\"@{/admin/messages}\"", "th:href=\"@{/admin/statistics}\"");
        assertThat(adminMessagesLink)
                .contains("客服消息<spanclass=\"portal-nav-badge\"data-unread-badgehidden></span></a>");
        assertThat(FARMER_LAYOUT + BUYER_LAYOUT + ADMIN_LAYOUT)
                .contains("th:fragment=\"sidebar(activeNav)\"")
                .contains("data-unread-badge");
        assertThat(PORTAL_LAYOUT_CSS)
                .contains(".portal-nav-badge{")
                .contains("margin-left:auto;")
                .contains(".portal-nav-badge[hidden]{display:none;}");
        assertThat(ADMIN_LAYOUT_CSS)
                .contains(".portal-nav-badge{")
                .contains("margin-left:auto;")
                .contains(".portal-nav-badge[hidden]{display:none;}");
    }

    @Test
    void successfulReadRefreshesUnreadCountWithoutAddingAnotherPollingTimer() {
        String markRead = section(CHAT_JS,
                "asyncfunctionmarkReadIfNeeded(conversationId,silent)",
                "asyncfunctionloadMessages(options)");
        assertThat(markRead)
                .contains("conversation.unreadCount=Number(data.unreadCount)||0")
                .contains("typeofui.refreshUnreadCount==='function'")
                .contains("awaitui.refreshUnreadCount();")
                .doesNotContain("setInterval");
        assertThat(CHAT_JS)
                .contains("POLL_INTERVAL_MS=20000")
                .contains("state.pollTimer=window.setInterval")
                .contains("window.clearInterval(state.pollTimer)")
                .contains("if(state.pollTimer!==null||document.hidden)")
                .doesNotContain("setInterval(ui.refreshUnreadCount")
                .doesNotContain("setInterval(refreshUnreadCount");
    }

    @Test
    void chatPanelHeightIsIncreasedForDesktopAndKeepsUsableNarrowScreens() {
        assertThat(CHAT_CSS)
                .contains("height:680px;height:clamp(580px,calc(100vh-220px),880px);")
                .contains("@media(max-width:900px){.chat-app{grid-template-columns:minmax(0,1fr);"
                        + "height:600px;height:clamp(520px,calc(100vh-220px),760px);"
                        + "min-height:520px;max-height:760px;}")
                .contains("@media(max-width:640px){")
                .contains(".chat-app{border-radius:14px;height:calc(100vh-230px);"
                        + "min-height:480px;max-height:640px;}")
                .contains(".chat-composer-form{align-items:stretch;}")
                .contains(".chat-composer-footer{display:none;}")
                .contains(".chat-send-button{min-width:64px;min-height:52px;}");
    }

    private static int occurrences(String source, String token) {
        int count = 0;
        int index = 0;
        while ((index = source.indexOf(token, index)) >= 0) {
            count++;
            index += token.length();
        }
        return count;
    }

    private static String section(String source, String startMarker, String endMarker) {
        int start = source.indexOf(startMarker);
        assertThat(start).as("start marker: %s", startMarker).isGreaterThanOrEqualTo(0);
        int end = source.indexOf(endMarker, start + startMarker.length());
        assertThat(end).as("end marker after start: %s", endMarker).isGreaterThan(start);
        return source.substring(start, end);
    }

    private static String compact(String source) {
        return source.replaceAll("\\s+", "");
    }

    private static String resource(String path) {
        try (InputStream input = UnreadCountFrontendContractTest.class.getResourceAsStream(path)) {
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
