(function () {
    'use strict';

    var ui = window.BuyerUi;
    var orderId = Number(document.body.getAttribute('data-order-id'));
    var loading = document.getElementById('order-detail-loading');
    var unavailable = document.getElementById('order-detail-unavailable');
    var content = document.getElementById('order-detail-content');
    var confirmButton = document.getElementById('order-detail-confirm-button');
    var shipButton = document.getElementById('order-detail-ship-button');

    function setText(id, value) {
        document.getElementById(id).textContent = ui.displayText(value);
    }

    function renderOrder(order) {
        setText('order-detail-no', order.orderNo);
        setText('order-detail-amount', ui.formatAmount(order.orderAmount));
        setText('order-detail-status-text', ui.orderStatusLabel(order.orderStatus));
        setText('order-detail-pay-status', ui.payStatusLabel(order.payStatus));
        setText('order-detail-pay-method', ui.payMethodLabel(order.payMethod));
        setText('order-detail-create-time', ui.formatDateTime(order.createTime));
        setText('order-detail-pay-time', ui.formatDateTime(order.payTime));
        setText('order-detail-ship-time', ui.formatDateTime(order.shipTime));
        setText('order-detail-receive-time', ui.formatDateTime(order.receiveTime));
        setText('order-detail-contact-name', order.contactName);
        setText('order-detail-contact-phone', order.contactPhone);
        setText('order-detail-address', order.shippingAddress);
        setText('order-detail-farmer-id', order.farmerId);
        setText('order-detail-buyer-id', order.buyerId);

        var statusBadge = document.getElementById('order-detail-status');
        statusBadge.textContent = ui.orderStatusLabel(order.orderStatus);
        statusBadge.className = 'status-badge status-' + order.orderStatus;

        var item = order.item || {};
        setText('order-item-name', item.productName);
        setText('order-item-price', ui.formatAmount(item.productPrice));
        setText('order-item-quantity', item.quantity);
        setText('order-item-subtotal', ui.formatAmount(item.subtotal));
        confirmButton.hidden = Number(order.orderStatus) !== 0;
        shipButton.hidden = !(Number(order.orderStatus) === 2 && Number(order.payStatus) === 1);
        content.hidden = false;
    }

    async function loadDetail() {
        if (!Number.isInteger(orderId) || orderId <= 0) {
            loading.hidden = true;
            unavailable.hidden = false;
            return;
        }
        ui.clearMessage();
        try {
            var body = await ui.requestJson('/api/orders/' + orderId);
            if (!body.data) {
                throw new Error('订单不存在，或你无权查看该订单。');
            }
            renderOrder(body.data);
            return true;
        } catch (error) {
            unavailable.hidden = false;
            content.hidden = true;
            if (error && error.status !== 401) {
                unavailable.textContent = error.message || '订单不存在，或你无权查看该订单。';
            }
            return false;
        } finally {
            loading.hidden = true;
        }
    }

    async function performAction(button, path, successText, confirmText, refreshOrderBadge) {
        if (button.disabled) {
            return;
        }
        if (!window.confirm(confirmText)) {
            return;
        }
        ui.clearMessage();
        ui.setButtonBusy(button, true, '处理中…');
        try {
            await ui.requestJson(path, {method: 'POST'});
            await loadDetail();
            if (refreshOrderBadge && typeof ui.refreshOrderBadge === 'function') {
                await ui.refreshOrderBadge();
            }
            ui.showMessage(successText, 'success');
        } catch (error) {
            ui.showError(error, '订单操作失败，请稍后重试。');
        } finally {
            ui.setButtonBusy(button, false);
        }
    }

    confirmButton.addEventListener('click', function () {
        performAction(confirmButton, '/api/orders/' + orderId + '/confirm',
            '订单已确认，等待采购商支付。', '确认接受该采购订单吗？', true);
    });

    shipButton.addEventListener('click', function () {
        performAction(shipButton, '/api/orders/' + orderId + '/ship',
            '发货成功，等待采购商确认收货。', '确认该订单已经发货吗？', true);
    });

    loadDetail().then(function (loaded) {
        if (loaded && typeof ui.markFarmerCompletedOrdersRead === 'function') {
            ui.markFarmerCompletedOrdersRead();
        }
    });
}());
