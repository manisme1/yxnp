(function () {
    'use strict';

    var ui = window.BuyerUi;
    var supplyId = Number(document.body.getAttribute('data-supply-id'));
    var loading = document.getElementById('supply-detail-loading');
    var unavailable = document.getElementById('supply-detail-unavailable');
    var content = document.getElementById('supply-detail-content');
    var addCartForm = document.getElementById('add-cart-form');
    var quantityInput = document.getElementById('add-cart-quantity');
    var addCartButton = document.getElementById('add-cart-submit');
    var currentSupply = null;

    function setField(id, value) {
        document.getElementById(id).textContent = ui.displayText(value);
    }

    function renderSupply(supply) {
        ui.fillDetailImage(document.getElementById('supply-detail-image'),
            supply.imageUrl, supply.productName);
        setField('supply-detail-name', supply.productName);
        setField('supply-detail-category', supply.categoryName);
        setField('supply-detail-price', ui.formatAmount(supply.price) + ' / ' + ui.displayText(supply.unit, ''));
        setField('supply-detail-stock', ui.displayText(supply.stock) + ' ' + ui.displayText(supply.unit, ''));
        setField('supply-detail-origin', supply.origin);
        setField('supply-detail-farmer', supply.farmerRealName || supply.farmerUsername);
        setField('supply-detail-description', supply.description);
        var messageLink = document.getElementById('supply-message-link');
        messageLink.href = '/buyer/messages?supplyId=' + encodeURIComponent(supply.id);
        var stockNumber = Number(supply.stock);
        if (isFinite(stockNumber) && stockNumber <= 0) {
            addCartButton.disabled = true;
            addCartButton.textContent = '暂时缺货';
        } else if (isFinite(stockNumber)) {
            quantityInput.max = String(Math.floor(stockNumber));
        }
        content.hidden = false;
    }

    async function loadDetail() {
        if (!Number.isInteger(supplyId) || supplyId <= 0) {
            loading.hidden = true;
            unavailable.hidden = false;
            return;
        }
        try {
            var body = await ui.requestJson('/api/buyer/supplies/' + supplyId);
            currentSupply = body.data;
            if (!currentSupply) {
                throw new Error('该供应信息不存在或当前不可购买。');
            }
            renderSupply(currentSupply);
        } catch (error) {
            unavailable.hidden = false;
            content.hidden = true;
            if (error && error.status !== 401) {
                unavailable.textContent = error.message || '该供应信息不存在或当前不可购买。';
            }
        } finally {
            loading.hidden = true;
        }
    }

    addCartForm.addEventListener('submit', async function (event) {
        event.preventDefault();
        ui.clearMessage();
        var quantity = Number(quantityInput.value);
        if (!Number.isInteger(quantity) || quantity <= 0) {
            ui.showMessage('购买数量必须是大于 0 的整数。', 'error');
            return;
        }
        if (currentSupply && Number(currentSupply.stock) >= 0 && quantity > Number(currentSupply.stock)) {
            ui.showMessage('购买数量不能超过当前库存。', 'error');
            return;
        }
        ui.setButtonBusy(addCartButton, true, '加入中…');
        try {
            var body = await ui.requestJson('/api/buyer/cart/items', {
                method: 'POST',
                body: {supplyInfoId: supplyId, quantity: quantity}
            });
            ui.applyCartBadgeFromCart(body.data);
            ui.showMessage('已加入购物车，可前往购物车调整数量并结算。', 'success');
        } catch (error) {
            ui.showError(error, '加入购物车失败，请稍后重试。');
        } finally {
            ui.setButtonBusy(addCartButton, false);
        }
    });

    loadDetail();
}());
