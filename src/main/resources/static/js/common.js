(function () {
    'use strict';

    var csrfToken = null;

    var MOBILE_PHONE_PATTERN = /^1[3-9]\d{9}$/;

    function isValidMobilePhone(value) {
        if (value === null || value === undefined) {
            return true;
        }
        var phone = String(value).trim();
        return phone === '' || MOBILE_PHONE_PATTERN.test(phone);
    }

    async function readJson(response) {
        try {
            return await response.json();
        } catch (ignored) {
            return null;
        }
    }

    function fallbackErrorMessage(status) {
        if (status === 401) {
            return '登录状态已失效，请重新登录。';
        }
        if (status === 403) {
            return '当前操作没有权限，或登录状态已失效，请刷新页面后重试。';
        }
        return '操作失败，请稍后重试。';
    }

    async function getCsrfToken(forceRefresh) {
        if (!forceRefresh && csrfToken) {
            return csrfToken;
        }
        var response;
        try {
            response = await fetch('/api/auth/csrf', {
                method: 'GET',
                credentials: 'same-origin',
                headers: {'Accept': 'application/json'},
                cache: 'no-store'
            });
        } catch (networkError) {
            throw new Error('无法连接服务器，请确认系统已启动后重试。');
        }
        var body = await readJson(response);
        if (!response.ok || !body || body.success !== true || !body.data
                || typeof body.data.token !== 'string' || !body.data.token) {
            throw new Error('无法获取安全校验信息，请刷新页面后重试。');
        }
        csrfToken = body.data.token;
        return csrfToken;
    }

    async function requestJson(url, options) {
        options = options || {};
        var method = (options.method || 'GET').toUpperCase();
        var headers = Object.assign({'Accept': 'application/json'}, options.headers || {});
        var fetchOptions = {
            method: method,
            credentials: 'same-origin',
            headers: headers,
            cache: 'no-store'
        };
        if (options.body !== undefined && options.body !== null) {
            if (typeof FormData !== 'undefined' && options.body instanceof FormData) {
                // 由浏览器自动生成 multipart boundary，不能手动设置 Content-Type。
                fetchOptions.body = options.body;
            } else if (typeof options.body === 'string') {
                fetchOptions.body = options.body;
            } else {
                headers['Content-Type'] = 'application/json;charset=UTF-8';
                fetchOptions.body = JSON.stringify(options.body);
            }
        }
        var writesData = method !== 'GET' && method !== 'HEAD' && method !== 'OPTIONS';
        if (writesData) {
            headers['X-CSRF-Token'] = await getCsrfToken(false);
        }

        var response;
        try {
            response = await fetch(url, fetchOptions);
        } catch (networkError) {
            throw new Error('网络连接失败，请确认系统已启动后重试。');
        }
        var body = await readJson(response);
        if (writesData && response.status === 403 && body && body.code === 'CSRF_INVALID') {
            csrfToken = null;
        }
        if (!response.ok || !body || body.success !== true) {
            var message = body && typeof body.message === 'string' && body.message
                ? body.message : fallbackErrorMessage(response.status);
            var error = new Error(message);
            error.status = response.status;
            error.code = body ? body.code : null;
            throw error;
        }
        return body;
    }

    function showMessage(target, text, tone) {
        if (!target) {
            return;
        }
        target.textContent = text || '';
        target.className = 'form-message' + (tone ? ' ' + tone : '');
        target.hidden = !text;
    }

    function clearMessage(target) {
        showMessage(target, '', '');
    }

    function displayRoleName(role) {
        if (Number(role) === 1) {
            return '农户';
        }
        if (Number(role) === 2) {
            return '采购商';
        }
        if (Number(role) === 3) {
            return '管理员';
        }
        return '用户';
    }

    function destinationForRole(role) {
        if (Number(role) === 1) {
            return '/farmer';
        }
        if (Number(role) === 2) {
            return '/buyer';
        }
        if (Number(role) === 3) {
            return '/admin';
        }
        return '/';
    }

    async function loadCurrentUser() {
        try {
            var response = await fetch('/api/auth/me', {
                method: 'GET',
                credentials: 'same-origin',
                headers: {'Accept': 'application/json'},
                cache: 'no-store'
            });
            var body = await readJson(response);
            if (response.ok && body && body.success === true && body.data) {
                return body.data;
            }
        } catch (ignored) {
            // 未登录或网络异常时按访客展示，页面上的登录入口仍可使用。
        }
        return null;
    }

    function updateAuthArea(user) {
        Array.prototype.forEach.call(document.querySelectorAll('[data-guest-only]'), function (element) {
            element.hidden = Boolean(user);
        });
        Array.prototype.forEach.call(document.querySelectorAll('[data-auth-only]'), function (element) {
            element.hidden = !user;
        });
        Array.prototype.forEach.call(document.querySelectorAll('[data-admin-only]'), function (element) {
            element.hidden = !user || Number(user.role) !== 3;
        });
        if (!user) {
            return;
        }
        var displayName = user.realName || user.username || displayRoleName(user.role);
        var roleName = user.roleName || displayRoleName(user.role);
        Array.prototype.forEach.call(document.querySelectorAll('[data-current-user]'), function (element) {
            element.textContent = roleName + '：' + displayName;
        });
        var destination = destinationForRole(user.role);
        var actionLabel = Number(user.role) === 3 ? '进入管理员工作台' : '进入我的工作台';
        Array.prototype.forEach.call(document.querySelectorAll('[data-role-link]'), function (element) {
            element.setAttribute('href', destination);
            element.textContent = actionLabel;
        });
    }

    async function initializeAuthArea() {
        if (!document.querySelector('[data-auth-area]')) {
            return;
        }
        updateAuthArea(await loadCurrentUser());
    }

    function bindLogoutButtons() {
        Array.prototype.forEach.call(document.querySelectorAll('[data-logout]'), function (button) {
            button.addEventListener('click', async function () {
                if (button.disabled) {
                    return;
                }
                var originalText = button.textContent;
                button.disabled = true;
                button.textContent = '退出中…';
                try {
                    await requestJson('/api/auth/logout', {method: 'POST'});
                    csrfToken = null;
                    window.location.assign('/login');
                } catch (error) {
                    button.disabled = false;
                    button.textContent = originalText;
                    window.alert(error && error.message ? error.message : '退出登录失败，请稍后重试。');
                }
            });
        });
    }

    function clearAuthState() {
        csrfToken = null;
    }

    var UNREAD_POLL_INTERVAL_MS = 20000;
    var unreadRequestVersion = 0;
    var unreadPollTimer = null;
    var unreadBadgeInitialized = false;

    function unreadBadgeText(value) {
        if (typeof value !== 'number' || !Number.isFinite(value)) {
            return '';
        }
        var count = Math.floor(value);
        if (count <= 0) {
            return '';
        }
        return count > 99 ? '99+' : String(count);
    }

    function applyUnreadBadgeCount(value) {
        var text = unreadBadgeText(value);
        Array.prototype.forEach.call(document.querySelectorAll('[data-unread-badge]'), function (badge) {
            badge.textContent = text;
            badge.hidden = text === '';
        });
    }

    function hasUnreadBadge() {
        return Boolean(document.querySelector('[data-unread-badge]'));
    }

    var orderBadgeRequestVersion = 0;
    var cartBadgeRequestVersion = 0;
    var buyerDemandBadgeRequestVersion = 0;
    var totalBadgeRequestVersions = {};

    var ORDER_BADGE_CONFIG = {
        farmer: {
            statuses: [0, 2],
            url: '/api/orders/farmer',
            unreadUrl: '/api/orders/farmer/completed-unread-count'
        },
        buyer: {
            statuses: [1, 3],
            url: '/api/orders/my'
        }
    };

    var BUSINESS_TOTAL_BADGES = {
        'farmer-supply': {
            selector: '[data-farmer-supply-badge]',
            url: '/api/farmer/supplies?auditStatus=1&shelfStatus=0&page=1&pageSize=1'
        },
        'admin-supply': {
            selector: '[data-admin-supply-badge]',
            url: '/api/admin/supplies/pending?page=1&pageSize=1'
        },
        'admin-demand': {
            selector: '[data-admin-demand-badge]',
            url: '/api/admin/demands?auditStatus=0&page=1&pageSize=1'
        }
    };

    function hasOrderBadge() {
        return Boolean(document.querySelector('[data-order-badge]'));
    }

    function hasCartBadge() {
        return Boolean(document.querySelector('[data-cart-badge]'));
    }

    function applyOrderBadgeCount(value) {
        var text = unreadBadgeText(value);
        Array.prototype.forEach.call(document.querySelectorAll('[data-order-badge]'), function (badge) {
            badge.textContent = text;
            badge.hidden = text === '';
        });
    }

    function applyCartBadgeCount(value) {
        var text = unreadBadgeText(value);
        Array.prototype.forEach.call(document.querySelectorAll('[data-cart-badge]'), function (badge) {
            badge.textContent = text;
            badge.hidden = text === '';
        });
    }

    function applyBuyerDemandBadgeCount(value) {
        var text = unreadBadgeText(value);
        Array.prototype.forEach.call(document.querySelectorAll('[data-buyer-demand-badge]'), function (badge) {
            badge.textContent = text;
            badge.hidden = text === '';
        });
    }

    function totalBadgeValue(body) {
        var total = body && body.data ? body.data.total : null;
        if (typeof total !== 'number' || !Number.isInteger(total) || total < 0) {
            return null;
        }
        return total;
    }

    function applyTotalBadgeCount(kind, value) {
        var config = BUSINESS_TOTAL_BADGES[kind];
        if (!config) {
            return;
        }
        var text = unreadBadgeText(value);
        Array.prototype.forEach.call(document.querySelectorAll(config.selector), function (badge) {
            badge.textContent = text;
            badge.hidden = text === '';
        });
    }

    async function refreshTotalBadge(kind) {
        var config = BUSINESS_TOTAL_BADGES[kind];
        if (!config || !document.querySelector(config.selector)) {
            return null;
        }
        var requestVersion = (totalBadgeRequestVersions[kind] || 0) + 1;
        totalBadgeRequestVersions[kind] = requestVersion;
        try {
            var body = await requestJson(config.url);
            var total = totalBadgeValue(body);
            if (total === null || requestVersion !== totalBadgeRequestVersions[kind]) {
                if (requestVersion === totalBadgeRequestVersions[kind]) {
                    applyTotalBadgeCount(kind, null);
                }
                return null;
            }
            applyTotalBadgeCount(kind, total);
            return total;
        } catch (ignored) {
            if (requestVersion === totalBadgeRequestVersions[kind]) {
                applyTotalBadgeCount(kind, null);
            }
            return null;
        }
    }

    function refreshFarmerSupplyBadge() {
        return refreshTotalBadge('farmer-supply');
    }

    function refreshBuyerDemandBadge() {
        if (!document.querySelector('[data-buyer-demand-badge]')) {
            return null;
        }
        var requestVersion = ++buyerDemandBadgeRequestVersion;
        return requestJson('/api/buyer/demands/approved-unread-count').then(function (body) {
            var count = body && body.data ? body.data.unreadCount : null;
            if (typeof count !== 'number' || !Number.isInteger(count) || count < 0
                    || requestVersion !== buyerDemandBadgeRequestVersion) {
                if (requestVersion === buyerDemandBadgeRequestVersion) {
                    applyBuyerDemandBadgeCount(null);
                }
                return null;
            }
            applyBuyerDemandBadgeCount(count);
            return count;
        }).catch(function () {
            if (requestVersion === buyerDemandBadgeRequestVersion) {
                applyBuyerDemandBadgeCount(null);
            }
            return null;
        });
    }

    function refreshAdminSupplyBadge() {
        return refreshTotalBadge('admin-supply');
    }

    function refreshAdminDemandBadge() {
        return refreshTotalBadge('admin-demand');
    }

    function applyOrderBadgeFromPage(body) {
        var total = body && body.data ? body.data.total : null;
        if (typeof total !== 'number' || !Number.isInteger(total) || total < 0) {
            applyOrderBadgeCount(null);
            return null;
        }
        applyOrderBadgeCount(total);
        return total;
    }

    function cartBadgeCount(cart) {
        if (!cart || !Array.isArray(cart.items)) {
            return null;
        }
        var total = 0;
        for (var index = 0; index < cart.items.length; index++) {
            var item = cart.items[index];
            var quantity = item ? item.quantity : null;
            if (typeof quantity !== 'number' || !Number.isInteger(quantity) || quantity < 0) {
                return null;
            }
            total += quantity;
        }
        return total;
    }

    function applyCartBadgeFromCart(cart) {
        var total = cartBadgeCount(cart);
        applyCartBadgeCount(total);
        return total;
    }

    async function refreshOrderBadge() {
        var badge = document.querySelector('[data-order-badge]');
        if (!badge) {
            return null;
        }
        var config = ORDER_BADGE_CONFIG[badge.getAttribute('data-order-badge')];
        if (!config) {
            applyOrderBadgeCount(null);
            return null;
        }
        var requestVersion = ++orderBadgeRequestVersion;
        try {
            var requests = config.statuses.map(async function (status) {
                var body = await requestJson(config.url + '?status=' + status
                        + '&page=1&pageSize=1');
                var total = totalBadgeValue(body);
                if (total === null) {
                    throw new Error('订单数量格式无效');
                }
                return total;
            });
            if (config.unreadUrl) {
                requests.push(requestJson(config.unreadUrl).then(function (body) {
                    var count = body && body.data ? body.data.unreadCount : null;
                    if (typeof count !== 'number' || !Number.isInteger(count) || count < 0) {
                        throw new Error('订单未读数量格式无效');
                    }
                    return count;
                }));
            }
            var totals = await Promise.all(requests);
            if (requestVersion !== orderBadgeRequestVersion) {
                return null;
            }
            var total = 0;
            for (var index = 0; index < totals.length; index++) {
                total += totals[index];
            }
            applyOrderBadgeCount(total);
            return total;
        } catch (ignored) {
            if (requestVersion === orderBadgeRequestVersion) {
                applyOrderBadgeCount(null);
            }
            return null;
        }
    }

    async function refreshCartBadge() {
        if (!hasCartBadge()) {
            return null;
        }
        var requestVersion = ++cartBadgeRequestVersion;
        try {
            var body = await requestJson('/api/buyer/cart');
            var count = cartBadgeCount(body ? body.data : null);
            if (requestVersion !== cartBadgeRequestVersion) {
                return null;
            }
            if (count === null) {
                applyCartBadgeCount(null);
                return null;
            }
            applyCartBadgeCount(count);
            return count;
        } catch (ignored) {
            if (requestVersion === cartBadgeRequestVersion) {
                applyCartBadgeCount(null);
            }
            return null;
        }
    }

    function refreshBusinessBadges() {
        var requests = [];
        if (hasOrderBadge()) {
            requests.push(refreshOrderBadge());
        }
        if (hasCartBadge()) {
            requests.push(refreshCartBadge());
        }
        if (document.querySelector('[data-buyer-demand-badge]')) {
            requests.push(refreshBuyerDemandBadge());
        }
        Object.keys(BUSINESS_TOTAL_BADGES).forEach(function (kind) {
            if (document.querySelector(BUSINESS_TOTAL_BADGES[kind].selector)) {
                requests.push(refreshTotalBadge(kind));
            }
        });
        return Promise.all(requests);
    }

    async function markFarmerCompletedOrdersRead() {
        if (!document.querySelector('[data-order-badge="farmer"]')) {
            return null;
        }
        try {
            await requestJson('/api/orders/farmer/completed-read', {method: 'POST'});
            return await refreshOrderBadge();
        } catch (ignored) {
            return null;
        }
    }

    async function markBuyerDemandApprovedRead() {
        if (!document.querySelector('[data-buyer-demand-badge]')) {
            return null;
        }
        try {
            await requestJson('/api/buyer/demands/approved-read', {method: 'POST'});
            return await refreshBuyerDemandBadge();
        } catch (ignored) {
            return null;
        }
    }

    function hasChatComponent() {
        return Boolean(document.getElementById('chat-app'));
    }

    function stopUnreadPolling() {
        if (unreadPollTimer !== null) {
            window.clearInterval(unreadPollTimer);
            unreadPollTimer = null;
        }
    }

    function startUnreadPolling() {
        if (unreadPollTimer !== null || document.hidden || hasChatComponent() || !hasUnreadBadge()) {
            return;
        }
        unreadPollTimer = window.setInterval(function () {
            if (!document.hidden) {
                refreshUnreadCount();
                refreshBusinessBadges();
            }
        }, UNREAD_POLL_INTERVAL_MS);
    }

    async function refreshUnreadCount() {
        if (!hasUnreadBadge()) {
            return null;
        }
        var requestVersion = ++unreadRequestVersion;
        try {
            var body = await requestJson('/api/chat/unread-count');
            var count = body && body.data ? body.data.unreadCount : null;
            if (typeof count !== 'number' || !Number.isFinite(count) || count < 0
                    || requestVersion !== unreadRequestVersion) {
                if (requestVersion === unreadRequestVersion) {
                    applyUnreadBadgeCount(null);
                }
                return null;
            }
            applyUnreadBadgeCount(count);
            return count;
        } catch (ignored) {
            if (requestVersion === unreadRequestVersion) {
                applyUnreadBadgeCount(null);
            }
            return null;
        }
    }

    function handleUnreadVisibilityChange() {
        if (document.hidden) {
            stopUnreadPolling();
            return;
        }
        refreshUnreadCount();
        startUnreadPolling();
        refreshBusinessBadges();
    }

    function initializeUnreadBadge() {
        if (unreadBadgeInitialized || !hasUnreadBadge()) {
            return;
        }
        unreadBadgeInitialized = true;
        if (!hasChatComponent()) {
            document.addEventListener('visibilitychange', handleUnreadVisibilityChange);
            startUnreadPolling();
        }
        refreshUnreadCount();
    }

    window.Yxnp = {
        getCsrfToken: getCsrfToken,
        requestJson: requestJson,
        readJson: readJson,
        showMessage: showMessage,
        clearMessage: clearMessage,
        displayRoleName: displayRoleName,
        destinationForRole: destinationForRole,
        loadCurrentUser: loadCurrentUser,
        updateAuthArea: updateAuthArea,
        clearAuthState: clearAuthState,
        isValidMobilePhone: isValidMobilePhone,
        refreshUnreadCount: refreshUnreadCount,
        refreshOrderBadge: refreshOrderBadge,
        refreshCartBadge: refreshCartBadge,
        refreshFarmerSupplyBadge: refreshFarmerSupplyBadge,
        refreshBuyerDemandBadge: refreshBuyerDemandBadge,
        refreshAdminSupplyBadge: refreshAdminSupplyBadge,
        refreshAdminDemandBadge: refreshAdminDemandBadge,
        refreshBusinessBadges: refreshBusinessBadges,
        markFarmerCompletedOrdersRead: markFarmerCompletedOrdersRead,
        markBuyerDemandApprovedRead: markBuyerDemandApprovedRead,
        applyOrderBadgeFromPage: applyOrderBadgeFromPage,
        applyCartBadgeFromCart: applyCartBadgeFromCart
    };

    function initialize() {
        bindLogoutButtons();
        initializeAuthArea();
        initializeUnreadBadge();
        refreshBusinessBadges();
    }

    if (document.readyState === 'loading') {
        document.addEventListener('DOMContentLoaded', initialize);
    } else {
        initialize();
    }
}());
