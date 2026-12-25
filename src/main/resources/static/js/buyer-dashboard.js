(function () {
    'use strict';

    var ui = window.BuyerUi;
    var refreshButton = document.getElementById('buyer-overview-refresh');
    var loading = document.getElementById('buyer-overview-loading');
    var fields = {
        supplyTotal: document.getElementById('buyer-overview-supply-total'),
        cartItems: document.getElementById('buyer-overview-cart-items'),
        orderTotal: document.getElementById('buyer-overview-order-total'),
        demandTotal: document.getElementById('buyer-overview-demand-total'),
        demandPending: document.getElementById('buyer-overview-demand-pending'),
        messageTotal: document.getElementById('buyer-overview-message-total')
    };

    var fieldNames = [
        'supplyTotal', 'cartItems', 'orderTotal',
        'demandTotal', 'demandPending', 'messageTotal'
    ];

    function totalOf(body) {
        var total = body && body.data ? body.data.total : null;
        if (typeof total !== 'number' || !Number.isFinite(total) || total < 0) {
            return '—';
        }
        return String(total);
    }

    function availableCartItemCount(body) {
        var items = body && body.data ? body.data.items : null;
        if (!Array.isArray(items)) {
            return '—';
        }
        return String(items.filter(function (item) {
            return item && item.available === true;
        }).length);
    }

    function setUnavailable(name) {
        var field = fields[name];
        field.textContent = '—';
        field.setAttribute('data-state', 'unavailable');
    }

    function showUnavailable() {
        fieldNames.forEach(setUnavailable);
    }

    async function loadOverview() {
        if (refreshButton.disabled) {
            return;
        }
        ui.clearMessage();
        loading.hidden = false;
        ui.setButtonBusy(refreshButton, true, '刷新中…');
        showUnavailable();
        try {
            var results = await Promise.allSettled([
                ui.requestJson('/api/buyer/supplies?page=1&pageSize=1'),
                ui.requestJson('/api/buyer/cart'),
                ui.requestJson('/api/orders/my?page=1&pageSize=1'),
                ui.requestJson('/api/buyer/demands?page=1&pageSize=1'),
                ui.requestJson('/api/buyer/demands?page=1&pageSize=1&auditStatus=0'),
                ui.requestJson('/api/buyer/consult-messages?page=1&pageSize=1')
            ]);
            var hasError = false;
            var hasInvalidData = false;
            results.forEach(function (result, index) {
                var name = fieldNames[index];
                if (result.status !== 'fulfilled') {
                    hasError = true;
                    return;
                }
                var value = name === 'cartItems'
                    ? availableCartItemCount(result.value)
                    : totalOf(result.value);
                var field = fields[name];
                field.textContent = value;
                field.setAttribute('data-state', value === '—' ? 'unavailable' : 'ready');
                if (value === '—') {
                    hasInvalidData = true;
                }
            });
            if (hasError) {
                ui.showMessage('部分业务概览加载失败，请稍后重试。', 'error');
            } else if (hasInvalidData) {
                ui.showMessage('部分业务概览数据暂不可用，请稍后重试。', 'error');
            }
        } catch (error) {
            showUnavailable();
            ui.showMessage('业务概览加载失败，请稍后重试。', 'error');
        } finally {
            loading.hidden = true;
            ui.setButtonBusy(refreshButton, false);
        }
    }

    refreshButton.addEventListener('click', loadOverview);
    loadOverview();
}());
