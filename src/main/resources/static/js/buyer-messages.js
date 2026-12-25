(function () {
    'use strict';

    var ui = window.BuyerUi;
    var state = {page: 1, pageSize: 10, records: [], selectedId: null};
    var form = document.getElementById('message-create-form');
    var supplyInput = document.getElementById('message-supply-id');
    var contentInput = document.getElementById('message-content');
    var sendButton = document.getElementById('message-send-submit');
    var loading = document.getElementById('messages-loading');
    var empty = document.getElementById('messages-empty');
    var workspace = document.getElementById('message-workspace');
    var list = document.getElementById('messages-list');
    var detail = document.getElementById('message-detail');
    var total = document.getElementById('messages-total');
    var pagination = document.getElementById('messages-pagination');

    function isNarrowInbox() {
        return window.matchMedia('(max-width: 900px)').matches;
    }

    function sameMessageId(left, right) {
        return left !== null && left !== undefined
            && right !== null && right !== undefined
            && String(left) === String(right);
    }

    function hasReply(message) {
        return Boolean(message && message.replyContent
            && String(message.replyContent).trim());
    }

    function createMessageFlags(message) {
        var flags = ui.element('span', 'buyer-inbox-flags');
        var read = Number(message.isRead) === 1;
        flags.appendChild(ui.element('span', 'status-badge ' + (read ? 'status-read' : 'status-unread'),
            read ? '农户已读' : '农户未读'));
        var replied = hasReply(message);
        flags.appendChild(ui.element('span', 'buyer-reply-badge ' + (replied ? 'is-replied' : 'is-pending'),
            replied ? '已回复' : '待回复'));
        return flags;
    }

    function addDetailMeta(container, label, value) {
        container.appendChild(ui.element('dt', '', label));
        container.appendChild(ui.element('dd', '', ui.displayText(value)));
    }

    function findMessage(messageId) {
        for (var i = 0; i < state.records.length; i += 1) {
            if (sameMessageId(state.records[i].id, messageId)) {
                return state.records[i];
            }
        }
        return null;
    }

    function renderMessageItem(message) {
        var button = document.createElement('button');
        button.type = 'button';
        button.className = 'buyer-inbox-item';
        button.dataset.messageId = String(message.id);
        button.setAttribute('aria-pressed', 'false');

        var head = ui.element('div', 'buyer-inbox-item-head');
        head.appendChild(ui.element('strong', 'buyer-inbox-item-name',
            '供应 · ' + ui.displayText(message.supplyTitle, '供应 #' + ui.displayText(message.supplyInfoId))));
        head.appendChild(createMessageFlags(message));
        button.appendChild(head);

        button.appendChild(ui.element('p', 'buyer-inbox-item-product',
            '供应编号：' + ui.displayText(message.supplyInfoId)));
        button.appendChild(ui.element('p', 'buyer-inbox-item-snippet', ui.displayText(message.content)));

        var footer = ui.element('div', 'buyer-inbox-item-foot');
        footer.appendChild(ui.element('span', '', ui.formatDateTime(message.createTime)));
        footer.appendChild(ui.element('span', 'buyer-inbox-item-hint',
            hasReply(message) ? '查看回复' : '查看详情'));
        button.appendChild(footer);

        button.addEventListener('click', function () {
            openMessage(message);
        });
        return button;
    }

    function renderDetail(message) {
        detail.textContent = '';
        if (!message) {
            var placeholder = ui.element('div', 'buyer-inbox-placeholder');
            placeholder.id = 'message-detail-empty';
            placeholder.appendChild(ui.element('strong', '', '选择一条咨询查看详情'));
            placeholder.appendChild(ui.element('p', '',
                '左侧会列出你的咨询记录；点击后可查看关联商品、咨询内容和农户回复。'));
            detail.appendChild(placeholder);
            return;
        }

        var card = ui.element('article', 'buyer-inbox-detail-card');
        var back = ui.element('button', 'buyer-inbox-back', '← 返回咨询列表');
        back.type = 'button';
        back.addEventListener('click', showMessageList);
        card.appendChild(back);

        var head = ui.element('div', 'buyer-inbox-detail-head');
        head.appendChild(ui.element('h3', 'buyer-inbox-detail-title', '咨询详情'));
        head.appendChild(createMessageFlags(message));
        card.appendChild(head);

        var meta = document.createElement('dl');
        meta.className = 'buyer-inbox-detail-meta';
        addDetailMeta(meta, '关联商品', message.supplyTitle
            || ('供应 #' + ui.displayText(message.supplyInfoId)));
        addDetailMeta(meta, '供应编号', message.supplyInfoId);
        addDetailMeta(meta, '咨询农户', message.receiverName || message.receiverUsername);
        addDetailMeta(meta, '农户账号', message.receiverUsername);
        addDetailMeta(meta, '咨询时间', ui.formatDateTime(message.createTime));
        card.appendChild(meta);

        card.appendChild(ui.element('p', 'message-content buyer-inbox-content',
            ui.displayText(message.content)));

        if (hasReply(message)) {
            var reply = ui.element('div', 'reply-box buyer-inbox-reply');
            reply.appendChild(ui.element('strong', '', '农户回复：'));
            reply.appendChild(document.createTextNode(ui.displayText(message.replyContent)));
            card.appendChild(reply);
            if (message.replyTime) {
                card.appendChild(ui.element('p', 'message-meta',
                    '回复时间：' + ui.formatDateTime(message.replyTime)));
            }
        } else {
            card.appendChild(ui.element('p', 'hint', Number(message.isRead) === 1
                ? '农户已查看这条咨询，暂未回复。'
                : '农户暂未查看这条咨询，请耐心等待。'));
        }

        detail.appendChild(card);
    }

    function updateActiveMessage() {
        var items = list.querySelectorAll('.buyer-inbox-item');
        items.forEach(function (item) {
            var active = sameMessageId(item.dataset.messageId, state.selectedId);
            item.classList.toggle('is-active', active);
            item.setAttribute('aria-pressed', active ? 'true' : 'false');
        });
    }

    function setSelection(message) {
        state.selectedId = message ? message.id : null;
        updateActiveMessage();
        renderDetail(message);
    }

    function openMessage(message) {
        setSelection(message);
        workspace.classList.add('is-detail-open');
        if (isNarrowInbox()) {
            var back = detail.querySelector('.buyer-inbox-back');
            if (back) {
                back.focus();
            }
        }
    }

    function showMessageList() {
        workspace.classList.remove('is-detail-open');
        var active = list.querySelector('.buyer-inbox-item.is-active');
        if (active) {
            active.focus();
        }
    }

    function renderPage(data) {
        list.textContent = '';
        var records = Array.isArray(data.records) ? data.records : [];
        state.records = records;
        total.textContent = '共 ' + ui.displayText(data.total, '0') + ' 条';
        empty.hidden = records.length !== 0;
        workspace.hidden = records.length === 0;

        var selected = findMessage(state.selectedId);
        if (!selected && records.length > 0) {
            selected = records[0];
        }
        state.selectedId = selected ? selected.id : null;

        records.forEach(function (message) {
            list.appendChild(renderMessageItem(message));
        });
        updateActiveMessage();
        renderDetail(selected);

        ui.renderPagination(pagination, Number(data.page) || state.page,
            Number(data.totalPages) || 0, function (page) {
                workspace.classList.remove('is-detail-open');
                loadMessages(page);
            });
    }

    async function loadMessages(page) {
        state.page = page || 1;
        ui.clearMessage();
        loading.hidden = false;
        empty.hidden = true;
        workspace.hidden = true;
        list.textContent = '';
        pagination.textContent = '';
        var params = new URLSearchParams();
        params.set('page', String(state.page));
        params.set('pageSize', String(state.pageSize));
        try {
            var body = await ui.requestJson('/api/buyer/consult-messages?' + params.toString());
            renderPage(body.data || {});
        } catch (error) {
            state.records = [];
            state.selectedId = null;
            total.textContent = '共 0 条';
            empty.hidden = true;
            renderDetail(null);
            ui.showError(error, '咨询消息加载失败，请稍后重试。');
        } finally {
            loading.hidden = true;
        }
    }

    form.addEventListener('submit', async function (event) {
        event.preventDefault();
        ui.clearMessage();
        if (sendButton.disabled) {
            return;
        }
        var supplyInfoId = Number(supplyInput.value);
        var content = contentInput.value.trim();
        if (!Number.isInteger(supplyInfoId) || supplyInfoId <= 0) {
            ui.showMessage('请输入有效的供应信息 ID。', 'error');
            return;
        }
        if (!content) {
            ui.showMessage('请填写咨询内容。', 'error');
            return;
        }
        ui.setButtonBusy(sendButton, true, '发送中…');
        try {
            await ui.requestJson('/api/buyer/consult-messages', {
                method: 'POST',
                body: {supplyInfoId: supplyInfoId, content: content}
            });
            contentInput.value = '';
            state.selectedId = null;
            workspace.classList.remove('is-detail-open');
            await loadMessages(1);
            ui.showMessage('咨询消息发送成功。', 'success');
        } catch (error) {
            ui.showError(error, '咨询消息发送失败，请稍后重试。');
        } finally {
            ui.setButtonBusy(sendButton, false);
        }
    });

    var search = new URLSearchParams(window.location.search);
    var fromQuery = search.get('supplyId');
    if (fromQuery && /^\d+$/.test(fromQuery) && Number(fromQuery) > 0) {
        supplyInput.value = fromQuery;
    }
    loadMessages(1);
}());
