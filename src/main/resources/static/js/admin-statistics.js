(function () {
    'use strict';

    var API_URL = '/api/admin/statistics/overview';
    var STATUS_LABELS = ['待确认', '已确认待支付', '已支付待发货', '已发货', '已完成'];
    var state = {
        requestId: 0
    };
    var elements = {
        adminName: document.getElementById('current-admin-name'),
        refreshButton: document.getElementById('refresh-button'),
        message: document.getElementById('message'),
        content: document.getElementById('statistics-content'),
        statusBody: document.getElementById('order-status-body'),
        userTotal: document.getElementById('user-total'),
        farmerTotal: document.getElementById('farmer-total'),
        buyerTotal: document.getElementById('buyer-total'),
        supplyTotal: document.getElementById('supply-total'),
        demandTotal: document.getElementById('demand-total'),
        orderTotal: document.getElementById('order-total'),
        totalOrderAmount: document.getElementById('total-order-amount')
    };

    function showMessage(text, tone) {
        elements.message.textContent = text || '';
        elements.message.className = 'notice' + (tone ? ' ' + tone : '');
        elements.message.hidden = !text;
    }

    async function readJson(response) {
        try {
            return await response.json();
        } catch (ignored) {
            return null;
        }
    }

    function displayValue(value) {
        return value === null || value === undefined || value === '' ? '—' : String(value);
    }

    function formatCount(value) {
        if (value === null || value === undefined || value === '') {
            return '—';
        }
        var number = Number(value);
        if (!isFinite(number)) {
            return '—';
        }
        return number.toLocaleString('zh-CN');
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

    function setLoading(loading) {
        state.loading = loading;
        elements.content.setAttribute('aria-busy', loading ? 'true' : 'false');
        elements.refreshButton.disabled = loading;
        elements.refreshButton.textContent = loading ? '加载中…' : '刷新统计';
    }

    function setStatusRows(items) {
        elements.statusBody.textContent = '';
        var labels = {};
        var counts = {};
        if (Array.isArray(items)) {
            items.forEach(function (item) {
                if (!item || typeof item.status !== 'number') {
                    return;
                }
                if (item.status >= 0 && item.status < STATUS_LABELS.length) {
                    if (typeof item.label === 'string' && item.label) {
                        labels[item.status] = item.label;
                    }
                    counts[item.status] = (counts[item.status] || 0) + Number(item.count || 0);
                }
            });
        }

        STATUS_LABELS.forEach(function (fallbackLabel, status) {
            var row = document.createElement('tr');
            var nameCell = document.createElement('td');
            var name = document.createElement('span');
            name.className = 'status-name';
            name.textContent = labels[status] || fallbackLabel;
            var code = document.createElement('span');
            code.className = 'status-code';
            code.textContent = '状态值 ' + status;
            nameCell.appendChild(name);
            nameCell.appendChild(code);

            var countCell = document.createElement('td');
            var count = document.createElement('span');
            count.className = 'status-count';
            count.textContent = formatCount(counts[status] || 0);
            countCell.appendChild(count);

            row.appendChild(nameCell);
            row.appendChild(countCell);
            elements.statusBody.appendChild(row);
        });
    }

    function render(data) {
        elements.userTotal.textContent = formatCount(data.userTotal);
        elements.farmerTotal.textContent = formatCount(data.farmerTotal);
        elements.buyerTotal.textContent = formatCount(data.buyerTotal);
        elements.supplyTotal.textContent = formatCount(data.supplyTotal);
        elements.demandTotal.textContent = formatCount(data.demandTotal);
        elements.orderTotal.textContent = formatCount(data.orderTotal);
        elements.totalOrderAmount.textContent = formatAmount(data.totalOrderAmount);
        setStatusRows(data.orderStatusDistribution);
    }

    function clearStatistics() {
        elements.userTotal.textContent = '—';
        elements.farmerTotal.textContent = '—';
        elements.buyerTotal.textContent = '—';
        elements.supplyTotal.textContent = '—';
        elements.demandTotal.textContent = '—';
        elements.orderTotal.textContent = '—';
        elements.totalOrderAmount.textContent = '—';
        elements.statusBody.textContent = '';
        var row = document.createElement('tr');
        var cell = document.createElement('td');
        cell.colSpan = 2;
        cell.className = 'table-empty';
        cell.textContent = '暂无统计数据';
        row.appendChild(cell);
        elements.statusBody.appendChild(row);
    }

    function requestErrorMessage(status) {
        if (status === 401) {
            return '登录状态已失效，请重新登录管理员账号后刷新页面。';
        }
        if (status === 403) {
            return '当前账号没有查看业务统计的权限。';
        }
        return '统计数据加载失败，请稍后重试。';
    }

    async function loadStatistics() {
        var requestId = ++state.requestId;
        setLoading(true);
        showMessage('', '');
        try {
            var response = await fetch(API_URL, {
                method: 'GET',
                credentials: 'same-origin',
                headers: {'Accept': 'application/json'},
                cache: 'no-store'
            });
            var body = await readJson(response);
            if (requestId !== state.requestId) {
                return;
            }
            if (!response.ok || !body || body.success !== true || !body.data) {
                throw new Error(requestErrorMessage(response.status));
            }
            render(body.data);
        } catch (error) {
            if (requestId !== state.requestId) {
                return;
            }
            clearStatistics();
            showMessage(error && error.message ? error.message : '统计数据加载失败，请稍后重试。', 'error');
        } finally {
            if (requestId === state.requestId) {
                setLoading(false);
            }
        }
    }

    async function loadCurrentAdmin() {
        try {
            var response = await fetch('/api/auth/me', {
                method: 'GET',
                credentials: 'same-origin',
                headers: {'Accept': 'application/json'}
            });
            var body = await readJson(response);
            if (response.ok && body && body.success && body.data) {
                elements.adminName.textContent = '管理员：'
                    + displayValue(body.data.realName || body.data.username);
            }
        } catch (ignored) {
            // 页面权限由服务端保证，身份展示失败不影响统计接口自身的权限校验。
        }
    }

    elements.refreshButton.addEventListener('click', loadStatistics);

    (async function initialize() {
        await loadCurrentAdmin();
        await loadStatistics();
    })();
}());
