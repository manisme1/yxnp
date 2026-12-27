(function () {
    'use strict';

    var PAGE_SIZE = 10;
    var API_URL = '/api/admin/operation-logs';
    var TYPE_LABELS = {};
    var state = {
        page: 1,
        total: 0,
        totalPages: 0,
        requestId: 0
    };

    var elements = {
        adminName: document.getElementById('current-admin-name'),
        filterForm: document.getElementById('operation-log-filter'),
        filterUsername: document.getElementById('filter-username'),
        filterOperationType: document.getElementById('filter-operation-type'),
        filterStartTime: document.getElementById('filter-start-time'),
        filterEndTime: document.getElementById('filter-end-time'),
        resetButton: document.getElementById('reset-button'),
        message: document.getElementById('message'),
        tableBody: document.getElementById('operation-log-table-body'),
        previousPage: document.getElementById('previous-page'),
        nextPage: document.getElementById('next-page'),
        pageSummary: document.getElementById('page-summary'),
        totalSummary: document.getElementById('total-summary')
    };

    function initializeTypeLabels() {
        Array.prototype.forEach.call(elements.filterOperationType.options, function (option) {
            if (option.value) {
                TYPE_LABELS[option.value] = option.textContent.trim();
            }
        });
    }

    function showMessage(text, tone) {
        window.AdminUi.showMessage(elements.message, text, tone);
    }

    function setLoadingRow(text) {
        elements.tableBody.textContent = '';
        var row = document.createElement('tr');
        var cell = document.createElement('td');
        cell.colSpan = 8;
        cell.className = 'table-empty';
        cell.textContent = text;
        row.appendChild(cell);
        elements.tableBody.appendChild(row);
    }

    function userText(record) {
        var username = window.AdminUi.text(record.username, '匿名用户');
        if (record.userId === null || record.userId === undefined || record.userId === '') {
            return username;
        }
        return username + '（ID ' + record.userId + '）';
    }

    function typeText(operationType) {
        var code = window.AdminUi.text(operationType, '');
        if (!code) {
            return '—';
        }
        return TYPE_LABELS[code] || code;
    }

    function createLogRow(record) {
        var row = document.createElement('tr');
        window.AdminUi.appendCell(row, userText(record), 'operation-log-user-cell');
        window.AdminUi.appendCell(row, record.roleName, 'operation-log-role-cell');
        window.AdminUi.appendCell(row, typeText(record.operationType), 'operation-log-type-cell');
        window.AdminUi.appendCell(row, record.description, 'operation-log-description-cell');

        var methodCell = document.createElement('td');
        var methodBadge = document.createElement('span');
        var method = window.AdminUi.text(record.requestMethod, '');
        methodBadge.className = 'operation-log-method'
            + (method && method !== 'GET' ? ' is-write' : '');
        methodBadge.textContent = method || '—';
        methodCell.appendChild(methodBadge);
        row.appendChild(methodCell);

        window.AdminUi.appendCell(row, record.requestPath, 'operation-log-path-cell');
        window.AdminUi.appendCell(row, record.ip, 'operation-log-ip-cell');
        window.AdminUi.appendCell(
            row, window.AdminUi.formatDateTime(record.createTime), 'operation-log-time-cell');
        return row;
    }

    function renderLogs(records) {
        if (!Array.isArray(records) || records.length === 0) {
            setLoadingRow('暂无符合条件的操作日志');
            return;
        }
        elements.tableBody.textContent = '';
        records.forEach(function (record) {
            elements.tableBody.appendChild(createLogRow(record || {}));
        });
    }

    function updatePagination() {
        elements.pageSummary.textContent = '第 ' + (state.total === 0 ? 0 : state.page)
            + ' / ' + state.totalPages + ' 页';
        elements.totalSummary.textContent = '共 ' + state.total + ' 条';
        elements.previousPage.disabled = state.page <= 1 || state.total === 0;
        elements.nextPage.disabled = state.total === 0 || state.page >= state.totalPages;
    }

    function isValidDate(value) {
        if (!/^\d{4}-\d{2}-\d{2}$/.test(value)) {
            return false;
        }
        var parts = value.split('-');
        var year = Number(parts[0]);
        var month = Number(parts[1]);
        var day = Number(parts[2]);
        if (year < 1 || month < 1 || month > 12 || day < 1) {
            return false;
        }
        var date = new Date(Date.UTC(year, month - 1, day));
        return date.getUTCFullYear() === year && date.getUTCMonth() === month - 1
            && date.getUTCDate() === day;
    }

    function validateFilters() {
        var start = elements.filterStartTime.value;
        var end = elements.filterEndTime.value;
        if (start && !isValidDate(start)) {
            return '开始日期格式必须为 yyyy-MM-dd。';
        }
        if (end && !isValidDate(end)) {
            return '结束日期格式必须为 yyyy-MM-dd。';
        }
        if (start && end && start > end) {
            return '开始日期不能晚于结束日期。';
        }
        return '';
    }

    function buildQuery(page) {
        var params = new URLSearchParams();
        params.set('page', String(page));
        params.set('pageSize', String(PAGE_SIZE));
        var username = elements.filterUsername.value.trim();
        if (username) {
            params.set('username', username);
        }
        if (elements.filterOperationType.value) {
            params.set('operationType', elements.filterOperationType.value);
        }
        if (elements.filterStartTime.value) {
            params.set('startTime', elements.filterStartTime.value);
        }
        if (elements.filterEndTime.value) {
            params.set('endTime', elements.filterEndTime.value);
        }
        return params.toString();
    }

    async function loadLogs(page) {
        var validationMessage = validateFilters();
        if (validationMessage) {
            showMessage(validationMessage, 'error');
            return;
        }
        showMessage('', '');
        var requestId = ++state.requestId;
        setLoadingRow('正在加载操作日志...');
        try {
            var body = await window.AdminUi.request(API_URL + '?' + buildQuery(page));
            if (requestId !== state.requestId) {
                return;
            }
            var data = body && body.data;
            if (!data || !Array.isArray(data.records)) {
                throw new Error('操作日志数据格式错误。');
            }
            var total = Number(data.total);
            var totalPages = Number(data.totalPages);
            var responsePage = Number(data.page);
            if (!isFinite(total) || total < 0 || !isFinite(totalPages) || totalPages < 0
                    || !isFinite(responsePage) || responsePage < 1) {
                throw new Error('操作日志数据格式错误。');
            }
            state.total = total;
            state.totalPages = totalPages;
            state.page = responsePage;
            if (data.records.length === 0 && total > 0 && totalPages > 0 && page > totalPages) {
                await loadLogs(totalPages);
                return;
            }
            renderLogs(data.records);
            updatePagination();
        } catch (error) {
            if (requestId !== state.requestId) {
                return;
            }
            state.total = 0;
            state.totalPages = 0;
            state.page = 1;
            setLoadingRow('操作日志加载失败');
            updatePagination();
            showMessage(window.AdminUi.errorText(error, '操作日志加载失败，请稍后重试。'), 'error');
        }
    }

    async function loadCurrentAdmin() {
        try {
            var body = await window.AdminUi.request('/api/auth/me');
            if (body && body.data && body.data.username) {
                elements.adminName.textContent = body.data.username;
            }
        } catch (ignored) {
            // 用户名只是顶栏展示，加载失败不影响操作日志列表。
        }
    }

    function bindEvents() {
        elements.filterForm.addEventListener('submit', function (event) {
            event.preventDefault();
            loadLogs(1);
        });
        elements.resetButton.addEventListener('click', function () {
            elements.filterForm.reset();
            showMessage('', '');
            loadLogs(1);
        });
        elements.previousPage.addEventListener('click', function () {
            if (state.page > 1) {
                loadLogs(state.page - 1);
            }
        });
        elements.nextPage.addEventListener('click', function () {
            if (state.page < state.totalPages) {
                loadLogs(state.page + 1);
            }
        });
    }

    initializeTypeLabels();
    bindEvents();
    loadCurrentAdmin();
    loadLogs(1);
}());
