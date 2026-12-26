(function () {
    'use strict';

    var csrfToken = null;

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

    var unreadRequestVersion = 0;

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

    async function refreshUnreadCount() {
        if (!document.querySelector('[data-unread-badge]')) {
            return null;
        }
        var requestVersion = ++unreadRequestVersion;
        try {
            var body = await requestJson('/api/chat/unread-count');
            var count = body && body.data ? body.data.unreadCount : null;
            if (typeof count !== 'number' || !Number.isFinite(count) || count < 0
                    || requestVersion !== unreadRequestVersion) {
                return null;
            }
            applyUnreadBadgeCount(count);
            return count;
        } catch (ignored) {
            return null;
        }
    }

    function initializeUnreadBadge() {
        if (!document.querySelector('[data-unread-badge]')) {
            return;
        }
        document.addEventListener('visibilitychange', function () {
            if (!document.hidden) {
                refreshUnreadCount();
            }
        });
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
        refreshUnreadCount: refreshUnreadCount
    };

    function initialize() {
        bindLogoutButtons();
        initializeAuthArea();
        initializeUnreadBadge();
    }

    if (document.readyState === 'loading') {
        document.addEventListener('DOMContentLoaded', initialize);
    } else {
        initialize();
    }
}());
