(function () {
    'use strict';

    var ui = window.BuyerUi;
    var state = {page: 1, pageSize: 10};
    var filterForm = document.getElementById('message-filter-form');
    var readFilter = document.getElementById('message-read-filter');
    var loading = document.getElementById('messages-loading');
    var empty = document.getElementById('messages-empty');
    var list = document.getElementById('messages-list');
    var total = document.getElementById('messages-total');
    var pagination = document.getElementById('messages-pagination');

    function needsReply(message) {
        return !message.replyContent;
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

    function renderMessage(message) {
        var read = Number(message.isRead) === 1;
        var card = ui.element('article', 'message-card farmer-message-card');
        var head = ui.element('div', 'message-card-head');
        head.appendChild(ui.element('h3', '',
            '咨询 · ' + ui.displayText(message.supplyTitle, '供应 #' + ui.displayText(message.supplyInfoId))));
        head.appendChild(ui.element('span', 'status-badge ' + (read ? 'status-read' : 'status-unread'),
            read ? '已读' : '未读'));
        card.appendChild(head);

        var sender = message.senderName || message.senderUsername || ('采购商 #' + message.senderId);
        card.appendChild(ui.element('p', 'message-meta',
            '咨询采购商：' + ui.displayText(sender) + '　咨询时间：' + ui.formatDateTime(message.createTime)
            + '　供应编号：' + ui.displayText(message.supplyInfoId)));
        card.appendChild(ui.element('p', 'message-content', ui.displayText(message.content)));

        if (message.replyContent) {
            var reply = ui.element('div', 'reply-box');
            reply.appendChild(ui.element('strong', '', '我的回复：'));
            reply.appendChild(document.createTextNode(ui.displayText(message.replyContent)));
            card.appendChild(reply);
            if (message.replyTime) {
                card.appendChild(ui.element('p', 'message-meta',
                    '回复时间：' + ui.formatDateTime(message.replyTime)));
            }
        }

        var actions = ui.element('div', 'farmer-message-actions');
        if (!read) {
            var readButton = ui.element('button', 'btn btn-secondary', '标记已读');
            readButton.type = 'button';
            readButton.addEventListener('click', function () {
                markRead(readButton, message);
            });
            actions.appendChild(readButton);
        }
        card.appendChild(actions);

        if (needsReply(message)) {
            var replyForm = ui.element('div', 'farmer-reply-form');
            var textarea = document.createElement('textarea');
            textarea.rows = 2;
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
        }
        return card;
    }

    function renderPage(data) {
        list.textContent = '';
        var records = Array.isArray(data.records) ? data.records : [];
        total.textContent = '共 ' + ui.displayText(data.total, '0') + ' 条';
        empty.hidden = records.length !== 0;
        records.forEach(function (message) {
            list.appendChild(renderMessage(message));
        });
        ui.renderPagination(pagination, Number(data.page) || state.page,
            Number(data.totalPages) || 0, loadMessages);
    }

    async function loadMessages(page) {
        state.page = page || 1;
        ui.clearMessage();
        loading.hidden = false;
        empty.hidden = true;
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
            total.textContent = '共 0 条';
            empty.hidden = true;
            ui.showError(error, '咨询消息加载失败，请稍后重试。');
        } finally {
            loading.hidden = true;
        }
    }

    filterForm.addEventListener('submit', function (event) {
        event.preventDefault();
        loadMessages(1);
    });

    document.getElementById('message-filter-reset').addEventListener('click', function () {
        readFilter.value = '';
        loadMessages(1);
    });

    loadMessages(1);
}());
