(function () {
    'use strict';

    var PAGE_SIZE = 10;
    var state = {
        page: 1,
        total: 0,
        totalPages: 0,
        requestId: 0,
        detailRequestId: 0
    };

    var elements = {
        adminName: document.getElementById('current-admin-name'),
        filterForm: document.getElementById('filter-form'),
        filterOrderNo: document.getElementById('filter-order-no'),
        filterStatus: document.getElementById('filter-status'),
        filterPayStatus: document.getElementById('filter-pay-status'),
        filterBuyerId: document.getElementById('filter-buyer-id'),
        filterFarmerId: document.getElementById('filter-farmer-id'),
        filterStartTime: document.getElementById('filter-start-time'),
        filterEndTime: document.getElementById('filter-end-time'),
        filterSort: document.getElementById('filter-sort'),
        resetButton: document.getElementById('reset-button'),
        message: document.getElementById('message'),
        tableBody: document.getElementById('order-table-body'),
        previousPage: document.getElementById('previous-page'),
        nextPage: document.getElementById('next-page'),
        pageSummary: document.getElementById('page-summary'),
        totalSummary: document.getElementById('total-summary'),
        detailDialog: document.getElementById('order-detail-dialog'),
        detailContent: document.getElementById('order-detail-content'),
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
        var date = new Date(String(value).replace(' ', 'T'));
        if (isNaN(date.getTime())) {
            return String(value);
        }
        return date.toLocaleString('zh-CN', {hour12: false});
    }

    function formatMoney(value) {
        if (value === null || value === undefined || value === '') {
            return '—';
        }
        var amount = Number(value);
        if (!isFinite(amount)) {
            return String(value);
        }
        return amount.toFixed(2);
    }

    function orderStatusText(status) {
        if (status === 0) {
            return '待确认';
        }
        if (status === 1) {
            return '已确认待支付';
        }
        if (status === 2) {
            return '已支付待发货';
        }
        if (status === 3) {
            return '已发货待收货';
        }
        if (status === 4) {
            return '已完成';
        }
        return '未知状态';
    }

    function orderStatusClass(status) {
        if (status === 0 || status === 1) {
            return 'status-waiting';
        }
        if (status === 2 || status === 3) {
            return 'status-progress';
        }
        if (status === 4) {
            return 'status-complete';
        }
        return '';
    }

    function payStatusText(status) {
        if (status === 0) {
            return '未支付';
        }
        if (status === 1) {
            return '已支付';
        }
        return '未知状态';
    }

    function payMethodText(method) {
        if (!method) {
            return '—';
        }
        if (String(method).toUpperCase() === 'SIMULATED') {
            return '模拟支付';
        }
        return String(method);
    }

    function setLoadingRow(text) {
        elements.tableBody.textContent = '';
        var row = document.createElement('tr');
        var cell = document.createElement('td');
        cell.colSpan = 11;
        cell.className = 'table-empty';
        cell.textContent = text;
        row.appendChild(cell);
        elements.tableBody.appendChild(row);
    }

    function makeCell(value, className) {
        var cell = document.createElement('td');
        if (className) {
            cell.className = className;
        }
        cell.textContent = displayValue(value);
        return cell;
    }

    function makeStatusCell(text, statusKind) {
        var cell = document.createElement('td');
        var badge = document.createElement('span');
        badge.className = 'order-status-badge ' + statusKind;
        badge.textContent = text;
        cell.appendChild(badge);
        return cell;
    }

    function createOrderRow(order) {
        var row = document.createElement('tr');
        row.appendChild(makeCell(order.orderNo, 'order-no-cell'));
        row.appendChild(makeCell(order.item && order.item.productName, 'product-name-cell'));
        row.appendChild(makeCell(order.buyerName));
        row.appendChild(makeCell(order.farmerName));
        row.appendChild(makeCell(order.buyerId));
        row.appendChild(makeCell(order.farmerId));
        row.appendChild(makeCell(formatMoney(order.orderAmount), 'money-cell'));
        row.appendChild(makeStatusCell(orderStatusText(order.orderStatus),
            orderStatusClass(order.orderStatus)));
        row.appendChild(makeStatusCell(payStatusText(order.payStatus),
            order.payStatus === 1 ? 'status-complete' : 'status-waiting'));
        row.appendChild(makeCell(formatTime(order.createTime)));

        var actionCell = document.createElement('td');
        var detailButton = document.createElement('button');
        detailButton.type = 'button';
        detailButton.className = 'btn btn-secondary btn-small';
        detailButton.textContent = '查看详情';
        detailButton.addEventListener('click', function () {
            openDetail(order.orderId);
        });
        actionCell.appendChild(detailButton);
        row.appendChild(actionCell);
        return row;
    }

    function renderOrders(records) {
        elements.tableBody.textContent = '';
        if (!Array.isArray(records) || records.length === 0) {
            setLoadingRow('暂无符合条件的订单');
            return;
        }
        records.forEach(function (order) {
            elements.tableBody.appendChild(createOrderRow(order));
        });
    }

    function updatePagination() {
        elements.pageSummary.textContent = '第 ' + (state.total === 0 ? 0 : state.page)
            + ' / ' + state.totalPages + ' 页';
        elements.totalSummary.textContent = '共 ' + state.total + ' 条';
        elements.previousPage.disabled = state.page <= 1 || state.total === 0;
        elements.nextPage.disabled = state.total === 0 || state.page >= state.totalPages;
    }

    function isPositiveInteger(value) {
        return /^[1-9]\d*$/.test(value);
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
        var buyerId = elements.filterBuyerId.value.trim();
        var farmerId = elements.filterFarmerId.value.trim();
        if (buyerId && !isPositiveInteger(buyerId)) {
            return '采购商 ID 必须为正整数。';
        }
        if (farmerId && !isPositiveInteger(farmerId)) {
            return '农户 ID 必须为正整数。';
        }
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
        var orderNo = elements.filterOrderNo.value.trim();
        var buyerId = elements.filterBuyerId.value.trim();
        var farmerId = elements.filterFarmerId.value.trim();
        if (orderNo) {
            params.set('orderNo', orderNo);
        }
        if (elements.filterStatus.value !== '') {
            params.set('status', elements.filterStatus.value);
        }
        if (elements.filterPayStatus.value !== '') {
            params.set('payStatus', elements.filterPayStatus.value);
        }
        if (buyerId) {
            params.set('buyerId', buyerId);
        }
        if (farmerId) {
            params.set('farmerId', farmerId);
        }
        if (elements.filterStartTime.value) {
            params.set('startTime', elements.filterStartTime.value);
        }
        if (elements.filterEndTime.value) {
            params.set('endTime', elements.filterEndTime.value);
        }
        if (elements.filterSort.value) {
            params.set('sort', elements.filterSort.value);
        }
        return params.toString();
    }

    async function loadOrders(page) {
        var validationMessage = validateFilters();
        if (validationMessage) {
            showMessage(validationMessage, 'error');
            return;
        }
        clearMessage();
        var requestId = ++state.requestId;
        setLoadingRow('正在加载订单列表...');
        try {
            var response = await fetch('/api/orders/admin?' + buildQuery(page), {
                method: 'GET',
                credentials: 'same-origin',
                headers: {'Accept': 'application/json'}
            });
            var body = await readJson(response);
            if (requestId !== state.requestId) {
                return;
            }
            if (!response.ok || !body || !body.success || !body.data) {
                setLoadingRow('订单列表加载失败');
                showMessage((body && body.message) || '订单列表加载失败，请稍后重试。', 'error');
                return;
            }

            var data = body.data;
            state.total = data.total;
            state.totalPages = data.totalPages;
            if (data.totalPages > 0 && page > data.totalPages) {
                await loadOrders(data.totalPages);
                return;
            }
            state.page = data.page;
            renderOrders(data.records);
            updatePagination();
            if (data.total === 0) {
                showMessage('没有找到符合条件的订单。', '');
            }
        } catch (error) {
            if (requestId === state.requestId) {
                setLoadingRow('订单列表加载失败');
                showMessage('网络请求失败，请检查网络后重试。', 'error');
                updatePagination();
            }
        }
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
                showMessage('仅管理员可以访问订单管理页面。', 'error');
                return false;
            }
            elements.adminName.textContent = '管理员：'
                + displayValue(body.data.realName || body.data.username);
            return true;
        } catch (error) {
            showMessage('无法确认当前登录身份，请稍后重试。', 'error');
            return false;
        }
    }

    function newDetailSection(title) {
        var section = document.createElement('section');
        section.className = 'order-detail-section';
        var heading = document.createElement('h3');
        heading.textContent = title;
        section.appendChild(heading);
        return section;
    }

    function addDetailPair(grid, label, value, wide) {
        var dt = document.createElement('dt');
        var dd = document.createElement('dd');
        dt.textContent = label;
        dd.textContent = displayValue(value);
        if (wide) {
            dt.className = 'wide-label';
            dd.className = 'wide-value';
        }
        grid.appendChild(dt);
        grid.appendChild(dd);
    }

    function buildDetailSection(title, pairs) {
        var section = newDetailSection(title);
        var grid = document.createElement('dl');
        grid.className = 'order-detail-grid';
        pairs.forEach(function (pair) {
            addDetailPair(grid, pair[0], pair[1], pair[2] === true);
        });
        section.appendChild(grid);
        return section;
    }

    function buildItemSection(order) {
        var section = newDetailSection('商品明细');
        var item = order.item;
        var table = document.createElement('table');
        table.className = 'detail-item-table';
        var head = document.createElement('thead');
        var headRow = document.createElement('tr');
        ['商品名称', '单价', '数量', '单位', '小计'].forEach(function (text) {
            var th = document.createElement('th');
            th.scope = 'col';
            th.textContent = text;
            headRow.appendChild(th);
        });
        head.appendChild(headRow);
        table.appendChild(head);

        var body = document.createElement('tbody');
        var row = document.createElement('tr');
        if (item) {
            row.appendChild(makePlainCell(item.productName));
            row.appendChild(makePlainCell(formatMoney(item.productPrice)));
            row.appendChild(makePlainCell(item.quantity));
            row.appendChild(makePlainCell(item.unit));
            row.appendChild(makePlainCell(formatMoney(item.subtotal)));
        } else {
            var emptyCell = document.createElement('td');
            emptyCell.colSpan = 5;
            emptyCell.className = 'table-empty';
            emptyCell.textContent = '订单缺少商品明细';
            row.appendChild(emptyCell);
        }
        body.appendChild(row);
        table.appendChild(body);
        section.appendChild(table);
        return section;
    }

    function makePlainCell(value) {
        var cell = document.createElement('td');
        cell.textContent = displayValue(value);
        return cell;
    }

    function renderDetail(order) {
        elements.detailContent.textContent = '';
        elements.detailContent.appendChild(buildDetailSection('订单信息', [
            ['订单号', order.orderNo],
            ['订单 ID', order.orderId],
            ['创建时间', formatTime(order.createTime)],
            ['更新时间', formatTime(order.updateTime)]
        ]));

        elements.detailContent.appendChild(buildDetailSection('买卖双方', [
            ['采购商', order.buyerName],
            ['采购商 ID', order.buyerId],
            ['农户', order.farmerName],
            ['农户 ID', order.farmerId]
        ]));

        elements.detailContent.appendChild(buildItemSection(order));

        elements.detailContent.appendChild(buildDetailSection('状态与支付', [
            ['订单状态', orderStatusText(order.orderStatus)],
            ['支付状态', payStatusText(order.payStatus)],
            ['订单金额', formatMoney(order.orderAmount)],
            ['支付方式', payMethodText(order.payMethod)],
            ['支付时间', formatTime(order.payTime)],
            ['发货时间', formatTime(order.shipTime)],
            ['收货时间', formatTime(order.receiveTime)]
        ]));

        elements.detailContent.appendChild(buildDetailSection('收货信息', [
            ['收货联系人', order.contactName],
            ['联系电话', order.contactPhone],
            ['收货地址', order.shippingAddress, true]
        ]));
    }

    function showDetailError(text) {
        elements.detailContent.textContent = '';
        var paragraph = document.createElement('p');
        paragraph.className = 'detail-error';
        paragraph.textContent = text;
        elements.detailContent.appendChild(paragraph);
    }

    async function openDetail(orderId) {
        var requestId = ++state.detailRequestId;
        elements.detailContent.textContent = '';
        var loading = document.createElement('p');
        loading.className = 'detail-loading';
        loading.textContent = '正在加载订单详情...';
        elements.detailContent.appendChild(loading);
        if (!elements.detailDialog.open) {
            elements.detailDialog.showModal();
        }
        try {
            var response = await fetch('/api/orders/admin/' + encodeURIComponent(orderId), {
                method: 'GET',
                credentials: 'same-origin',
                headers: {'Accept': 'application/json'}
            });
            var body = await readJson(response);
            if (requestId !== state.detailRequestId) {
                return;
            }
            if (!response.ok || !body || !body.success || !body.data) {
                showDetailError((body && body.message) || '订单详情加载失败，请稍后重试。');
                return;
            }
            renderDetail(body.data);
        } catch (error) {
            if (requestId === state.detailRequestId) {
                showDetailError('网络请求失败，请稍后重试。');
            }
        }
    }

    elements.filterForm.addEventListener('submit', function (event) {
        event.preventDefault();
        clearMessage();
        loadOrders(1);
    });

    elements.resetButton.addEventListener('click', function () {
        elements.filterForm.reset();
        clearMessage();
        loadOrders(1);
    });

    elements.previousPage.addEventListener('click', function () {
        if (state.page > 1) {
            loadOrders(state.page - 1);
        }
    });

    elements.nextPage.addEventListener('click', function () {
        if (state.page < state.totalPages) {
            loadOrders(state.page + 1);
        }
    });

    elements.closeDetailButton.addEventListener('click', function () {
        elements.detailDialog.close();
    });

    (async function initialize() {
        var loggedIn = await loadCurrentUser();
        if (!loggedIn) {
            setLoadingRow('无法加载订单列表');
            return;
        }
        await loadOrders(1);
    })();
}());
