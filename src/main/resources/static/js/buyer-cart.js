(function () {
    'use strict';

    var ui = window.BuyerUi;
    var loading = document.getElementById('cart-loading');
    var empty = document.getElementById('cart-empty');
    var content = document.getElementById('cart-content');
    var cartBody = document.getElementById('cart-body');
    var cartTotal = document.getElementById('cart-total');
    var clearButton = document.getElementById('cart-clear-button');
    var checkoutForm = document.getElementById('checkout-form');
    var checkoutButton = document.getElementById('checkout-submit');
    var resultSection = document.getElementById('checkout-result');
    var resultSummary = document.getElementById('checkout-summary');
    var resultList = document.getElementById('checkout-result-list');
    var checkoutKey = null;
    var checkoutSignature = null;

    function renderCart(cart) {
        var items = cart && Array.isArray(cart.items) ? cart.items : [];
        cartBody.textContent = '';
        if (items.length === 0) {
            content.hidden = true;
            empty.hidden = false;
            cartTotal.textContent = '¥ 0.00';
            checkoutButton.disabled = true;
            return;
        }
        empty.hidden = true;
        content.hidden = false;
        cartTotal.textContent = ui.formatAmount(cart.totalAmount);
        checkoutButton.disabled = false;

        items.forEach(function (item) {
            var row = document.createElement('tr');

            var productCell = document.createElement('td');
            productCell.appendChild(ui.element('span', 'cart-product-name',
                item.productName || ('供应 #' + item.supplyId)));
            productCell.appendChild(ui.element('span', 'cart-product-note',
                '分类：' + ui.displayText(item.categoryName)
                + '　农户：' + ui.displayText(item.farmerName)));
            if (item.origin) {
                productCell.appendChild(ui.element('span', 'cart-product-note',
                    '产地：' + item.origin));
            }
            if (item.available === false) {
                productCell.appendChild(ui.element('span', 'cart-product-note',
                    '当前不可购买：' + ui.displayText(item.unavailableReason, '供应状态已变化')));
            }
            row.appendChild(productCell);

            var priceCell = document.createElement('td');
            priceCell.textContent = ui.formatAmount(item.price)
                + ' / ' + ui.displayText(item.unit, '');
            row.appendChild(priceCell);

            var quantityCell = document.createElement('td');
            var quantityInput = document.createElement('input');
            quantityInput.className = 'quantity-input';
            quantityInput.type = 'number';
            quantityInput.min = '1';
            quantityInput.step = '1';
            quantityInput.value = item.quantity;
            quantityInput.setAttribute('aria-label', (item.productName || '商品') + '的购买数量');
            if (item.available === false) {
                quantityInput.disabled = true;
            }
            quantityCell.appendChild(quantityInput);
            row.appendChild(quantityCell);

            row.appendChild(ui.element('td', '', ui.formatAmount(item.subtotal)));

            var actionCell = document.createElement('td');
            var actions = ui.element('div', 'cart-actions');
            var updateButton = ui.element('button', 'btn btn-secondary', '更新');
            updateButton.type = 'button';
            updateButton.disabled = item.available === false;
            updateButton.addEventListener('click', function () {
                updateQuantity(item, quantityInput, updateButton);
            });
            var deleteButton = ui.element('button', 'btn btn-secondary', '删除');
            deleteButton.type = 'button';
            deleteButton.addEventListener('click', function () {
                removeItem(item, deleteButton);
            });
            actions.appendChild(updateButton);
            actions.appendChild(deleteButton);
            actionCell.appendChild(actions);
            row.appendChild(actionCell);

            cartBody.appendChild(row);
        });
    }

    function renderCartData(data) {
        var cart = data || {items: [], totalAmount: 0};
        renderCart(cart);
        ui.applyCartBadgeFromCart(cart);
        return cart;
    }

    async function loadCart() {
        ui.clearMessage();
        resultSection.hidden = true;
        loading.hidden = false;
        try {
            var body = await ui.requestJson('/api/buyer/cart');
            renderCartData(body.data);
        } catch (error) {
            content.hidden = true;
            empty.hidden = true;
            ui.applyCartBadgeFromCart(null);
            ui.showError(error, '购物车加载失败，请稍后重试。');
        } finally {
            loading.hidden = true;
        }
    }

    async function updateQuantity(item, input, button) {
        ui.clearMessage();
        var quantity = Number(input.value);
        if (!Number.isInteger(quantity) || quantity <= 0) {
            ui.showMessage('购买数量必须是大于 0 的整数。', 'error');
            input.focus();
            return;
        }
        ui.setButtonBusy(button, true, '更新中…');
        try {
            var body = await ui.requestJson('/api/buyer/cart/items/' + encodeURIComponent(item.supplyId), {
                method: 'PUT',
                body: {quantity: quantity}
            });
            resultSection.hidden = true;
            renderCartData(body.data);
            ui.showMessage('购买数量已更新。', 'success');
        } catch (error) {
            ui.showError(error, '更新数量失败，请稍后重试。');
            ui.setButtonBusy(button, false);
        }
    }

    async function removeItem(item, button) {
        if (button.disabled) {
            return;
        }
        if (!window.confirm('确认从购物车中删除“' + (item.productName || '该商品') + '”吗？')) {
            return;
        }
        ui.clearMessage();
        ui.setButtonBusy(button, true, '删除中…');
        try {
            var body = await ui.requestJson('/api/buyer/cart/items/' + encodeURIComponent(item.supplyId), {
                method: 'DELETE'
            });
            resultSection.hidden = true;
            renderCartData(body.data);
            ui.showMessage('商品已从购物车删除。', 'success');
        } catch (error) {
            ui.showError(error, '删除商品失败，请稍后重试。');
            ui.setButtonBusy(button, false);
        }
    }

    function renderCheckoutResult(data) {
        var results = data && Array.isArray(data.results) ? data.results : [];
        resultSummary.textContent = '成功 ' + ui.displayText(data.successCount, '0')
            + ' 笔，失败 ' + ui.displayText(data.failureCount, '0') + ' 笔。';
        resultList.textContent = '';
        results.forEach(function (result) {
            var item = ui.element('div', 'result-item'
                + (result.success ? '' : ' result-failure'));
            var title = '供应 #' + ui.displayText(result.supplyId)
                + (result.productName ? ' · ' + result.productName : '');
            item.appendChild(ui.element('strong', '', title));
            if (result.success) {
                item.appendChild(ui.element('p', '',
                    (result.replayed ? '成功（重复请求重放）' : '成功')
                    + '：订单号 ' + ui.displayText(result.orderNo)
                    + '，金额 ' + ui.formatAmount(result.orderAmount)));
                if (result.orderId) {
                    var link = ui.element('a', 'btn btn-secondary', '查看订单');
                    link.href = '/buyer/orders/' + encodeURIComponent(result.orderId);
                    item.appendChild(link);
                }
            } else {
                item.appendChild(ui.element('p', '',
                    '失败：' + ui.displayText(result.errorMessage, '下单失败，请稍后重试。')));
            }
            resultList.appendChild(item);
        });
        resultSection.hidden = false;
    }

    checkoutForm.addEventListener('submit', async function (event) {
        event.preventDefault();
        ui.clearMessage();
        if (checkoutButton.disabled) {
            return;
        }
        var payload = {
            contactName: document.getElementById('checkout-contact-name').value.trim(),
            contactPhone: document.getElementById('checkout-contact-phone').value.trim(),
            shippingAddress: document.getElementById('checkout-shipping-address').value.trim()
        };
        if (!payload.contactName || !payload.contactPhone || !payload.shippingAddress) {
            ui.showMessage('请完整填写联系人、联系电话和收货地址。', 'error');
            return;
        }
        var signature = JSON.stringify(payload);
        if (!checkoutKey || signature !== checkoutSignature) {
            checkoutKey = ui.newIdempotencyKey();
            checkoutSignature = signature;
        }
        var currentKey = checkoutKey;
        ui.setButtonBusy(checkoutButton, true, '结算中…');
        try {
            var body = await ui.requestJson('/api/buyer/cart/checkout', {
                method: 'POST',
                headers: {'Idempotency-Key': currentKey},
                body: payload
            });
            checkoutKey = null;
            checkoutSignature = null;
            renderCheckoutResult(body.data || {});
            if (body.data && body.data.cart) {
                renderCart(body.data.cart);
                ui.applyCartBadgeFromCart(body.data.cart);
            } else {
                ui.refreshCartBadge();
            }
            ui.showMessage('结算请求已处理，请查看下方结果。', 'success');
        } catch (error) {
            if (error && error.status >= 400 && error.status < 500) {
                checkoutKey = null;
                checkoutSignature = null;
            }
            ui.showError(error, '结算失败，请稍后重试。');
        } finally {
            ui.setButtonBusy(checkoutButton, false);
        }
    });

    clearButton.addEventListener('click', async function () {
        if (clearButton.disabled) {
            return;
        }
        if (!window.confirm('确认清空购物车中的全部商品吗？')) {
            return;
        }
        ui.clearMessage();
        ui.setButtonBusy(clearButton, true, '清空中…');
        try {
            var body = await ui.requestJson('/api/buyer/cart', {method: 'DELETE'});
            resultSection.hidden = true;
            renderCartData(body.data);
            ui.showMessage('购物车已清空。', 'success');
        } catch (error) {
            ui.showError(error, '清空购物车失败，请稍后重试。');
            ui.setButtonBusy(clearButton, false);
        }
    });

    loadCart();
}());
