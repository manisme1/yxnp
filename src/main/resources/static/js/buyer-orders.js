(function () {
    'use strict';

    var ui = window.BuyerUi;
    var state = {page: 1, pageSize: 10};
    var filterForm = document.getElementById('order-filter-form');
    var statusFilter = document.getElementById('order-status-filter');
    var sortSelect = document.getElementById('order-sort');
    var loading = document.getElementById('orders-loading');
    var empty = document.getElementById('orders-empty');
    var list = document.getElementById('order-list');
    var total = document.getElementById('orders-total');
    var pagination = document.getElementById('orders-pagination');

    function addButton(container, label, handler) {
        var button = ui.element('button', 'btn btn-primary', label);
        button.type = 'button';
        button.addEventListener('click', function () {
            handler(button);
        });
        container.appendChild(button);
        return button;
    }

    function refreshAfterAction(button, url, successText) {
        return async function () {
            if (button.disabled) {
                return;
            }
            ui.clearMessage();
            ui.setButtonBusy(button, true, '处理中…');
            try {
                await ui.requestJson(url, {method: 'POST'});
                await loadOrders(state.page);
                ui.showMessage(successText, 'success');
            } catch (error) {
                ui.showError(error, '订单操作失败，请稍后重试。');
                ui.setButtonBusy(button, false);
            }
        };
    }

    function renderOrder(order) {
        var card = ui.element('article', 'order-card');
        var head = ui.element('div', 'order-card-head');
        head.appendChild(ui.element('h3', '', '订单 ' + ui.displayText(order.orderNo)));
        head.appendChild(ui.element('span', 'status-badge status-' + order.orderStatus,
            ui.orderStatusLabel(order.orderStatus)));
        card.appendChild(head);

        var grid = ui.element('div', 'order-card-grid');
        var item = order.item || {};
        var fields = [
            ['商品', ui.displayText(item.productName)],
            ['购买数量', ui.displayText(item.quantity)],
            ['订单金额', ui.formatAmount(order.orderAmount)],
            ['支付状态', ui.payStatusLabel(order.payStatus)],
            ['下单时间', ui.formatDateTime(order.createTime)]
        ];
        fields.forEach(function (field) {
            var line = document.createElement('p');
            line.appendChild(ui.element('strong', '', field[0]));
            line.appendChild(document.createTextNode(field[1]));
            grid.appendChild(line);
        });
        card.appendChild(grid);

        var actions = ui.element('div', 'order-card-actions');
        var detailLink = ui.element('a', 'btn btn-secondary', '查看详情');
        detailLink.href = '/buyer/orders/' + encodeURIComponent(order.orderId);
        actions.appendChild(detailLink);

        if (Number(order.orderStatus) === 1 && Number(order.payStatus) === 0) {
            var payButton = ui.element('button', 'btn btn-primary', '模拟支付');
            payButton.type = 'button';
            payButton.addEventListener('click', function () {
                if (payButton.disabled) {
                    return;
                }
                if (!window.confirm('确认对订单 ' + (order.orderNo || order.orderId) + ' 执行模拟支付吗？')) {
                    return;
                }
                refreshAfterAction(payButton, '/api/orders/' + encodeURIComponent(order.orderId) + '/pay',
                    '模拟支付成功，订单状态已更新。')();
            });
            actions.appendChild(payButton);
        }
        if (Number(order.orderStatus) === 3) {
            var receiveButton = ui.element('button', 'btn btn-primary', '确认收货');
            receiveButton.type = 'button';
            receiveButton.addEventListener('click', function () {
                if (receiveButton.disabled) {
                    return;
                }
                if (!window.confirm('确认已经收到该订单的商品吗？')) {
                    return;
                }
                refreshAfterAction(receiveButton, '/api/orders/' + encodeURIComponent(order.orderId) + '/receive',
                    '确认收货成功，订单已完成。')();
            });
            actions.appendChild(receiveButton);
        }
        card.appendChild(actions);
        return card;
    }

    function renderPage(data) {
        list.textContent = '';
        var records = Array.isArray(data.records) ? data.records : [];
        total.textContent = '共 ' + ui.displayText(data.total, '0') + ' 笔';
        empty.hidden = records.length !== 0;
        records.forEach(function (order) {
            list.appendChild(renderOrder(order));
        });
        ui.renderPagination(pagination, Number(data.page) || state.page,
            Number(data.totalPages) || 0, loadOrders);
    }

    async function loadOrders(page) {
        state.page = page || 1;
        ui.clearMessage();
        loading.hidden = false;
        empty.hidden = true;
        list.textContent = '';
        pagination.textContent = '';
        var params = new URLSearchParams();
        if (statusFilter.value) {
            params.set('status', statusFilter.value);
        }
        params.set('sort', sortSelect.value || 'newest');
        params.set('page', String(state.page));
        params.set('pageSize', String(state.pageSize));
        try {
            var body = await ui.requestJson('/api/orders/my?' + params.toString());
            renderPage(body.data || {});
        } catch (error) {
            total.textContent = '共 0 笔';
            empty.hidden = true;
            ui.showError(error, '订单加载失败，请稍后重试。');
        } finally {
            loading.hidden = true;
        }
    }

    filterForm.addEventListener('submit', function (event) {
        event.preventDefault();
        loadOrders(1);
    });

    document.getElementById('order-filter-reset').addEventListener('click', function () {
        statusFilter.value = '';
        sortSelect.value = 'newest';
        loadOrders(1);
    });

    loadOrders(1);
}());
