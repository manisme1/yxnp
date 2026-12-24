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

    function totalOf(body) {
        return body && body.data && body.data.total !== null && body.data.total !== undefined
            ? body.data.total : 0;
    }

    async function loadOverview() {
        if (refreshButton.disabled) {
            return;
        }
        ui.clearMessage();
        loading.hidden = false;
        ui.setButtonBusy(refreshButton, true, '刷新中…');
        try {
            var results = await Promise.all([
                ui.requestJson('/api/farmer/supplies?page=1&pageSize=1'),
                ui.requestJson('/api/farmer/supplies?auditStatus=0&page=1&pageSize=1'),
                ui.requestJson('/api/farmer/supplies?auditStatus=1&page=1&pageSize=1'),
                ui.requestJson('/api/orders/farmer?status=0&page=1&pageSize=1'),
                ui.requestJson('/api/orders/farmer?status=2&page=1&pageSize=1'),
                ui.requestJson('/api/farmer/consult-messages?isRead=0&page=1&pageSize=1')
            ]);
            fields.supplyTotal.textContent = totalOf(results[0]);
            fields.supplyPending.textContent = totalOf(results[1]);
            fields.supplyApproved.textContent = totalOf(results[2]);
            fields.orderPending.textContent = totalOf(results[3]);
            fields.orderShipping.textContent = totalOf(results[4]);
            fields.unreadMessage.textContent = totalOf(results[5]);
        } catch (error) {
            Object.keys(fields).forEach(function (key) {
                fields[key].textContent = '—';
            });
            ui.showError(error, '业务概览加载失败，请稍后重试。');
        } finally {
            loading.hidden = true;
            ui.setButtonBusy(refreshButton, false);
        }
    }

    refreshButton.addEventListener('click', loadOverview);
    loadOverview();
}());
