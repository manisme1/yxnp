(function () {
    'use strict';

    var ui = window.BuyerUi;
    var state = {page: 1, pageSize: 10, records: [], selectedId: null};
    var filterForm = document.getElementById('message-filter-form');
    var readFilter = document.getElementById('message-read-filter');
    var loading = document.getElementById('messages-loading');
    var empty = document.getElementById('messages-empty');
    var list = document.getElementById('messages-list');
    var total = document.getElementById('messages-total');
    var pagination = document.getElementById('messages-pagination');
    var workspace = document.getElementById('message-workspace');
    var detail = document.getElementById('message-detail');

    function needsReply(message) {
        return !message.replyContent;
    }

    function sameMessageId(left, right) {
        return left !== null && left !== undefined && right !== null && right !== undefined
            && String(left) === String(right);
    }

    function senderOf(message) {
        return message.senderName || message.senderUsername || ('采购商 #' + message.senderId);
    }

    function isNarrowInbox() {
        return !!(window.matchMedia && window.matchMedia('(max-width: 900px)').matches);
    }

    function findMessage(id) {
        for (var i = 0; i < state.records.length; i += 1) {
            if (sameMessageId(state.records[i].id, id)) {
                return state.records[i];
            }
        }
        return null;
    }

    async function markRead(button, message) {
        if (button.disabled) {
            return;
        }
        ui.clearMessage();
        ui.setButtonBusy(button, true, '处理中…');
        try {
            await ui.requestJson('/api/farmer/consult-messages/' + encodeURIComponent(message.id) + '/read', {
                method: 'PUT'
            });
            await loadMessages(state.page);
            ui.showMessage('消息已标记为已读。', 'success');
        } catch (error) {
            ui.showError(error, '标记已读失败，请稍后重试。');
            ui.setButtonBusy(button, false);
        }
    }

    async function sendReply(button, message, textarea) {
        if (button.disabled) {
            return;
        }
        ui.clearMessage();
        var content = textarea.value.trim();
        if (!content) {
            ui.showMessage('请填写回复内容。', 'error');
            textarea.focus();
            return;
        }
        ui.setButtonBusy(button, true, '回复中…');
        try {
            await ui.requestJson('/api/farmer/consult-messages/' + encodeURIComponent(message.id) + '/reply', {
                method: 'PUT',
                body: {content: content}
            });
            await loadMessages(state.page);
            ui.showMessage('回复已发送。', 'success');
        } catch (error) {
            ui.showError(error, '回复失败，请稍后重试。');
            ui.setButtonBusy(button, false);
        }
    }

    function createMessageFlags(message) {
        var read = Number(message.isRead) === 1;
        var replied = !needsReply(message);
        var flags = ui.element('span', 'farmer-inbox-flags');
        flags.appendChild(ui.element('span', 'status-badge ' + (read ? 'status-read' : 'status-unread'),
            read ? '已读' : '未读'));
        flags.appendChild(ui.element('span', 'status-badge farmer-reply-badge '
            + (replied ? 'is-replied' : 'is-pending'), replied ? '已回复' : '待回复'));
        return flags;
    }

    function updateActiveMessage() {
        var items = list.querySelectorAll('.farmer-inbox-item');
        Array.prototype.forEach.call(items, function (item) {
            var active = sameMessageId(item.getAttribute('data-message-id'), state.selectedId);
            item.classList.toggle('is-active', active);
            if (active) {
                item.setAttribute('aria-current', 'true');
            } else {
                item.removeAttribute('aria-current');
            }
        });
    }

    function renderMessageItem(message) {
        var item = ui.element('button', 'farmer-inbox-item');
        item.type = 'button';
        item.setAttribute('data-message-id', String(message.id));

        var head = ui.element('span', 'farmer-inbox-item-head');
        head.appendChild(ui.element('strong', 'farmer-inbox-item-name', senderOf(message)));
        head.appendChild(createMessageFlags(message));
        item.appendChild(head);

        var product = message.supplyTitle || ('供应 #' + ui.displayText(message.supplyInfoId));
        item.appendChild(ui.element('span', 'farmer-inbox-item-product', '商品：' + product));
        item.appendChild(ui.element('span', 'farmer-inbox-item-snippet', ui.displayText(message.content)));

        var foot = ui.element('span', 'farmer-inbox-item-foot');
        foot.appendChild(ui.element('span', 'farmer-inbox-item-time', ui.formatDateTime(message.createTime)));
        foot.appendChild(ui.element('span', 'farmer-inbox-item-hint', '点击查看详情'));
        item.appendChild(foot);

        item.addEventListener('click', function () {
            openMessage(message);
        });
        return item;
    }

    function addDetailMeta(meta, label, value) {
        meta.appendChild(ui.element('dt', '', label));
        meta.appendChild(ui.element('dd', '', ui.displayText(value)));
    }

    function renderDetail(message) {
        detail.textContent = '';
        if (!message) {
            var placeholder = ui.element('div', 'farmer-inbox-placeholder');
            placeholder.id = 'message-detail-empty';
            placeholder.appendChild(ui.element('strong', '', '选择一条咨询查看详情'));
            placeholder.appendChild(ui.element('p', '',
                '发布咨询的采购商、关联商品和咨询内容会显示在这里。'));
            detail.appendChild(placeholder);
            return;
        }

        var card = ui.element('article', 'farmer-inbox-detail-card');
        var back = ui.element('button', 'farmer-inbox-back', '← 返回咨询列表');
        back.type = 'button';
        back.addEventListener('click', showMessageList);
        card.appendChild(back);

        var head = ui.element('div', 'farmer-inbox-detail-head');
        head.appendChild(ui.element('h3', 'farmer-inbox-detail-title', '咨询详情'));
        head.appendChild(createMessageFlags(message));
        card.appendChild(head);

        var meta = document.createElement('dl');
        meta.className = 'farmer-inbox-detail-meta';
        addDetailMeta(meta, '咨询采购商', senderOf(message));
        addDetailMeta(meta, '采购商账号', message.senderUsername);
        addDetailMeta(meta, '关联商品', message.supplyTitle
            || ('供应 #' + ui.displayText(message.supplyInfoId)));
        addDetailMeta(meta, '供应编号', message.supplyInfoId);
        addDetailMeta(meta, '咨询时间', ui.formatDateTime(message.createTime));
        card.appendChild(meta);

        var content = ui.element('p', 'message-content farmer-inbox-content',
            ui.displayText(message.content));
        card.appendChild(content);

        if (needsReply(message)) {
            var replyForm = ui.element('div', 'farmer-reply-form farmer-inbox-reply-form');
            var textarea = document.createElement('textarea');
            textarea.rows = 3;
            textarea.maxLength = 1000;
            textarea.placeholder = '填写回复内容';
            textarea.setAttribute('aria-label', '回复内容');
            textarea.className = 'farmer-reply-input';
            var replyButton = ui.element('button', 'btn btn-primary', '回复');
            replyButton.type = 'button';
            replyButton.addEventListener('click', function () {
                sendReply(replyButton, message, textarea);
            });
            replyForm.appendChild(textarea);
            replyForm.appendChild(replyButton);
            card.appendChild(replyForm);
            card.appendChild(ui.element('p', 'hint', '每条咨询只能回复一次，回复后不能再次修改。'));
        } else {
            var reply = ui.element('div', 'reply-box farmer-inbox-reply');
            reply.appendChild(ui.element('strong', '', '我的回复：'));
            reply.appendChild(document.createTextNode(ui.displayText(message.replyContent)));
            card.appendChild(reply);
            if (message.replyTime) {
                card.appendChild(ui.element('p', 'message-meta',
                    '回复时间：' + ui.formatDateTime(message.replyTime)));
            }
        }

        if (Number(message.isRead) !== 1) {
            var actions = ui.element('div', 'farmer-message-actions farmer-inbox-detail-actions');
            var readButton = ui.element('button', 'btn btn-secondary', '标记已读');
            readButton.type = 'button';
            readButton.addEventListener('click', function () {
                markRead(readButton, message);
            });
            actions.appendChild(readButton);
            card.appendChild(actions);
        }

        detail.appendChild(card);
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
            var back = detail.querySelector('.farmer-inbox-back');
            if (back) {
                back.focus();
            }
        }
    }

    function showMessageList() {
        workspace.classList.remove('is-detail-open');
        var active = list.querySelector('.farmer-inbox-item.is-active');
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
        if (readFilter.value) {
            params.set('isRead', readFilter.value);
        }
        params.set('page', String(state.page));
        params.set('pageSize', String(state.pageSize));
        try {
            var body = await ui.requestJson('/api/farmer/consult-messages?' + params.toString());
            renderPage(body.data || {});
        } catch (error) {
            state.records = [];
            total.textContent = '共 0 条';
            empty.hidden = true;
            renderDetail(null);
            ui.showError(error, '咨询消息加载失败，请稍后重试。');
        } finally {
            loading.hidden = true;
        }
    }

    filterForm.addEventListener('submit', function (event) {
        event.preventDefault();
        workspace.classList.remove('is-detail-open');
        loadMessages(1);
    });

    document.getElementById('message-filter-reset').addEventListener('click', function () {
        readFilter.value = '';
        workspace.classList.remove('is-detail-open');
        loadMessages(1);
    });

    loadMessages(1);
}());
