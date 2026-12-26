(function () {
    'use strict';

    var app = document.getElementById('chat-app');
    if (!app || !window.Yxnp) {
        return;
    }

    var ui = window.Yxnp;
    var role = app.getAttribute('data-chat-role') || '';
    var isAdmin = role === 'admin';
    var CONVERSATION_PAGE_SIZE = 20;
    var MESSAGE_PAGE_SIZE = 30;
    var PICKER_PAGE_SIZE = 10;
    var MAX_TEXT_LENGTH = 1000;
    var POLL_INTERVAL_MS = 20000;

    function byId(id) {
        return document.getElementById(id);
    }

    var el = {
        pageMessage: byId('page-message'),
        conversationList: byId('chat-conversation-list'),
        conversationLoading: byId('chat-conversation-loading'),
        conversationEmpty: byId('chat-conversation-empty'),
        conversationMore: byId('chat-conversation-more'),
        conversationCount: byId('chat-conversation-count'),
        refreshConversations: byId('chat-refresh-conversations'),
        activeTitle: byId('chat-active-title'),
        activeSubtitle: byId('chat-active-subtitle'),
        refreshMessages: byId('chat-refresh-messages'),
        backButton: byId('chat-back-button'),
        messageScroll: byId('chat-message-scroll'),
        messageList: byId('chat-message-list'),
        messageLoading: byId('chat-message-loading'),
        noConversation: byId('chat-no-conversation'),
        historyInfo: byId('chat-history-info'),
        loadMore: byId('chat-load-more'),
        composerArea: byId('chat-composer-area'),
        composerForm: byId('chat-composer-form'),
        textInput: byId('chat-text-input'),
        sendButton: byId('chat-send-message'),
        characterCount: byId('chat-character-count'),
        preselected: byId('chat-preselected'),
        preselectedName: byId('chat-preselected-name'),
        preselectedMeta: byId('chat-preselected-meta'),
        preselectedSend: byId('chat-preselected-send'),
        preselectedClear: byId('chat-preselected-clear'),
        pickerButton: byId('chat-product-picker-button'),
        pickerHint: byId('chat-product-picker-hint'),
        pickerDialog: byId('chat-supply-picker-dialog'),
        pickerClose: byId('chat-supply-picker-close'),
        pickerMessage: byId('chat-supply-picker-message'),
        pickerList: byId('chat-supply-picker-list'),
        pickerEmpty: byId('chat-supply-picker-empty'),
        pickerPrev: byId('chat-supply-picker-prev'),
        pickerNext: byId('chat-supply-picker-next'),
        pickerPage: byId('chat-supply-picker-page'),
        contactSupport: byId('chat-contact-support-button'),
        openSupportDialog: byId('chat-open-support-dialog'),
        newSupportDialog: byId('chat-new-support-dialog'),
        newSupportForm: byId('chat-new-support-form'),
        newSupportUserId: byId('chat-new-support-user-id'),
        newSupportMessage: byId('chat-new-support-message'),
        newSupportSubmit: byId('chat-new-support-submit'),
        newSupportCancel: byId('chat-new-support-cancel'),
        openSupplyLookup: byId('chat-open-supply-lookup'),
        supplyLookupDialog: byId('chat-supply-lookup-dialog'),
        supplyLookupForm: byId('chat-supply-lookup-form'),
        supplyLookupId: byId('chat-supply-lookup-id'),
        supplyLookupMessage: byId('chat-supply-lookup-message'),
        supplyLookupPreview: byId('chat-supply-lookup-preview'),
        supplyLookupSubmit: byId('chat-supply-lookup-submit')
    };

    var state = {
        conversationFilter: 'all',
        conversationPage: 1,
        conversationTotal: 0,
        conversationTotalPages: 0,
        conversationLoaded: false,
        conversationLoading: false,
        conversationLoadSeq: 0,
        conversations: [],
        currentConversationId: null,
        currentConversation: null,
        messages: [],
        messageTotal: 0,
        messageLoaded: false,
        messageLoading: false,
        messageLoadingOlder: false,
        messageRequestSeq: 0,
        messageSignature: '',
        lastMarkedReadId: 0,
        sending: false,
        pendingSupply: null,
        supportOpening: false,
        supportAdminSaving: false,
        supplyLookupSaving: false,
        pickerPage: 1,
        pickerTotalPages: 0,
        pickerLoading: false,
        pollTimer: null,
        polling: false
    };

    function on(element, eventName, handler) {
        if (element) {
            element.addEventListener(eventName, handler);
        }
    }

    function createElement(tagName, className, text) {
        var element = document.createElement(tagName);
        if (className) {
            element.className = className;
        }
        if (text !== undefined && text !== null) {
            element.textContent = text;
        }
        return element;
    }

    function clearElement(element) {
        if (!element) {
            return;
        }
        while (element.firstChild) {
            element.removeChild(element.firstChild);
        }
    }

    function toPositiveId(value) {
        if (value === null || value === undefined || value === '') {
            return null;
        }
        var number = Number(value);
        if (!isFinite(number) || Math.floor(number) !== number || number <= 0) {
            return null;
        }
        return number;
    }

    function countCharacters(text) {
        if (typeof Array.from === 'function') {
            return Array.from(text || '').length;
        }
        return String(text || '').length;
    }

    function showPageMessage(text, tone) {
        ui.showMessage(el.pageMessage, text, tone);
    }

    function showElementMessage(target, text) {
        if (!target) {
            return;
        }
        ui.showMessage(target, text, 'error');
    }

    async function requestJson(url, options) {
        try {
            return await ui.requestJson(url, options);
        } catch (error) {
            if (error && error.status === 401) {
                window.location.assign('/login');
            }
            throw error;
        }
    }

    function formatTime(value) {
        if (!value) {
            return '';
        }
        var text = String(value).replace('T', ' ');
        return text.length > 16 ? text.slice(0, 16) : text;
    }

    function formatShortTime(value) {
        var text = formatTime(value);
        if (!text) {
            return '';
        }
        var year = String(new Date().getFullYear());
        if (text.slice(0, 4) === year) {
            return text.slice(5);
        }
        return text;
    }

    function formatAmount(value) {
        if (value === null || value === undefined || value === '') {
            return '';
        }
        var number = Number(value);
        return isFinite(number) ? number.toFixed(2) : String(value);
    }

    function priceUnitText(price, unit) {
        var amount = formatAmount(price);
        if (amount === '') {
            return '价格待定';
        }
        return '¥' + amount + (unit ? ' / ' + unit : '');
    }

    function displayName(conversation) {
        if (!conversation) {
            return '当前会话';
        }
        if (!isAdmin && Number(conversation.conversationType) === 2) {
            return '平台客服';
        }
        return conversation.peerDisplayName || conversation.peerUsername
            || (Number(conversation.conversationType) === 2 ? '平台客服' : '会话伙伴');
    }

    function peerRoleText(conversation) {
        if (!conversation) {
            return '';
        }
        if (isAdmin) {
            return ui.displayRoleName(conversation.peerRole);
        }
        return Number(conversation.conversationType) === 2 ? '客服' : '';
    }

    function conversationSubtitle(conversation) {
        if (!conversation) {
            return '正在加载会话信息…';
        }
        var parts = [];
        if (isAdmin) {
            parts.push('平台客服');
            parts.push(ui.displayRoleName(conversation.peerRole) || '用户');
        } else if (Number(conversation.conversationType) === 2) {
            parts.push('平台客服');
        } else {
            parts.push('普通会话');
        }
        if (Number(conversation.unreadCount) > 0) {
            parts.push('未读 ' + conversation.unreadCount + ' 条');
        } else {
            parts.push('已读');
        }
        return parts.join(' · ');
    }

    function findConversation(conversationId) {
        var id = toPositiveId(conversationId);
        if (!id) {
            return null;
        }
        for (var i = 0; i < state.conversations.length; i += 1) {
            if (Number(state.conversations[i].conversationId) === id) {
                return state.conversations[i];
            }
        }
        return null;
    }

    function isNormalConversation(conversation) {
        return Boolean(conversation) && Number(conversation.conversationType) === 1;
    }

    function updateConversationChrome() {
        var firstLoading = state.conversationLoading && state.conversations.length === 0;
        if (el.conversationLoading) {
            el.conversationLoading.hidden = !firstLoading;
        }
        if (el.conversationEmpty) {
            el.conversationEmpty.hidden = firstLoading || state.conversations.length > 0;
            if (!el.conversationEmpty.hidden) {
                if (state.conversationFilter === 'unread') {
                    el.conversationEmpty.textContent = '暂无未读会话。';
                } else if (state.conversationFilter === 'read') {
                    el.conversationEmpty.textContent = '暂无已读会话。';
                } else {
                    el.conversationEmpty.textContent = '暂无会话，可主动发起一次聊天。';
                }
            }
        }
        if (el.conversationCount) {
            el.conversationCount.textContent = state.conversationLoaded && state.conversationTotal > 0
                ? '共 ' + state.conversationTotal + ' 个' : '';
        }
        if (el.conversationMore) {
            var hasMore = state.conversationPage < state.conversationTotalPages;
            el.conversationMore.hidden = !hasMore;
            el.conversationMore.disabled = state.conversationLoading;
            el.conversationMore.textContent = state.conversationLoading ? '加载中…' : '加载更多会话';
        }
    }

    function buildConversationItem(conversation) {
        var row = createElement('div', 'chat-conversation-row');
        row.setAttribute('role', 'listitem');
        var button = createElement('button', 'chat-conversation-item');
        button.type = 'button';
        button.setAttribute('data-conversation-id', String(conversation.conversationId));
        if (Number(state.currentConversationId) === Number(conversation.conversationId)) {
            button.classList.add('is-active');
            button.setAttribute('aria-current', 'true');
        }

        var support = Number(conversation.conversationType) === 2;
        if (support) {
            button.classList.add('is-support');
        }
        var name = displayName(conversation);
        var avatar = createElement('span', 'chat-conversation-avatar', Array.from(name)[0] || '聊');
        avatar.setAttribute('aria-hidden', 'true');

        var main = createElement('span', 'chat-conversation-main');
        var top = createElement('span', 'chat-conversation-top');
        top.appendChild(createElement('span', 'chat-conversation-name', name));
        top.appendChild(createElement('span', 'chat-conversation-time',
            formatShortTime(conversation.latestMessageTime)));

        var snippet = createElement('span', 'chat-conversation-snippet',
            conversation.latestMessageSummary || '暂无消息，发一条开始沟通吧');
        var foot = createElement('span', 'chat-conversation-foot');
        var roleName = peerRoleText(conversation);
        foot.appendChild(roleName
            ? createElement('span', 'chat-conversation-role', roleName)
            : createElement('span', 'chat-conversation-role', support ? '客服' : '普通会话'));

        var unread = Number(conversation.unreadCount) || 0;
        if (unread > 0) {
            var badge = createElement('span', 'chat-unread-badge', unread > 99 ? '99+' : String(unread));
            badge.setAttribute('aria-label', '未读 ' + unread + ' 条');
            foot.appendChild(badge);
        }

        main.appendChild(top);
        main.appendChild(snippet);
        main.appendChild(foot);
        button.appendChild(avatar);
        button.appendChild(main);
        button.addEventListener('click', function () {
            openConversation(conversation.conversationId);
        });
        row.appendChild(button);
        return row;
    }

    function renderConversationList() {
        if (!el.conversationList) {
            return;
        }
        clearElement(el.conversationList);
        state.conversations.forEach(function (conversation) {
            el.conversationList.appendChild(buildConversationItem(conversation));
        });
        updateConversationChrome();
    }

    async function loadConversations(options) {
        options = options || {};
        var page = options.page || 1;
        var append = options.append === true;
        var silent = options.silent === true;
        var seq = ++state.conversationLoadSeq;
        state.conversationLoading = true;
        updateConversationChrome();

        try {
            var params = new URLSearchParams();
            params.set('page', String(page));
            params.set('pageSize', String(CONVERSATION_PAGE_SIZE));
            if (state.conversationFilter === 'unread') {
                params.set('unread', 'true');
            } else if (state.conversationFilter === 'read') {
                params.set('unread', 'false');
            }
            var body = await requestJson('/api/chat/conversations?' + params.toString());
            if (seq !== state.conversationLoadSeq) {
                return false;
            }
            var data = body.data || {};
            var records = Array.isArray(data.records) ? data.records : [];
            if (append) {
                var existingById = {};
                state.conversations.forEach(function (item) {
                    existingById[String(item.conversationId)] = item;
                });
                records.forEach(function (item) {
                    existingById[String(item.conversationId)] = item;
                });
                state.conversations = Object.keys(existingById).map(function (key) {
                    return existingById[key];
                });
            } else {
                state.conversations = records;
            }
            state.conversationPage = page;
            state.conversationTotal = Number(data.total) || 0;
            state.conversationTotalPages = Number(data.totalPages) || 0;
            state.conversationLoaded = true;
            var found = findConversation(state.currentConversationId);
            if (found && Number(state.currentConversationId) === Number(found.conversationId)) {
                state.currentConversation = found;
                updateActiveHeader();
            }
            renderConversationList();
            return true;
        } catch (error) {
            if (seq === state.conversationLoadSeq && !silent) {
                showPageMessage(error.message || '会话列表加载失败，请稍后重试。', 'error');
            }
            return false;
        } finally {
            if (seq === state.conversationLoadSeq) {
                state.conversationLoading = false;
                updateConversationChrome();
            }
        }
    }

    function setConversationFilter(filter) {
        if (filter !== 'all' && filter !== 'unread' && filter !== 'read') {
            return;
        }
        state.conversationFilter = filter;
        Array.prototype.forEach.call(document.querySelectorAll('[data-chat-filter]'), function (button) {
            var active = button.getAttribute('data-chat-filter') === filter;
            button.classList.toggle('is-active', active);
            button.setAttribute('aria-pressed', active ? 'true' : 'false');
        });
        state.conversationPage = 1;
        state.conversationTotal = 0;
        state.conversationTotalPages = 0;
        state.conversationLoaded = false;
        state.conversations = [];
        renderConversationList();
        loadConversations({page: 1});
    }

    async function loadMoreConversations() {
        if (state.conversationPage >= state.conversationTotalPages || state.conversationLoading) {
            return;
        }
        await loadConversations({page: state.conversationPage + 1, append: true});
    }

    function updateActiveHeader() {
        var active = toPositiveId(state.currentConversationId);
        if (!active) {
            if (el.activeTitle) {
                el.activeTitle.textContent = '请选择会话';
            }
            if (el.activeSubtitle) {
                el.activeSubtitle.textContent = '从左侧会话列表打开一段聊天';
            }
            if (el.refreshMessages) {
                el.refreshMessages.disabled = true;
            }
            if (el.composerArea) {
                el.composerArea.hidden = true;
            }
            return;
        }
        var conversation = state.currentConversation;
        if (el.activeTitle) {
            el.activeTitle.textContent = displayName(conversation);
        }
        if (el.activeSubtitle) {
            el.activeSubtitle.textContent = conversationSubtitle(conversation);
        }
        if (el.refreshMessages) {
            el.refreshMessages.disabled = false;
        }
        if (el.composerArea) {
            el.composerArea.hidden = false;
        }
    }

    function updateSendControls() {
        var active = Boolean(toPositiveId(state.currentConversationId));
        var value = el.textInput ? el.textInput.value : '';
        var characters = countCharacters(value);
        if (el.characterCount) {
            el.characterCount.textContent = characters + ' / ' + MAX_TEXT_LENGTH;
        }
        if (el.textInput) {
            el.textInput.disabled = !active || state.sending;
        }
        if (el.sendButton) {
            el.sendButton.disabled = !active || state.sending
                || value.trim() === '' || characters > MAX_TEXT_LENGTH;
        }
    }

    function updatePreselection() {
        if (!el.preselected) {
            return;
        }
        var normal = isNormalConversation(state.currentConversation);
        var show = Boolean(state.pendingSupply) && Boolean(state.currentConversationId) && normal;
        el.preselected.hidden = !show;
        if (el.preselectedSend) {
            el.preselectedSend.disabled = !show || state.sending;
        }
        if (el.preselectedClear) {
            el.preselectedClear.disabled = state.sending;
        }
        if (!show) {
            return;
        }
        var supply = state.pendingSupply;
        el.preselectedName.textContent = supply.productName || '已选商品';
        el.preselectedMeta.textContent = priceUnitText(supply.price, supply.unit)
            + (supply.origin ? ' · 产地 ' + supply.origin : '');
    }

    function updateComposerAvailability() {
        var active = Boolean(toPositiveId(state.currentConversationId));
        var normal = isNormalConversation(state.currentConversation);
        if (!active) {
            if (el.composerArea) {
                el.composerArea.hidden = true;
            }
            updateSendControls();
            updatePreselection();
            return;
        }
        if (el.composerArea) {
            el.composerArea.hidden = false;
        }
        if (el.pickerButton) {
            el.pickerButton.disabled = state.sending || !normal;
        }
        if (el.pickerHint) {
            el.pickerHint.textContent = normal
                ? '只发送商品信息 ID，商品快照由服务端生成。'
                : '平台客服会话仅支持文字消息。';
        }
        updateSendControls();
        updatePreselection();
    }

    function setSendingState(busy) {
        state.sending = busy;
        if (el.sendButton) {
            el.sendButton.textContent = busy ? '发送中…' : '发送';
        }
        updateComposerAvailability();
    }

    function mergeMessages(existing, incoming) {
        var byId = {};
        function add(list) {
            if (!Array.isArray(list)) {
                return;
            }
            list.forEach(function (message) {
                if (message && message.id !== null && message.id !== undefined) {
                    byId[String(message.id)] = message;
                }
            });
        }
        add(existing);
        add(incoming);
        var merged = Object.keys(byId).map(function (key) {
            return byId[key];
        });
        merged.sort(function (left, right) {
            var leftTime = left.createTime || '';
            var rightTime = right.createTime || '';
            if (leftTime < rightTime) {
                return -1;
            }
            if (leftTime > rightTime) {
                return 1;
            }
            return Number(left.id) - Number(right.id);
        });
        return merged;
    }

    function messageSignature() {
        return state.messages.map(function (message) {
            return String(message.id);
        }).join(',');
    }

    function updateMessageChrome() {
        var active = Boolean(toPositiveId(state.currentConversationId));
        var hasMore = active && state.messageLoaded
            && state.messages.length < state.messageTotal;
        if (el.loadMore) {
            el.loadMore.hidden = !hasMore;
            el.loadMore.disabled = state.messageLoading || state.messageLoadingOlder;
            el.loadMore.textContent = state.messageLoadingOlder ? '加载中…' : '加载更早消息';
        }
        if (el.historyInfo) {
            if (!active || !state.messageLoaded) {
                el.historyInfo.textContent = '';
            } else if (state.messageTotal <= 0) {
                el.historyInfo.textContent = '暂无历史消息';
            } else if (state.messages.length < state.messageTotal) {
                el.historyInfo.textContent = '已显示 ' + state.messages.length
                    + ' / 共 ' + state.messageTotal + ' 条消息';
            } else {
                el.historyInfo.textContent = '共 ' + state.messageTotal + ' 条消息';
            }
        }
    }

    function isNearBottom() {
        if (!el.messageScroll) {
            return true;
        }
        return el.messageScroll.scrollHeight - el.messageScroll.scrollTop
            - el.messageScroll.clientHeight < 90;
    }

    function scrollMessagesToBottom() {
        if (el.messageScroll) {
            el.messageScroll.scrollTop = el.messageScroll.scrollHeight;
        }
    }

    function renderProductCard(message) {
        var card = createElement('article', 'chat-product-card');
        var media = createElement('div', 'chat-product-card-media');
        var placeholder = createElement('div', 'chat-product-card-placeholder', '暂无图片');
        var image = document.createElement('img');
        image.className = 'chat-product-card-image';
        image.alt = '商品图片：' + (message.supplyName || '商品');
        image.loading = 'lazy';
        var imageUrl = typeof message.supplyImageUrl === 'string'
            ? message.supplyImageUrl.trim() : '';
        placeholder.hidden = imageUrl !== '';
        image.hidden = imageUrl === '';
        image.addEventListener('error', function () {
            image.hidden = true;
            placeholder.hidden = false;
        });
        if (imageUrl !== '') {
            image.src = imageUrl;
        }
        media.appendChild(image);
        media.appendChild(placeholder);

        var body = createElement('div', 'chat-product-card-body');
        body.appendChild(createElement('h3', 'chat-product-card-name',
            message.supplyName || '未命名商品'));
        body.appendChild(createElement('p', 'chat-product-card-price',
            priceUnitText(message.supplyPrice, message.supplyUnit)));

        var meta = createElement('dl', 'chat-product-card-meta');
        var origin = createElement('div');
        origin.appendChild(createElement('dt', '', '产地'));
        origin.appendChild(createElement('dd', '', message.supplyOrigin || '未填写'));
        var category = createElement('div');
        category.appendChild(createElement('dt', '', '分类'));
        category.appendChild(createElement('dd', '', message.supplyCategoryName || '未分类'));
        meta.appendChild(origin);
        meta.appendChild(category);
        body.appendChild(meta);
        body.appendChild(createElement('p', 'chat-product-card-description',
            message.supplyDescription || '暂无商品描述'));

        card.appendChild(media);
        card.appendChild(body);
        return card;
    }

    function buildMessageElement(message) {
        var mine = message.mine === true;
        var row = createElement('article', 'chat-message ' + (mine ? 'is-mine' : 'is-peer'));
        row.setAttribute('data-message-id', String(message.id));

        var meta = createElement('div', 'chat-message-meta');
        if (mine) {
            meta.appendChild(createElement('span', 'chat-mine-badge', '我'));
            if (isAdmin) {
                meta.appendChild(createElement('span', 'chat-message-author', '管理员'));
            }
        } else {
            meta.appendChild(createElement('span', 'chat-message-author',
                displayName(state.currentConversation)));
        }
        meta.appendChild(createElement('span', 'chat-message-time', formatTime(message.createTime)));
        row.appendChild(meta);

        var type = message.messageType || '';
        if (type === 'PRODUCT_CARD' || type === 'SUPPLY_CARD') {
            row.appendChild(renderProductCard(message));
        } else {
            row.appendChild(createElement('div', 'chat-message-bubble',
                message.content ? message.content : '（无文字内容）'));
        }
        return row;
    }

    function renderMessages(options) {
        options = options || {};
        var signature = messageSignature();
        if (!options.force && signature === state.messageSignature) {
            updateMessageChrome();
            return;
        }
        var previousHeight = el.messageScroll ? el.messageScroll.scrollHeight : 0;
        var previousTop = el.messageScroll ? el.messageScroll.scrollTop : 0;
        var nearBottom = isNearBottom();
        clearElement(el.messageList);
        state.messages.forEach(function (message) {
            el.messageList.appendChild(buildMessageElement(message));
        });
        if (state.messages.length === 0 && state.messageLoaded) {
            el.messageList.appendChild(createElement('p', 'chat-detail-loading',
                '还没有消息，发一条开始聊天吧。'));
        }
        state.messageSignature = signature;
        updateMessageChrome();
        if (options.preserveOlderScroll && el.messageScroll) {
            el.messageScroll.scrollTop = previousTop
                + (el.messageScroll.scrollHeight - previousHeight);
        } else if (options.scrollToBottom || nearBottom) {
            scrollMessagesToBottom();
        } else if (el.messageScroll) {
            el.messageScroll.scrollTop = previousTop;
        }
    }

    function addMessage(message) {
        if (!message || message.id === null || message.id === undefined) {
            return;
        }
        if (message.conversationId !== null && message.conversationId !== undefined
                && Number(message.conversationId) !== Number(state.currentConversationId)) {
            return;
        }
        state.messages = mergeMessages(state.messages, [message]);
        renderMessages({scrollToBottom: true});
    }

    async function markReadIfNeeded(conversationId, silent) {
        if (Number(conversationId) !== Number(state.currentConversationId)
                || state.messages.length === 0) {
            return false;
        }
        var maxId = 0;
        state.messages.forEach(function (message) {
            var id = toPositiveId(message.id);
            if (id && id > maxId) {
                maxId = id;
            }
        });
        if (maxId <= state.lastMarkedReadId) {
            return false;
        }
        try {
            var body = await requestJson('/api/chat/conversations/'
                + encodeURIComponent(conversationId) + '/read', {
                method: 'PUT',
                body: {lastReadMessageId: maxId}
            });
            if (Number(state.currentConversationId) !== Number(conversationId)) {
                return false;
            }
            var data = body.data || {};
            state.lastMarkedReadId = toPositiveId(data.lastReadMessageId) || maxId;
            var conversation = findConversation(conversationId);
            if (conversation) {
                conversation.lastReadMessageId = data.lastReadMessageId;
                conversation.unreadCount = Number(data.unreadCount) || 0;
                state.currentConversation = conversation;
                renderConversationList();
            }
            if (state.conversationFilter === 'unread' && state.currentConversationId) {
                await loadConversations({silent: true, page: 1});
            }
            updateActiveHeader();
            if (typeof ui.refreshUnreadCount === 'function') {
                await ui.refreshUnreadCount();
                return true;
            }
            return false;
        } catch (error) {
            if (!silent) {
                showPageMessage(error.message || '已读状态更新失败，请稍后重试。', 'error');
            }
            return false;
        }
    }

    async function loadMessages(options) {
        options = options || {};
        var conversationId = toPositiveId(state.currentConversationId);
        if (!conversationId) {
            return false;
        }
        var reset = options.reset === true;
        var olderPage = options.page && Number(options.page) > 1 ? Number(options.page) : 1;
        var seq = ++state.messageRequestSeq;
        var unreadRefreshed = false;
        state.messageLoading = true;
        if (reset) {
            if (el.messageLoading) {
                el.messageLoading.hidden = false;
            }
            clearElement(el.messageList);
        }
        updateMessageChrome();
        try {
            var body = await requestJson('/api/chat/conversations/'
                + encodeURIComponent(conversationId) + '/messages?page=' + olderPage
                + '&pageSize=' + MESSAGE_PAGE_SIZE);
            if (seq !== state.messageRequestSeq
                    || Number(state.currentConversationId) !== conversationId) {
                return false;
            }
            var data = body.data || {};
            var records = Array.isArray(data.records) ? data.records : [];
            if (reset) {
                state.messages = mergeMessages([], records);
            } else {
                state.messages = mergeMessages(state.messages, records);
            }
            state.messageTotal = Number(data.total) || 0;
            state.messageLoaded = true;
            state.messageSignature = '';
            renderMessages({
                force: reset,
                scrollToBottom: reset,
                preserveOlderScroll: olderPage > 1
            });
            unreadRefreshed = await markReadIfNeeded(conversationId, options.silent === true);
        } catch (error) {
            if (seq === state.messageRequestSeq && options.silent !== true) {
                showPageMessage(error.message || '聊天记录加载失败，请稍后重试。', 'error');
            }
        } finally {
            if (seq === state.messageRequestSeq) {
                state.messageLoading = false;
                if (el.messageLoading) {
                    el.messageLoading.hidden = true;
                }
                updateMessageChrome();
            }
        }
        return unreadRefreshed;
    }

    async function openConversation(conversationId, fallbackConversation) {
        var id = toPositiveId(conversationId);
        if (!id) {
            return;
        }
        state.messageRequestSeq += 1;
        state.currentConversationId = id;
        state.currentConversation = findConversation(id) || fallbackConversation
            || (state.currentConversation
                && Number(state.currentConversation.conversationId) === id
                ? state.currentConversation : null);
        state.messages = [];
        state.messageTotal = 0;
        state.messageLoaded = false;
        state.messageLoading = false;
        state.messageLoadingOlder = false;
        state.messageSignature = '';
        state.lastMarkedReadId = 0;
        app.classList.add('is-detail-open');
        showPageMessage('', '');
        clearElement(el.messageList);
        if (el.messageLoading) {
            el.messageLoading.hidden = false;
        }
        if (el.noConversation) {
            el.noConversation.hidden = true;
        }
        updateActiveHeader();
        updateComposerAvailability();
        renderConversationList();
        updateMessageChrome();
        await loadMessages({reset: true});
    }

    async function loadOlderMessages() {
        if (!state.currentConversationId || state.messageLoading
                || state.messageLoadingOlder
                || state.messages.length >= state.messageTotal) {
            return;
        }
        state.messageLoadingOlder = true;
        updateMessageChrome();
        var nextPage = Math.floor(state.messages.length / MESSAGE_PAGE_SIZE) + 1;
        try {
            await loadMessages({page: nextPage, silent: false});
        } finally {
            state.messageLoadingOlder = false;
            updateMessageChrome();
        }
    }

    async function sendTextMessage(event) {
        if (event) {
            event.preventDefault();
        }
        var conversationId = toPositiveId(state.currentConversationId);
        if (!conversationId || state.sending) {
            return;
        }
        var text = el.textInput.value.trim();
        if (text === '') {
            showPageMessage('消息内容不能为空。', 'error');
            el.textInput.focus();
            return;
        }
        if (countCharacters(text) > MAX_TEXT_LENGTH) {
            showPageMessage('消息内容不能超过 1000 个字符。', 'error');
            el.textInput.focus();
            return;
        }
        showPageMessage('', '');
        setSendingState(true);
        try {
            var body = await requestJson('/api/chat/conversations/'
                + encodeURIComponent(conversationId) + '/messages', {
                method: 'POST',
                body: {content: text}
            });
            if (el.textInput.value.trim() === text) {
                el.textInput.value = '';
            }
            if (Number(state.currentConversationId) === conversationId) {
                addMessage(body.data);
            }
            await loadConversations({silent: true, page: 1});
        } catch (error) {
            showPageMessage(error.message || '消息发送失败，请稍后重试。', 'error');
        } finally {
            setSendingState(false);
            if (Number(state.currentConversationId) === conversationId) {
                el.textInput.focus();
            }
        }
    }

    function normalizeSupply(supply) {
        var supplyId = toPositiveId(supply.id || supply.supplyInfoId);
        if (!supplyId) {
            return null;
        }
        var price = supply.price;
        if (price === undefined || price === null) {
            price = supply.supplyPrice;
        }
        return {
            supplyInfoId: supplyId,
            productName: supply.productName || supply.supplyName || '未命名商品',
            price: price,
            unit: supply.unit || supply.supplyUnit || '',
            origin: supply.origin || supply.supplyOrigin || '',
            categoryName: supply.categoryName || supply.supplyCategoryName || ''
        };
    }

    function setPendingSupply(supply) {
        state.pendingSupply = normalizeSupply(supply);
        updateComposerAvailability();
    }

    function clearPendingSupply() {
        if (state.sending) {
            return;
        }
        state.pendingSupply = null;
        updateComposerAvailability();
    }

    async function sendPendingProductCard() {
        if (isAdmin || state.sending) {
            return;
        }
        var conversationId = toPositiveId(state.currentConversationId);
        var conversation = state.currentConversation;
        var supply = state.pendingSupply;
        if (!conversationId) {
            showPageMessage('请先选择一段会话。', 'error');
            return;
        }
        if (!isNormalConversation(conversation)) {
            showPageMessage('商品卡片只能发送到与农户的普通会话。', 'error');
            return;
        }
        if (!supply || !toPositiveId(supply.supplyInfoId)) {
            showPageMessage('请先选择要发送的商品。', 'error');
            return;
        }
        showPageMessage('', '');
        setSendingState(true);
        if (el.preselectedSend) {
            el.preselectedSend.textContent = '发送中…';
        }
        try {
            var body = await requestJson('/api/chat/conversations/'
                + encodeURIComponent(conversationId) + '/product-cards', {
                method: 'POST',
                body: {supplyInfoId: supply.supplyInfoId}
            });
            if (state.pendingSupply === supply) {
                state.pendingSupply = null;
            }
            if (Number(state.currentConversationId) === conversationId) {
                addMessage(body.data);
            }
            await loadConversations({silent: true, page: 1});
            updateComposerAvailability();
            showPageMessage('商品卡片已发送。', 'success');
        } catch (error) {
            showPageMessage(error.message || '商品卡片发送失败，请稍后重试。', 'error');
        } finally {
            if (el.preselectedSend) {
                el.preselectedSend.textContent = '发送商品卡片';
            }
            setSendingState(false);
        }
    }

    function clearPickerMessage() {
        if (el.pickerMessage) {
            ui.showMessage(el.pickerMessage, '', '');
        }
    }

    function renderPickerItems(items) {
        if (!el.pickerList) {
            return;
        }
        clearElement(el.pickerList);
        items.forEach(function (supply) {
            var supplyId = toPositiveId(supply.id);
            if (!supplyId) {
                return;
            }
            var row = createElement('div');
            row.setAttribute('role', 'listitem');
            var button = createElement('button', 'chat-picker-item');
            button.type = 'button';
            button.setAttribute('data-supply-id', String(supplyId));
            button.appendChild(createElement('span', 'chat-picker-item-name',
                supply.productName || '未命名商品'));
            button.appendChild(createElement('span', 'chat-picker-item-meta',
                priceUnitText(supply.price, supply.unit)
                + (supply.origin ? ' · 产地 ' + supply.origin : '')));
            button.addEventListener('click', function () {
                setPendingSupply(supply);
                closeDialog(el.pickerDialog);
                showPageMessage('已预选“' + (supply.productName || '该商品')
                    + '”，确认后请点击“发送商品卡片”。', 'success');
            });
            row.appendChild(button);
            el.pickerList.appendChild(row);
        });
        if (el.pickerEmpty) {
            el.pickerEmpty.hidden = items.length > 0;
        }
    }

    async function loadPickerPage(page) {
        if (state.pickerLoading || isAdmin) {
            return;
        }
        var target = page === 2 ? 2 : 1;
        state.pickerLoading = true;
        clearPickerMessage();
        if (el.pickerList) {
            clearElement(el.pickerList);
        }
        if (el.pickerEmpty) {
            el.pickerEmpty.hidden = true;
        }
        updatePickerPager();
        try {
            var url = role === 'farmer'
                ? '/api/farmer/supplies?auditStatus=1&shelfStatus=1&page=' + target
                + '&pageSize=' + PICKER_PAGE_SIZE
                : '/api/buyer/supplies?page=' + target + '&pageSize=' + PICKER_PAGE_SIZE;
            var body = await requestJson(url);
            var data = body.data || {};
            var records = Array.isArray(data.records) ? data.records : [];
            state.pickerPage = Number(data.page) || target;
            state.pickerTotalPages = Number(data.totalPages) || 0;
            renderPickerItems(records);
        } catch (error) {
            showElementMessage(el.pickerMessage, error.message || '商品列表加载失败，请稍后重试。');
        } finally {
            state.pickerLoading = false;
            updatePickerPager();
        }
    }

    function updatePickerPager() {
        if (el.pickerPrev) {
            el.pickerPrev.hidden = state.pickerTotalPages <= 1 || state.pickerPage <= 1;
            el.pickerPrev.disabled = state.pickerLoading;
        }
        if (el.pickerNext) {
            el.pickerNext.hidden = state.pickerTotalPages <= 1
                || state.pickerPage >= state.pickerTotalPages;
            el.pickerNext.disabled = state.pickerLoading;
        }
        if (el.pickerPage) {
            el.pickerPage.textContent = state.pickerTotalPages > 1
                ? state.pickerPage + ' / ' + state.pickerTotalPages : '';
        }
    }

    function openPicker() {
        if (isAdmin || !toPositiveId(state.currentConversationId)) {
            showPageMessage('请先选择一段会话。', 'error');
            return;
        }
        if (!isNormalConversation(state.currentConversation)) {
            showPageMessage('平台客服会话仅支持文字消息。', 'error');
            return;
        }
        state.pickerPage = 1;
        state.pickerTotalPages = 0;
        openDialog(el.pickerDialog);
        loadPickerPage(1);
    }

    function openDialog(dialog) {
        if (!dialog || dialog.open) {
            return;
        }
        if (typeof dialog.showModal === 'function') {
            dialog.showModal();
        } else {
            dialog.setAttribute('open', '');
        }
    }

    function closeDialog(dialog) {
        if (!dialog) {
            return;
        }
        if (typeof dialog.close === 'function') {
            if (dialog.open) {
                dialog.close();
            }
        } else {
            dialog.removeAttribute('open');
        }
    }

    async function openOwnSupportConversation() {
        if (state.supportOpening || isAdmin) {
            return;
        }
        state.supportOpening = true;
        if (el.contactSupport) {
            el.contactSupport.disabled = true;
            el.contactSupport.textContent = '正在打开…';
        }
        try {
            var body = await requestJson('/api/chat/conversations/support', {method: 'POST'});
            var conversation = body.data || {};
            var conversationId = toPositiveId(conversation.id);
            if (!conversationId) {
                throw new Error('客服会话获取结果异常，请稍后重试。');
            }
            var fallback = {
                conversationId: conversationId,
                conversationType: 2,
                conversationTypeName: '平台客服',
                peerDisplayName: '平台客服'
            };
            await loadConversations({silent: true, page: 1});
            await openConversation(conversationId, fallback);
            showPageMessage('已打开平台客服会话。', 'success');
        } catch (error) {
            showPageMessage(error.message || '暂时无法打开平台客服会话，请稍后重试。', 'error');
        } finally {
            state.supportOpening = false;
            if (el.contactSupport) {
                el.contactSupport.disabled = false;
                el.contactSupport.textContent = '联系平台客服';
            }
        }
    }

    function openAdminSupportDialog() {
        if (!isAdmin) {
            return;
        }
        if (el.newSupportUserId) {
            el.newSupportUserId.value = '';
        }
        if (el.newSupportMessage) {
            ui.showMessage(el.newSupportMessage, '', '');
        }
        openDialog(el.newSupportDialog);
        if (el.newSupportUserId) {
            el.newSupportUserId.focus();
        }
    }

    async function submitAdminSupport(event) {
        event.preventDefault();
        if (!isAdmin || state.supportAdminSaving) {
            return;
        }
        if (el.newSupportMessage) {
            ui.showMessage(el.newSupportMessage, '', '');
        }
        var userId = toPositiveId(el.newSupportUserId.value);
        if (!userId) {
            showElementMessage(el.newSupportMessage, '请输入大于 0 的用户 ID。');
            el.newSupportUserId.focus();
            return;
        }
        state.supportAdminSaving = true;
        if (el.newSupportSubmit) {
            el.newSupportSubmit.disabled = true;
            el.newSupportSubmit.textContent = '正在打开…';
        }
        try {
            var userBody = await requestJson('/api/admin/users/' + encodeURIComponent(userId));
            var user = userBody.data || {};
            if (Number(user.role) !== 1 && Number(user.role) !== 2) {
                throw new Error('管理员只能主动联系农户或采购商。');
            }
            var body = await requestJson('/api/admin/chat/support-conversations/users/'
                + encodeURIComponent(userId), {method: 'POST'});
            var conversation = body.data || {};
            var conversationId = toPositiveId(conversation.id);
            if (!conversationId) {
                throw new Error('客服会话获取结果异常，请稍后重试。');
            }
            var fallback = {
                conversationId: conversationId,
                conversationType: 2,
                conversationTypeName: '平台客服',
                peerRole: user.role,
                peerDisplayName: user.realName || user.username || ('用户 ' + userId)
            };
            closeDialog(el.newSupportDialog);
            await loadConversations({silent: true, page: 1});
            await openConversation(conversationId, fallback);
            showPageMessage('已打开 ' + displayName(fallback) + ' 的客服会话。', 'success');
        } catch (error) {
            showElementMessage(el.newSupportMessage,
                error.message || '未能打开客服会话，请稍后重试。');
        } finally {
            state.supportAdminSaving = false;
            if (el.newSupportSubmit) {
                el.newSupportSubmit.disabled = false;
                el.newSupportSubmit.textContent = '打开客服会话';
            }
        }
    }

    function openAdminSupplyLookupDialog() {
        if (!isAdmin) {
            return;
        }
        if (el.supplyLookupId) {
            el.supplyLookupId.value = '';
        }
        if (el.supplyLookupMessage) {
            ui.showMessage(el.supplyLookupMessage, '', '');
        }
        if (el.supplyLookupPreview) {
            el.supplyLookupPreview.hidden = true;
            el.supplyLookupPreview.textContent = '';
        }
        openDialog(el.supplyLookupDialog);
        if (el.supplyLookupId) {
            el.supplyLookupId.focus();
        }
    }

    async function submitAdminSupplyLookup(event) {
        event.preventDefault();
        if (!isAdmin || state.supplyLookupSaving) {
            return;
        }
        if (el.supplyLookupMessage) {
            ui.showMessage(el.supplyLookupMessage, '', '');
        }
        var supplyId = toPositiveId(el.supplyLookupId.value);
        if (!supplyId) {
            showElementMessage(el.supplyLookupMessage, '请输入大于 0 的供应信息 ID。');
            el.supplyLookupId.focus();
            return;
        }
        state.supplyLookupSaving = true;
        if (el.supplyLookupSubmit) {
            el.supplyLookupSubmit.disabled = true;
            el.supplyLookupSubmit.textContent = '正在定位…';
        }
        if (el.supplyLookupPreview) {
            el.supplyLookupPreview.hidden = true;
            el.supplyLookupPreview.textContent = '';
        }
        try {
            var supplyBody = await requestJson('/api/admin/supplies/'
                + encodeURIComponent(supplyId));
            var supply = supplyBody.data || {};
            var farmerId = toPositiveId(supply.farmerId);
            if (!farmerId) {
                throw new Error('该供应信息未关联所属农户，无法定位客服会话。');
            }
            var farmerName = supply.farmerRealName || supply.farmerUsername
                || ('农户 ' + farmerId);
            if (el.supplyLookupPreview) {
                el.supplyLookupPreview.hidden = false;
                el.supplyLookupPreview.textContent = '供应：'
                    + (supply.productName || '未命名商品') + '；所属农户：' + farmerName
                    + '（农户 ID：' + farmerId + '）';
            }
            var body = await requestJson('/api/admin/chat/support-conversations/users/'
                + encodeURIComponent(farmerId), {method: 'POST'});
            var conversation = body.data || {};
            var conversationId = toPositiveId(conversation.id);
            if (!conversationId) {
                throw new Error('客服会话获取结果异常，请稍后重试。');
            }
            var fallback = {
                conversationId: conversationId,
                conversationType: 2,
                conversationTypeName: '平台客服',
                peerRole: 1,
                peerDisplayName: farmerName
            };
            closeDialog(el.supplyLookupDialog);
            await loadConversations({silent: true, page: 1});
            await openConversation(conversationId, fallback);
            showPageMessage('已按供应信息 ID 定位到农户 ' + farmerName + ' 的客服会话。', 'success');
        } catch (error) {
            showElementMessage(el.supplyLookupMessage,
                error.message || '未能定位供应所属农户，请稍后重试。');
        } finally {
            state.supplyLookupSaving = false;
            if (el.supplyLookupSubmit) {
                el.supplyLookupSubmit.disabled = false;
                el.supplyLookupSubmit.textContent = '定位农户并打开会话';
            }
        }
    }

    async function openPreselectedSupplyFromQuery() {
        if (role !== 'buyer') {
            return;
        }
        var params = new URLSearchParams(window.location.search);
        var rawSupplyId = params.get('supplyId');
        if (rawSupplyId === null || rawSupplyId === '') {
            return;
        }
        var supplyId = toPositiveId(rawSupplyId);
        if (!supplyId) {
            showPageMessage('商品参数无效，未能预选商品。', 'error');
            return;
        }
        try {
            var supplyBody = await requestJson('/api/buyer/supplies/'
                + encodeURIComponent(supplyId));
            var supply = supplyBody.data;
            if (!supply) {
                throw new Error('该供应信息不存在或当前不可查看。');
            }
            var farmerId = toPositiveId(supply.farmerId);
            if (!farmerId) {
                throw new Error('该商品暂未关联可联系的农户。');
            }
            var directBody = await requestJson('/api/chat/conversations/direct', {
                method: 'POST',
                body: {targetUserId: farmerId}
            });
            var conversation = directBody.data || {};
            var conversationId = toPositiveId(conversation.id);
            if (!conversationId) {
                throw new Error('未找到对应农户的会话，请稍后重试。');
            }
            setPendingSupply(supply);
            var fallback = {
                conversationId: conversationId,
                conversationType: 1,
                conversationTypeName: '普通会话',
                peerRole: 1,
                peerDisplayName: supply.farmerRealName || supply.farmerUsername || '农户'
            };
            await loadConversations({silent: true, page: 1});
            await openConversation(conversationId, fallback);
            showPageMessage('已打开与农户的会话，商品已预选；确认后请点击“发送商品卡片”。', 'success');
        } catch (error) {
            showPageMessage(error.message || '未能从商品详情打开聊天，请稍后重试。', 'error');
        }
    }

    async function openFarmerConversationFromQuery() {
        if (role !== 'farmer') {
            return;
        }
        var params = new URLSearchParams(window.location.search);
        var rawConversationId = params.get('conversationId');
        if (rawConversationId === null || rawConversationId === '') {
            return;
        }
        var conversationId = toPositiveId(rawConversationId);
        if (!conversationId) {
            showPageMessage('会话参数无效，未能打开指定会话。', 'error');
            return;
        }
        try {
            var body = await requestJson('/api/chat/conversations/'
                + encodeURIComponent(conversationId));
            var conversation = body.data || {};
            var openedId = toPositiveId(conversation.id);
            if (!openedId) {
                throw new Error('指定会话不存在或无权访问。');
            }
            await openConversation(openedId, {
                conversationId: openedId,
                conversationType: conversation.conversationType,
                conversationTypeName: conversation.conversationTypeName,
                unreadCount: 0
            });
        } catch (error) {
            showPageMessage(error.message || '未能打开指定会话，请稍后重试。', 'error');
        }
    }

    async function refreshCurrentMessages() {
        if (!state.currentConversationId) {
            return;
        }
        await loadMessages({silent: false});
    }

    async function refreshConversationsManual() {
        if (state.conversationLoading) {
            return;
        }
        var success = await loadConversations({page: 1});
        if (success) {
            showPageMessage('会话列表已刷新。', 'success');
        }
    }

    async function pollNow() {
        if (document.hidden || state.polling || state.sending || state.messageLoading
                || state.messageLoadingOlder || state.conversationLoading) {
            return;
        }
        state.polling = true;
        try {
            if (state.conversationPage === 1) {
                await loadConversations({silent: true, page: 1});
            }
            var unreadRefreshed = false;
            if (state.currentConversationId) {
                unreadRefreshed = await loadMessages({silent: true});
            }
            if (!unreadRefreshed && typeof ui.refreshUnreadCount === 'function') {
                await ui.refreshUnreadCount();
            }
            if (typeof ui.refreshBusinessBadges === 'function') {
                await ui.refreshBusinessBadges();
            }
        } finally {
            state.polling = false;
        }
    }

    function startPolling() {
        if (state.pollTimer !== null || document.hidden) {
            return;
        }
        state.pollTimer = window.setInterval(function () {
            pollNow();
        }, POLL_INTERVAL_MS);
    }

    function stopPolling() {
        if (state.pollTimer !== null) {
            window.clearInterval(state.pollTimer);
            state.pollTimer = null;
        }
    }

    function bindEvents() {
        Array.prototype.forEach.call(document.querySelectorAll('[data-chat-filter]'), function (button) {
            button.addEventListener('click', function () {
                setConversationFilter(button.getAttribute('data-chat-filter'));
            });
        });
        on(el.refreshConversations, 'click', refreshConversationsManual);
        on(el.conversationMore, 'click', loadMoreConversations);
        on(el.refreshMessages, 'click', refreshCurrentMessages);
        on(el.loadMore, 'click', loadOlderMessages);
        on(el.backButton, 'click', function () {
            app.classList.remove('is-detail-open');
        });
        on(el.composerForm, 'submit', sendTextMessage);
        on(el.textInput, 'input', function () {
            updateSendControls();
        });
        on(el.textInput, 'keydown', function (event) {
            if (event.key === 'Enter' && !event.shiftKey && !event.isComposing) {
                event.preventDefault();
                if (!el.sendButton.disabled) {
                    el.composerForm.requestSubmit();
                }
            }
        });
        on(el.preselectedSend, 'click', sendPendingProductCard);
        on(el.preselectedClear, 'click', clearPendingSupply);
        on(el.pickerButton, 'click', openPicker);
        on(el.pickerClose, 'click', function () {
            closeDialog(el.pickerDialog);
        });
        on(el.pickerPrev, 'click', function () {
            if (!state.pickerLoading && state.pickerPage > 1) {
                loadPickerPage(state.pickerPage - 1);
            }
        });
        on(el.pickerNext, 'click', function () {
            if (!state.pickerLoading && state.pickerPage < state.pickerTotalPages) {
                loadPickerPage(state.pickerPage + 1);
            }
        });
        on(el.contactSupport, 'click', openOwnSupportConversation);
        on(el.openSupportDialog, 'click', openAdminSupportDialog);
        on(el.newSupportForm, 'submit', submitAdminSupport);
        on(el.newSupportCancel, 'click', function () {
            closeDialog(el.newSupportDialog);
        });
        on(el.openSupplyLookup, 'click', openAdminSupplyLookupDialog);
        on(el.supplyLookupForm, 'submit', submitAdminSupplyLookup);
        Array.prototype.forEach.call(document.querySelectorAll('.chat-dialog'), function (dialog) {
            dialog.addEventListener('click', function (event) {
                if (event.target === dialog) {
                    closeDialog(dialog);
                }
            });
        });
        Array.prototype.forEach.call(document.querySelectorAll('[data-chat-dialog-close]'), function (button) {
            button.addEventListener('click', function () {
                closeDialog(byId(button.getAttribute('data-chat-dialog-close')));
            });
        });
        document.addEventListener('visibilitychange', function () {
            if (document.hidden) {
                stopPolling();
            } else {
                pollNow();
                startPolling();
            }
        });
        window.addEventListener('pagehide', stopPolling);
        window.addEventListener('beforeunload', stopPolling);
    }

    function loadAdminName() {
        if (!isAdmin) {
            return;
        }
        ui.loadCurrentUser().then(function (user) {
            if (!user) {
                return;
            }
            var nameElement = byId('current-admin-name');
            if (nameElement) {
                nameElement.textContent = user.realName || user.username || '管理员';
            }
        });
    }

    async function initialize() {
        bindEvents();
        updateActiveHeader();
        updateComposerAvailability();
        updateConversationChrome();
        loadAdminName();
        await loadConversations({page: 1});
        await openPreselectedSupplyFromQuery();
        await openFarmerConversationFromQuery();
        startPolling();
    }

    initialize();
}());
