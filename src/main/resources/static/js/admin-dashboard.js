(function () {
    'use strict';

    var api = window.AdminUi;
    var OVERVIEW_URL = '/api/admin/statistics/overview';
    var PENDING_SUPPLY_URL = '/api/admin/supplies/pending?page=1&pageSize=1';
    var PENDING_DEMAND_URL = '/api/admin/demands?page=1&pageSize=1&auditStatus=0';
    var state = {
        requestId: 0
    };
    var elements = {
        refreshButton: document.getElementById('dashboard-refresh-button'),
        message: document.getElementById('dashboard-message'),
        overview: document.getElementById('dashboard-overview'),
        adminName: document.getElementById('current-admin-name'),
        userTotal: document.getElementById('dashboard-user-total'),
        supplyTotal: document.getElementById('dashboard-supply-total'),
        orderTotal: document.getElementById('dashboard-order-total'),
        totalOrderAmount: document.getElementById('dashboard-total-order-amount'),
        pendingSupplyTotal: document.getElementById('dashboard-pending-supply-total'),
        pendingDemandTotal: document.getElementById('dashboard-pending-demand-total')
    };
    var overviewFields = [
        ['userTotal', elements.userTotal, api.formatInteger],
        ['supplyTotal', elements.supplyTotal, api.formatInteger],
        ['orderTotal', elements.orderTotal, api.formatInteger],
        ['totalOrderAmount', elements.totalOrderAmount, api.formatAmount]
    ];

    function setOverviewLoading(loading) {
        elements.overview.setAttribute('aria-busy', loading ? 'true' : 'false');
        overviewFields.forEach(function (field) {
            field[1].textContent = loading ? '加载中…' : '—';
        });
    }

    function setPendingLoading(loading) {
        elements.pendingSupplyTotal.textContent = loading ? '加载中…' : '—';
        elements.pendingDemandTotal.textContent = loading ? '加载中…' : '—';
    }

    function renderOverview(data) {
        overviewFields.forEach(function (field) {
            field[1].textContent = field[2](data ? data[field[0]] : null);
        });
    }

    function renderPendingTotal(target, data) {
        target.textContent = api.formatInteger(data ? data.total : null);
    }

    async function loadCurrentAdmin() {
        try {
            var body = await window.Yxnp.requestJson('/api/auth/me', {method: 'GET'});
            if (body && body.data) {
                elements.adminName.textContent = '管理员：'
                    + api.text(body.data.realName || body.data.username, '管理员');
            }
        } catch (ignored) {
            // 顶部栏保留默认管理员称呼；页面访问权限仍由服务端校验。
        }
    }

    function failureMessage(results) {
        var unauthorized = results.some(function (result) {
            return result.status === 'rejected' && result.reason && result.reason.status === 401;
        });
        if (unauthorized) {
            return '登录状态已失效，请重新登录管理员账号后刷新页面。';
        }
        return '部分数据暂不可用，请稍后重试；加载失败的指标以“—”显示。';
    }

    async function loadDashboard() {
        var requestId = ++state.requestId;
        api.setButtonBusy(elements.refreshButton, true, '刷新中…');
        api.showMessage(elements.message, '', '');
        setOverviewLoading(true);
        setPendingLoading(true);

        var results = await Promise.allSettled([
            api.request(OVERVIEW_URL),
            api.request(PENDING_SUPPLY_URL),
            api.request(PENDING_DEMAND_URL)
        ]);
        if (requestId !== state.requestId) {
            return;
        }

        var overviewResult = results[0];
        var supplyResult = results[1];
        var demandResult = results[2];
        renderOverview(overviewResult.status === 'fulfilled' && overviewResult.value
            ? overviewResult.value.data : null);
        renderPendingTotal(elements.pendingSupplyTotal,
            supplyResult.status === 'fulfilled' && supplyResult.value
                ? supplyResult.value.data : null);
        renderPendingTotal(elements.pendingDemandTotal,
            demandResult.status === 'fulfilled' && demandResult.value
                ? demandResult.value.data : null);
        elements.overview.setAttribute('aria-busy', 'false');

        var hasFailure = results.some(function (result) {
            return result.status === 'rejected' || !result.value || !result.value.data;
        });
        if (hasFailure) {
            api.showMessage(elements.message, failureMessage(results), 'error');
        }
        api.setButtonBusy(elements.refreshButton, false);
    }

    elements.refreshButton.addEventListener('click', loadDashboard);

    (async function initialize() {
        await loadCurrentAdmin();
        await loadDashboard();
    })();
}());
