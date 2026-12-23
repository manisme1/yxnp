(function () {
    'use strict';

    var PAGE_SIZE = 10;
    var state = {
        currentUserId: null,
        csrfToken: null,
        page: 1,
        total: 0,
        totalPages: 0,
        requestId: 0
    };

    var elements = {
        adminName: document.getElementById('current-admin-name'),
        filterForm: document.getElementById('filter-form'),
        filterUsername: document.getElementById('filter-username'),
        filterRole: document.getElementById('filter-role'),
        filterStatus: document.getElementById('filter-status'),
        resetButton: document.getElementById('reset-button'),
        message: document.getElementById('message'),
        tableBody: document.getElementById('user-table-body'),
        previousPage: document.getElementById('previous-page'),
        nextPage: document.getElementById('next-page'),
        pageSummary: document.getElementById('page-summary'),
        totalSummary: document.getElementById('total-summary'),
        detailDialog: document.getElementById('user-detail-dialog'),
        detailContent: document.getElementById('user-detail-content'),
        closeDetailButton: document.getElementById('close-detail-button')
    };

    function showMessage(text, tone) {
        elements.message.textContent = text || '';
        elements.message.className = 'notice' + (tone ? ' ' + tone : '');
        elements.message.hidden = !text;
    }

    function clearMessage() {
        showMessage('', '');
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

    function formatTime(value) {
        if (!value) {
            return '—';
        }
        var date = new Date(value);
        if (isNaN(date.getTime())) {
            return String(value);
        }
        return date.toLocaleString('zh-CN', {hour12: false});
    }

    function roleName(role, fallback) {
        if (fallback) {
            return fallback;
        }
        if (role === 1) {
            return '农户';
        }
        if (role === 2) {
            return '采购商';
        }
        if (role === 3) {
            return '管理员';
        }
        return '未知角色';
    }

    function statusText(status) {
        if (status === 1) {
            return '启用';
        }
        if (status === 0) {
            return '禁用';
        }
        return '未知';
    }

    function setLoadingRow(text) {
        elements.tableBody.textContent = '';
        var row = document.createElement('tr');
        var cell = document.createElement('td');
        cell.colSpan = 9;
        cell.className = 'table-empty';
        cell.textContent = text;
        row.appendChild(cell);
        elements.tableBody.appendChild(row);
    }

    function makeCell(value) {
        var cell = document.createElement('td');
        cell.textContent = displayValue(value);
        return cell;
    }

    function createUserRow(user) {
        var row = document.createElement('tr');
        row.appendChild(makeCell(user.userId));
        row.appendChild(makeCell(user.username));
        row.appendChild(makeCell(user.realName));
        row.appendChild(makeCell(roleName(user.role, user.roleName)));
        row.appendChild(makeCell(user.phone));
        row.appendChild(makeCell(user.email));

        var statusCell = document.createElement('td');
        var badge = document.createElement('span');
        badge.className = 'status-badge ' + (user.status === 1 ? 'status-enabled' : 'status-disabled');
        badge.textContent = statusText(user.status);
        statusCell.appendChild(badge);
        row.appendChild(statusCell);
        row.appendChild(makeCell(formatTime(user.createTime)));

        var actionCell = document.createElement('td');
        var actions = document.createElement('div');
        actions.className = 'cell-actions';

        var detailButton = document.createElement('button');
        detailButton.type = 'button';
        detailButton.className = 'btn btn-secondary btn-small';
        detailButton.textContent = '查看详情';
        detailButton.addEventListener('click', function () {
            openDetail(user.userId);
        });
        actions.appendChild(detailButton);

        if (user.userId === state.currentUserId) {
            var selfHint = document.createElement('span');
            selfHint.className = 'cell-muted';
            selfHint.textContent = '当前账号';
            actions.appendChild(selfHint);
        } else if (user.role === 3) {
            var adminHint = document.createElement('span');
            adminHint.className = 'cell-muted';
            adminHint.textContent = '管理员不可操作';
            actions.appendChild(adminHint);
        } else {
            var targetStatus = user.status === 1 ? 0 : 1;
            var statusButton = document.createElement('button');
            statusButton.type = 'button';
            statusButton.className = 'btn btn-small ' + (targetStatus === 0 ? 'btn-disable' : 'btn-enable');
            statusButton.textContent = targetStatus === 0 ? '禁用' : '启用';
            statusButton.addEventListener('click', function () {
                updateUserStatus(user, targetStatus, statusButton);
            });
            actions.appendChild(statusButton);
        }
        actionCell.appendChild(actions);
        row.appendChild(actionCell);
        return row;
    }

    function renderUsers(records) {
        elements.tableBody.textContent = '';
        if (!Array.isArray(records) || records.length === 0) {
            setLoadingRow('暂无符合条件的用户');
            return;
        }
        records.forEach(function (user) {
            elements.tableBody.appendChild(createUserRow(user));
        });
    }

    function updatePagination() {
        elements.pageSummary.textContent = '第 ' + (state.total === 0 ? 0 : state.page)
            + ' / ' + state.totalPages + ' 页';
        elements.totalSummary.textContent = '共 ' + state.total + ' 条';
        elements.previousPage.disabled = state.page <= 1 || state.total === 0;
        elements.nextPage.disabled = state.total === 0 || state.page >= state.totalPages;
    }

    function buildQuery(page) {
        var params = new URLSearchParams();
        params.set('page', String(page));
        params.set('pageSize', String(PAGE_SIZE));

        var username = elements.filterUsername.value.trim();
        if (username) {
            params.set('username', username);
        }
        if (elements.filterRole.value !== '') {
            params.set('role', elements.filterRole.value);
        }
        if (elements.filterStatus.value !== '') {
            params.set('status', elements.filterStatus.value);
        }
        return params.toString();
    }

    async function loadUsers(page) {
        var requestId = ++state.requestId;
        setLoadingRow('正在加载用户列表...');
        try {
            var response = await fetch('/api/admin/users?' + buildQuery(page), {
                method: 'GET',
                credentials: 'same-origin',
                headers: {'Accept': 'application/json'}
            });
            var body = await readJson(response);
            if (requestId !== state.requestId) {
                return;
            }
            if (!response.ok || !body || !body.success || !body.data) {
                setLoadingRow('用户列表加载失败');
                showMessage((body && body.message) || '用户列表加载失败，请稍后重试。', 'error');
                return;
            }

            var data = body.data;
            state.total = data.total;
            state.totalPages = data.totalPages;
            if (data.totalPages > 0 && page > data.totalPages) {
                await loadUsers(data.totalPages);
                return;
            }
            state.page = data.page;
            renderUsers(data.records);
            updatePagination();
        } catch (error) {
            if (requestId === state.requestId) {
                setLoadingRow('用户列表加载失败');
                showMessage('网络请求失败，请检查网络后重试。', 'error');
                updatePagination();
            }
        }
    }

    async function loadCsrfToken() {
        try {
            var response = await fetch('/api/auth/csrf', {
                method: 'GET',
                credentials: 'same-origin',
                headers: {'Accept': 'application/json'}
            });
            var body = await readJson(response);
            if (response.ok && body && body.success && body.data && body.data.token) {
                state.csrfToken = body.data.token;
                return true;
            }
        } catch (ignored) {
            // 下方统一提示。
        }
        state.csrfToken = null;
        return false;
    }

    async function loadCurrentUser() {
        try {
            var response = await fetch('/api/auth/me', {
                method: 'GET',
                credentials: 'same-origin',
                headers: {'Accept': 'application/json'}
            });
            var body = await readJson(response);
            if (!response.ok || !body || !body.success || !body.data) {
                showMessage('登录状态已失效，请以管理员账号重新登录。', 'error');
                return false;
            }
            if (body.data.role !== 3) {
                showMessage('仅管理员可以访问用户管理页面。', 'error');
                return false;
            }
            state.currentUserId = body.data.userId;
            elements.adminName.textContent = '管理员：'
                + displayValue(body.data.realName || body.data.username);
            return true;
        } catch (error) {
            showMessage('无法确认当前登录身份，请稍后重试。', 'error');
            return false;
        }
    }

    function fillDetail(label, value) {
        var dt = document.createElement('dt');
        dt.textContent = label;
        var dd = document.createElement('dd');
        dd.textContent = displayValue(value);
        elements.detailContent.appendChild(dt);
        elements.detailContent.appendChild(dd);
    }

    function openDetailDialog(user) {
        elements.detailContent.textContent = '';
        fillDetail('用户 ID', user.userId);
        fillDetail('用户名', user.username);
        fillDetail('真实姓名', user.realName);
        fillDetail('角色', roleName(user.role, user.roleName));
        fillDetail('手机号', user.phone);
        fillDetail('邮箱', user.email);
        fillDetail('账号状态', statusText(user.status));
        fillDetail('创建时间', formatTime(user.createTime));
        fillDetail('更新时间', formatTime(user.updateTime));
        if (!elements.detailDialog.open) {
            elements.detailDialog.showModal();
        }
    }

    async function openDetail(userId) {
        try {
            var response = await fetch('/api/admin/users/' + encodeURIComponent(userId), {
                method: 'GET',
                credentials: 'same-origin',
                headers: {'Accept': 'application/json'}
            });
            var body = await readJson(response);
            if (!response.ok || !body || !body.success || !body.data) {
                showMessage((body && body.message) || '用户详情加载失败，请稍后重试。', 'error');
                return;
            }
            openDetailDialog(body.data);
        } catch (error) {
            showMessage('网络请求失败，请稍后重试。', 'error');
        }
    }

    async function updateUserStatus(user, targetStatus, button) {
        var action = targetStatus === 0 ? '禁用' : '启用';
        if (!window.confirm('确认' + action + '用户“' + user.username + '”吗？')) {
            return;
        }
        if (!state.csrfToken && !(await loadCsrfToken())) {
            showMessage('无法取得安全校验令牌，请刷新页面后重试。', 'error');
            return;
        }

        button.disabled = true;
        try {
            var response = await fetch('/api/admin/users/' + encodeURIComponent(user.userId) + '/status', {
                method: 'PATCH',
                credentials: 'same-origin',
                headers: {
                    'Accept': 'application/json',
                    'Content-Type': 'application/json',
                    'X-CSRF-Token': state.csrfToken
                },
                body: JSON.stringify({status: targetStatus})
            });
            var body = await readJson(response);
            if (response.status === 403 && body && body.code === 'CSRF_INVALID') {
                await loadCsrfToken();
            }
            if (!response.ok || !body || !body.success) {
                await loadUsers(state.page);
                showMessage((body && body.message) || '用户状态更新失败，请稍后重试。', 'error');
                return;
            }
            await loadUsers(state.page);
            showMessage('用户“' + user.username + '”已' + action + '。', 'success');
        } catch (error) {
            button.disabled = false;
            showMessage('网络请求失败，请稍后重试。', 'error');
        }
    }

    elements.filterForm.addEventListener('submit', function (event) {
        event.preventDefault();
        clearMessage();
        loadUsers(1);
    });

    elements.resetButton.addEventListener('click', function () {
        elements.filterForm.reset();
        clearMessage();
        loadUsers(1);
    });

    elements.previousPage.addEventListener('click', function () {
        if (state.page > 1) {
            loadUsers(state.page - 1);
        }
    });

    elements.nextPage.addEventListener('click', function () {
        if (state.page < state.totalPages) {
            loadUsers(state.page + 1);
        }
    });

    elements.closeDetailButton.addEventListener('click', function () {
        elements.detailDialog.close();
    });

    (async function initialize() {
        var loggedIn = await loadCurrentUser();
        if (!loggedIn) {
            setLoadingRow('无法加载用户列表');
            return;
        }
        await loadCsrfToken();
        await loadUsers(1);
    })();
}());
