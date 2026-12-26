(function () {
    'use strict';

    var api = window.Yxnp;
    var ORDER_STATUS_LABELS = ['新建未支付', '农户确认未支付', '已支付', '已发货', '已收货'];
    var AUDIT_STATUS_LABELS = ['待审核', '已通过', '已拒绝'];

    function messageElement() {
        return document.getElementById('page-message');
    }

    function showMessage(text, tone) {
        api.showMessage(messageElement(), text, tone);
    }

    function clearMessage() {
        api.clearMessage(messageElement());
    }

    function showError(error, fallback) {
        var message = error && error.message ? error.message : (fallback || '操作失败，请稍后重试。');
        showMessage(message, 'error');
    }

    async function requestJson(url, options) {
        try {
            return await api.requestJson(url, options);
        } catch (error) {
            if (error && error.status === 401) {
                api.clearAuthState();
                window.location.assign('/login');
            }
            throw error;
        }
    }

    function element(tag, className, text) {
        var node = document.createElement(tag);
        if (className) {
            node.className = className;
        }
        if (text !== undefined && text !== null) {
            node.textContent = String(text);
        }
        return node;
    }

    function displayText(value, fallback) {
        if (value === null || value === undefined || value === '') {
            return fallback === undefined ? '—' : fallback;
        }
        return String(value);
    }

    function formatAmount(value) {
        if (value === null || value === undefined || value === '') {
            return '—';
        }
        var number = Number(value);
        return isFinite(number) ? '¥ ' + number.toFixed(2) : '—';
    }

    function formatDateTime(value) {
        if (value === null || value === undefined || value === '') {
            return '—';
        }
        return String(value).replace('T', ' ').replace(/\.\d+$/, '');
    }

    function formatDate(value) {
        if (value === null || value === undefined || value === '') {
            return '—';
        }
        return String(value).substring(0, 10);
    }

    function orderStatusLabel(status) {
        var index = Number(status);
        if (index >= 0 && index < ORDER_STATUS_LABELS.length && Number.isInteger(index)) {
            return ORDER_STATUS_LABELS[index];
        }
        return '未知状态';
    }

    function auditStatusLabel(status) {
        var index = Number(status);
        if (index >= 0 && index < AUDIT_STATUS_LABELS.length && Number.isInteger(index)) {
            return AUDIT_STATUS_LABELS[index];
        }
        return '未知状态';
    }

    function payStatusLabel(status) {
        return Number(status) === 1 ? '已支付' : (Number(status) === 0 ? '未支付' : '—');
    }

    function payMethodLabel(method) {
        if (!method) {
            return '—';
        }
        return String(method).toUpperCase() === 'SIMULATED' ? '模拟支付' : String(method);
    }

    function setButtonBusy(button, busy, busyLabel) {
        if (!button) {
            return;
        }
        if (busy) {
            if (!button.dataset.idleLabel) {
                button.dataset.idleLabel = button.textContent;
            }
            button.disabled = true;
            if (busyLabel) {
                button.textContent = busyLabel;
            }
        } else {
            button.disabled = false;
            if (button.dataset.idleLabel) {
                button.textContent = button.dataset.idleLabel;
            }
        }
    }

    function renderPagination(container, page, totalPages, onChange) {
        if (!container) {
            return;
        }
        container.textContent = '';
        if (!totalPages || totalPages <= 1) {
            return;
        }
        var previous = element('button', 'btn btn-secondary', '上一页');
        previous.type = 'button';
        previous.disabled = page <= 1;
        previous.addEventListener('click', function () {
            if (page > 1) {
                onChange(page - 1);
            }
        });
        var status = element('span', 'pagination-status', '第 ' + page + ' / ' + totalPages + ' 页');
        var next = element('button', 'btn btn-secondary', '下一页');
        next.type = 'button';
        next.disabled = page >= totalPages;
        next.addEventListener('click', function () {
            if (page < totalPages) {
                onChange(page + 1);
            }
        });
        container.appendChild(previous);
        container.appendChild(status);
        container.appendChild(next);
    }

    function renderImage(container, url, alt) {
        container.textContent = '';
        if (url) {
            var image = document.createElement('img');
            image.src = url;
            image.alt = alt || '供应商品图片';
            image.addEventListener('error', function () {
                container.textContent = '';
                container.appendChild(element('span', 'supply-image-placeholder', '暂无图片'));
            });
            container.appendChild(image);
        } else {
            container.appendChild(element('span', 'supply-image-placeholder', '暂无图片'));
        }
    }

    function supplyImage(url, alt) {
        var wrapper = element('div', 'supply-image-wrap');
        renderImage(wrapper, url, alt);
        return wrapper;
    }

    function fillDetailImage(container, url, alt) {
        renderImage(container, url, alt);
    }

    function populateCategorySelect(select, categories, placeholder) {
        select.textContent = '';
        var first = document.createElement('option');
        first.value = '';
        first.textContent = placeholder || '请选择分类';
        select.appendChild(first);
        (categories || []).forEach(function (category) {
            var option = document.createElement('option');
            option.value = String(category.id);
            option.textContent = category.categoryName;
            select.appendChild(option);
        });
    }

    async function loadEnabledCategories() {
        var body = await requestJson('/api/categories/enabled');
        return Array.isArray(body.data) ? body.data : [];
    }

    function newIdempotencyKey() {
        var cryptoObject = window.crypto || window.msCrypto;
        if (cryptoObject && typeof cryptoObject.randomUUID === 'function') {
            return cryptoObject.randomUUID();
        }
        var bytes = new Uint8Array(16);
        if (cryptoObject && typeof cryptoObject.getRandomValues === 'function') {
            cryptoObject.getRandomValues(bytes);
        } else {
            for (var index = 0; index < bytes.length; index += 1) {
                bytes[index] = Math.floor(Math.random() * 256);
            }
        }
        bytes[6] = (bytes[6] & 0x0f) | 0x40;
        bytes[8] = (bytes[8] & 0x3f) | 0x80;
        var parts = [];
        for (var offset = 0; offset < 16; offset += 1) {
            parts.push((bytes[offset] + 0x100).toString(16).substring(1));
        }
        return parts[0] + parts[1] + '-' + parts[2] + parts[3] + '-' + parts[4] + parts[5]
            + '-' + parts[6] + parts[7] + '-' + parts[8] + parts[9] + parts[10] + parts[11]
            + parts[12] + parts[13] + parts[14] + parts[15];
    }

    window.BuyerUi = {
        clearMessage: clearMessage,
        displayText: displayText,
        element: element,
        fillDetailImage: fillDetailImage,
        formatAmount: formatAmount,
        formatDate: formatDate,
        formatDateTime: formatDateTime,
        auditStatusLabel: auditStatusLabel,
        loadEnabledCategories: loadEnabledCategories,
        newIdempotencyKey: newIdempotencyKey,
        orderStatusLabel: orderStatusLabel,
        payMethodLabel: payMethodLabel,
        payStatusLabel: payStatusLabel,
        populateCategorySelect: populateCategorySelect,
        applyCartBadgeFromCart: api.applyCartBadgeFromCart,
        applyOrderBadgeFromPage: api.applyOrderBadgeFromPage,
        refreshBusinessBadges: api.refreshBusinessBadges,
        refreshCartBadge: api.refreshCartBadge,
        refreshOrderBadge: api.refreshOrderBadge,
        refreshFarmerSupplyBadge: api.refreshFarmerSupplyBadge,
        refreshBuyerDemandBadge: api.refreshBuyerDemandBadge,
        refreshAdminSupplyBadge: api.refreshAdminSupplyBadge,
        refreshAdminDemandBadge: api.refreshAdminDemandBadge,
        renderPagination: renderPagination,
        requestJson: requestJson,
        setButtonBusy: setButtonBusy,
        showError: showError,
        showMessage: showMessage,
        supplyImage: supplyImage
    };
}());
