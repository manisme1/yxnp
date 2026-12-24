(function () {
    'use strict';

    var ui = window.BuyerUi;
    var state = {page: 1, pageSize: 10};
    var form = document.getElementById('message-create-form');
    var supplyInput = document.getElementById('message-supply-id');
    var contentInput = document.getElementById('message-content');
    var sendButton = document.getElementById('message-send-submit');
    var loading = document.getElementById('messages-loading');
    var empty = document.getElementById('messages-empty');
    var list = document.getElementById('messages-list');
    var total = document.getElementById('messages-total');
    var pagination = document.getElementById('messages-pagination');

    function renderMessage(message) {
        var card = ui.element('article', 'message-card');
        var head = ui.element('div', 'message-card-head');
        head.appendChild(ui.element('h3', '',
            '咨询 · ' + ui.displayText(message.supplyTitle, '供应 #' + message.supplyInfoId)));
        var read = Number(message.isRead) === 1;
        head.appendChild(ui.element('span', 'status-badge ' + (read ? 'status-read' : 'status-unread'),
            read ? '农户已读' : '农户未读'));
        card.appendChild(head);
        card.appendChild(ui.element('p', 'message-content', ui.displayText(message.content)));

        if (message.replyContent) {
            var reply = ui.element('div', 'reply-box');
            reply.appendChild(ui.element('strong', '', '农户回复：'));
            reply.appendChild(document.createTextNode(ui.displayText(message.replyContent)));
            card.appendChild(reply);
        }
        var metaParts = ['供应信息编号：' + ui.displayText(message.supplyInfoId),
            '发送时间：' + ui.formatDateTime(message.createTime)];
        if (message.replyTime) {
            metaParts.push('回复时间：' + ui.formatDateTime(message.replyTime));
        }
        card.appendChild(ui.element('p', 'message-meta', metaParts.join('　')));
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
        params.set('page', String(state.page));
        params.set('pageSize', String(state.pageSize));
        try {
            var body = await ui.requestJson('/api/buyer/consult-messages?' + params.toString());
            renderPage(body.data || {});
        } catch (error) {
            total.textContent = '共 0 条';
            empty.hidden = true;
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
