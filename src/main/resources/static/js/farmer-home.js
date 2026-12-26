(function () {
    'use strict';

    var ui = window.BuyerUi;
    var refreshButton = document.getElementById('overview-refresh');
    var loading = document.getElementById('overview-loading');
    var fields = {
        supplyTotal: document.getElementById('overview-supply-total'),
        supplyPending: document.getElementById('overview-supply-pending'),
        supplyApproved: document.getElementById('overview-supply-approved'),
        orderPending: document.getElementById('overview-order-pending'),
        orderShipping: document.getElementById('overview-order-shipping'),
        unreadMessage: document.getElementById('overview-unread-message')
    };

    var fieldNames = [
        'supplyTotal', 'supplyPending', 'supplyApproved',
        'orderPending', 'orderShipping', 'unreadMessage'
    ];

    function totalOf(body) {
        var total = body && body.data ? body.data.total : null;
        if (typeof total !== 'number' || !Number.isFinite(total) || total < 0) {
            return '—';
        }
        return String(total);
    }

    function unreadOf(body) {
        var unreadCount = body && body.data ? body.data.unreadCount : null;
        if (typeof unreadCount !== 'number' || !Number.isFinite(unreadCount)
                || unreadCount < 0) {
            return '—';
        }
        return String(unreadCount);
    }

    function showUnavailable() {
        fieldNames.forEach(function (name) {
            fields[name].textContent = '—';
        });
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
                ui.requestJson('/api/farmer/supplies?page=1&pageSize=1'),
                ui.requestJson('/api/farmer/supplies?auditStatus=0&page=1&pageSize=1'),
                ui.requestJson('/api/farmer/supplies?auditStatus=1&page=1&pageSize=1'),
                ui.requestJson('/api/orders/farmer?status=0&page=1&pageSize=1'),
                ui.requestJson('/api/orders/farmer?status=2&page=1&pageSize=1'),
                ui.requestJson('/api/chat/unread-count')
            ]);
            var firstError = null;
            var hasInvalidData = false;
            results.forEach(function (result, index) {
                var name = fieldNames[index];
                if (result.status !== 'fulfilled') {
                    if (!firstError) {
                        firstError = result.reason;
                    }
                    return;
                }
                var value = name === 'unreadMessage'
                    ? unreadOf(result.value) : totalOf(result.value);
                if (value === '—') {
                    hasInvalidData = true;
                }
                fields[name].textContent = value;
            });
            if (firstError) {
                ui.showError(firstError, '部分业务概览加载失败，请稍后重试。');
            } else if (hasInvalidData) {
                ui.showMessage('部分业务概览数据暂不可用，请稍后重试。', 'error');
            }
        } catch (error) {
            showUnavailable();
            ui.showError(error, '业务概览加载失败，请稍后重试。');
        } finally {
            loading.hidden = true;
            ui.setButtonBusy(refreshButton, false);
        }
    }

    refreshButton.addEventListener('click', loadOverview);
    loadOverview();
}());
