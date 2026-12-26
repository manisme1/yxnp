(function () {
    'use strict';

    var api = window.Yxnp;

    async function request(url, options) {
        try {
            return await api.requestJson(url, options);
        } catch (error) {
            if (error && error.status === 401) {
                window.location.assign('/login');
            }
            throw error;
        }
    }

    function showMessage(target, text, tone) {
        if (!target) {
            return;
        }
        target.textContent = text || '';
        target.className = 'notice' + (tone ? ' ' + tone : '');
        target.hidden = !text;
    }

    function errorText(error, fallback) {
        return error && error.message ? error.message : (fallback || '操作失败，请稍后重试。');
    }

    function text(value, fallback) {
        return value === null || value === undefined || value === '' ? fallback : String(value);
    }

    function formatDateTime(value) {
        if (!value) {
            return '—';
        }
        var normalized = String(value).replace('T', ' ');
        return normalized.length > 19 ? normalized.substring(0, 19) : normalized;
    }

    function formatAmount(value) {
        if (value === null || value === undefined || value === '') {
            return '—';
        }
        var number = Number(value);
        if (!isFinite(number)) {
            return '—';
        }
        return '¥ ' + number.toFixed(2);
    }

    function formatInteger(value) {
        if (value === null || value === undefined || value === '') {
            return '—';
        }
        var number = Number(value);
        if (!isFinite(number)) {
            return '—';
        }
        return number.toLocaleString('zh-CN');
    }

    function appendCell(row, value, className) {
        var cell = document.createElement('td');
        if (className) {
            cell.className = className;
        }
        cell.textContent = text(value, '—');
        row.appendChild(cell);
        return cell;
    }

    function createBadge(label, modifier) {
        var badge = document.createElement('span');
        badge.className = 'status-badge' + (modifier ? ' ' + modifier : '');
        badge.textContent = label;
        return badge;
    }

    function setButtonBusy(button, busy, busyText) {
        if (!button) {
            return;
        }
        if (busy) {
            if (!button.getAttribute('data-idle-text')) {
                button.setAttribute('data-idle-text', button.textContent);
            }
            button.disabled = true;
            if (busyText) {
                button.textContent = busyText;
            }
            return;
        }
        button.disabled = false;
        var idleText = button.getAttribute('data-idle-text');
        if (idleText) {
            button.textContent = idleText;
        }
    }

    window.AdminUi = {
        request: request,
        showMessage: showMessage,
        errorText: errorText,
        text: text,
        formatDateTime: formatDateTime,
        formatAmount: formatAmount,
        formatInteger: formatInteger,
        appendCell: appendCell,
        createBadge: createBadge,
        refreshBusinessBadges: api.refreshBusinessBadges,
        refreshAdminSupplyBadge: api.refreshAdminSupplyBadge,
        refreshAdminDemandBadge: api.refreshAdminDemandBadge,
        setButtonBusy: setButtonBusy
    };
}());
