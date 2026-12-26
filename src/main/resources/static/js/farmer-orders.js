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

    function refreshAfterAction(button, url, successText, refreshOrderBadge) {
        return async function () {
            if (button.disabled) {
                return;
            }
            ui.clearMessage();
            ui.setButtonBusy(button, true, '处理中…');
            try {
                await ui.requestJson(url, {method: 'POST'});
                await loadOrders(state.page);
                if (refreshOrderBadge && typeof ui.refreshOrderBadge === 'function') {
                    await ui.refreshOrderBadge();
                }
                ui.showMessage(successText, 'success');
            } catch (error) {
                ui.showError(error, '订单操作失败，请稍后重试。');
                ui.setButtonBusy(button, false);
            }
        };
    }

    function appendOrderStatus(container, order) {
        container.appendChild(ui.element('span', 'status-badge status-' + order.orderStatus,
            ui.orderStatusLabel(order.orderStatus)));
        container.appendChild(ui.element('span', 'farmer-order-pay-state',
            '支付状态：' + ui.payStatusLabel(order.payStatus)));
    }

    function buildOrderActions(order) {
        var actions = ui.element('div', 'order-card-actions farmer-order-actions');
        var detailLink = ui.element('a', 'btn btn-secondary', '查看详情');
        detailLink.href = '/farmer/orders/' + encodeURIComponent(order.orderId);
        actions.appendChild(detailLink);

        if (Number(order.orderStatus) === 0) {
            var confirmButton = ui.element('button', 'btn btn-primary', '确认订单');
            confirmButton.type = 'button';
            confirmButton.addEventListener('click', function () {
                if (confirmButton.disabled) {
                    return;
                }
                if (!window.confirm('确认接受订单 ' + (order.orderNo || order.orderId) + ' 吗？')) {
                    return;
                }
                refreshAfterAction(confirmButton,
                    '/api/orders/' + encodeURIComponent(order.orderId) + '/confirm',
                    '订单已确认，等待采购商支付。', true)();
            });
            actions.appendChild(confirmButton);
        }
        if (Number(order.orderStatus) === 2 && Number(order.payStatus) === 1) {
            var shipButton = ui.element('button', 'btn btn-primary', '发货');
            shipButton.type = 'button';
            shipButton.addEventListener('click', function () {
                if (shipButton.disabled) {
                    return;
                }
                if (!window.confirm('确认订单 ' + (order.orderNo || order.orderId) + ' 已发货吗？')) {
                    return;
                }
                refreshAfterAction(shipButton,
                    '/api/orders/' + encodeURIComponent(order.orderId) + '/ship',
                    '发货成功，等待采购商确认收货。', true)();
            });
            actions.appendChild(shipButton);
        }
        return actions;
    }

    function renderOrderRow(order) {
        var row = document.createElement('tr');
        row.appendChild(ui.element('td', 'farmer-order-no', ui.displayText(order.orderNo)));

        var item = order.item || {};
        row.appendChild(ui.element('td', 'farmer-order-product', ui.displayText(item.productName)));
        row.appendChild(ui.element('td', 'farmer-order-quantity', ui.displayText(item.quantity)));
        row.appendChild(ui.element('td', 'farmer-order-amount', ui.formatAmount(order.orderAmount)));

        var buyerCell = ui.element('td', 'farmer-order-buyer');
        buyerCell.appendChild(ui.element('span', 'farmer-order-buyer-name',
            ui.displayText(order.contactName)));
        buyerCell.appendChild(ui.element('span', 'farmer-order-buyer-phone',
            ui.displayText(order.contactPhone)));
        row.appendChild(buyerCell);

        var statusCell = ui.element('td', 'farmer-order-status-cell');
        appendOrderStatus(statusCell, order);
        row.appendChild(statusCell);
        row.appendChild(ui.element('td', 'farmer-order-time', ui.formatDateTime(order.createTime)));

        var actionsCell = ui.element('td', 'farmer-order-action-cell');
        actionsCell.appendChild(buildOrderActions(order));
        row.appendChild(actionsCell);
        return row;
    }

    function renderOrderCard(order) {
        var card = ui.element('article', 'order-card farmer-order-card');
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
            ['采购商联系人', ui.displayText(order.contactName)],
            ['联系电话', ui.displayText(order.contactPhone)],
            ['下单时间', ui.formatDateTime(order.createTime)]
        ];
        fields.forEach(function (field) {
            var line = document.createElement('p');
            line.appendChild(ui.element('strong', '', field[0]));
            line.appendChild(document.createTextNode(field[1]));
            grid.appendChild(line);
        });
        card.appendChild(grid);
        card.appendChild(buildOrderActions(order));
        return card;
    }

    function renderPage(data) {
        list.textContent = '';
        var records = Array.isArray(data.records) ? data.records : [];
        total.textContent = '共 ' + ui.displayText(data.total, '0') + ' 笔';
        empty.hidden = records.length !== 0;
        if (records.length > 0) {
            var tableWrap = ui.element('div', 'farmer-order-table-wrap');
            var table = document.createElement('table');
            table.className = 'farmer-order-table';
            table.setAttribute('aria-label', '农户订单列表');
            var thead = document.createElement('thead');
            var headRow = document.createElement('tr');
            ['订单编号', '商品', '数量', '金额', '采购商', '订单状态', '下单时间', '操作']
                .forEach(function (label) {
                    var th = document.createElement('th');
                    th.scope = 'col';
                    th.textContent = label;
                    headRow.appendChild(th);
                });
            thead.appendChild(headRow);
            var tbody = document.createElement('tbody');
            records.forEach(function (order) {
                tbody.appendChild(renderOrderRow(order));
            });
            table.appendChild(thead);
            table.appendChild(tbody);
            tableWrap.appendChild(table);
            list.appendChild(tableWrap);

            var cards = ui.element('div', 'farmer-order-cards');
            records.forEach(function (order) {
                cards.appendChild(renderOrderCard(order));
            });
            list.appendChild(cards);
        }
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
            var body = await ui.requestJson('/api/orders/farmer?' + params.toString());
            renderPage(body.data || {});
            return true;
        } catch (error) {
            total.textContent = '共 0 笔';
            empty.hidden = true;
            ui.showError(error, '订单加载失败，请稍后重试。');
            return false;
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

    loadOrders(1).then(function (loaded) {
        if (loaded && typeof ui.markFarmerCompletedOrdersRead === 'function') {
            ui.markFarmerCompletedOrdersRead();
        }
    });
}());
