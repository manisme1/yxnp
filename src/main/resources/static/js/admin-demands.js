(function () {
    'use strict';

    var ui = window.AdminUi;
    var PAGE_SIZE = 10;
    var state = {
        records: [],
        categories: [],
        categoryMap: {},
        userCache: {},
        page: 1,
        total: 0,
        totalPages: 1,
        auditTarget: null,
        auditStatus: null,
        auditing: false,
        detailRequestId: 0
    };
    var elements = {
        pageMessage: document.getElementById('page-message'),
        statusFilter: document.getElementById('demand-status-filter'),
        categoryFilter: document.getElementById('demand-category-filter'),
        filterForm: document.getElementById('demand-filter-form'),
        resetFilter: document.getElementById('demand-filter-reset'),
        refreshButton: document.getElementById('demand-refresh-button'),
        tableBody: document.getElementById('demand-table-body'),
        previousPage: document.getElementById('previous-page'),
        nextPage: document.getElementById('next-page'),
        pageSummary: document.getElementById('page-summary'),
        totalSummary: document.getElementById('total-summary'),
        detailDialog: document.getElementById('demand-detail-dialog'),
        detailCloseButton: document.getElementById('demand-detail-close-button'),
        detailId: document.getElementById('demand-detail-id'),
        detailTitle: document.getElementById('demand-detail-title'),
        detailBuyer: document.getElementById('demand-detail-buyer'),
        detailCategory: document.getElementById('demand-detail-category'),
        detailQuantity: document.getElementById('demand-detail-quantity'),
        detailPrice: document.getElementById('demand-detail-price'),
        detailDeadline: document.getElementById('demand-detail-deadline'),
        detailAddress: document.getElementById('demand-detail-address'),
        detailStatus: document.getElementById('demand-detail-status'),
        detailCreated: document.getElementById('demand-detail-created'),
        detailDescription: document.getElementById('demand-detail-description'),
        detailRemark: document.getElementById('demand-detail-remark'),
        auditDialog: document.getElementById('demand-audit-dialog'),
        auditForm: document.getElementById('demand-audit-form'),
        auditTitle: document.getElementById('demand-audit-title'),
        auditTarget: document.getElementById('demand-audit-target'),
        auditRemarkField: document.getElementById('demand-audit-remark-field'),
        auditRemark: document.getElementById('demand-audit-remark'),
        auditError: document.getElementById('demand-audit-error'),
        auditCancelButton: document.getElementById('demand-audit-cancel-button'),
        auditSubmitButton: document.getElementById('demand-audit-submit-button'),
        lastAuditCard: document.getElementById('last-audit-card'),
        lastAuditDemand: document.getElementById('last-audit-demand'),
        lastAuditStatus: document.getElementById('last-audit-status'),
        lastAuditMeta: document.getElementById('last-audit-meta'),
        lastAuditRemark: document.getElementById('last-audit-remark')
    };

    function auditStatusLabel(status) {
        if (Number(status) === 0) {
            return '待审核';
        }
        if (Number(status) === 1) {
            return '已通过';
        }
        if (Number(status) === 2) {
            return '已拒绝';
        }
        return '未知状态';
    }

    function auditStatusClass(status) {
        if (Number(status) === 0) {
            return 'status-pending';
        }
        if (Number(status) === 1) {
            return 'status-approved';
        }
        if (Number(status) === 2) {
            return 'status-rejected';
        }
        return 'status-neutral';
    }

    function categoryName(categoryId) {
        return state.categoryMap[String(categoryId)]
                || ('分类 #' + ui.text(categoryId, '—'));
    }

    function buyerLabel(demand) {
        return '采购商 #' + demand.buyerId;
    }

    function emptyRow(message) {
        var row = document.createElement('tr');
        var cell = document.createElement('td');
        cell.colSpan = 9;
        cell.className = 'table-empty';
        cell.textContent = message;
        row.appendChild(cell);
        return row;
    }

    function renderList() {
        elements.tableBody.textContent = '';
        if (state.records.length === 0) {
            elements.tableBody.appendChild(emptyRow('没有符合条件的采购需求。'));
        } else {
            state.records.forEach(function (demand) {
                var row = document.createElement('tr');

                var titleCell = document.createElement('td');
                var title = document.createElement('span');
                title.className = 'cell-title';
                title.textContent = ui.text(demand.title, '未命名需求');
                titleCell.appendChild(title);
                var code = document.createElement('span');
                code.className = 'cell-note';
                code.textContent = '编号 #' + demand.id;
                titleCell.appendChild(code);
                row.appendChild(titleCell);

                ui.appendCell(row, buyerLabel(demand));
                ui.appendCell(row, categoryName(demand.categoryId));
                ui.appendCell(row, ui.text(demand.quantity, '—'));
                ui.appendCell(row, ui.formatAmount(demand.expectedPrice));
                ui.appendCell(row, ui.text(demand.deadline, '—'));

                var statusCell = document.createElement('td');
                statusCell.appendChild(ui.createBadge(
                        auditStatusLabel(demand.auditStatus),
                        auditStatusClass(demand.auditStatus)));
                row.appendChild(statusCell);
                ui.appendCell(row, ui.formatDateTime(demand.createTime));

                var actionCell = document.createElement('td');
                var actions = document.createElement('div');
                actions.className = 'cell-actions';
                var detailButton = document.createElement('button');
                detailButton.type = 'button';
                detailButton.className = 'btn btn-secondary btn-small';
                detailButton.textContent = '查看详情';
                detailButton.addEventListener('click', function () {
                    openDetailDialog(demand);
                });
                actions.appendChild(detailButton);
                if (Number(demand.auditStatus) === 0) {
                    var approveButton = document.createElement('button');
                    approveButton.type = 'button';
                    approveButton.className = 'btn btn-enable btn-small';
                    approveButton.textContent = '通过';
                    approveButton.addEventListener('click', function () {
                        openAuditDialog(demand, 1);
                    });
                    var rejectButton = document.createElement('button');
                    rejectButton.type = 'button';
                    rejectButton.className = 'btn btn-disable btn-small';
                    rejectButton.textContent = '拒绝';
                    rejectButton.addEventListener('click', function () {
                        openAuditDialog(demand, 2);
                    });
                    actions.appendChild(approveButton);
                    actions.appendChild(rejectButton);
                }
                actionCell.appendChild(actions);
                row.appendChild(actionCell);
                elements.tableBody.appendChild(row);
            });
        }
        elements.totalSummary.textContent = '共 ' + ui.formatInteger(state.total) + ' 条需求';
        elements.pageSummary.textContent = '第 ' + state.page + ' / '
                + Math.max(1, state.totalPages) + ' 页';
        elements.previousPage.disabled = state.page <= 1;
        elements.nextPage.disabled = state.page >= state.totalPages;
    }

    async function loadCategories() {
        try {
            var body = await ui.request('/api/admin/categories');
            state.categories = Array.isArray(body.data) ? body.data : [];
        } catch (error) {
            state.categories = [];
            ui.showMessage(elements.pageMessage,
                    ui.errorText(error, '分类列表加载失败，分类筛选可能不完整。'), 'error');
        }
        state.categoryMap = {};
        elements.categoryFilter.textContent = '';
        var allOption = document.createElement('option');
        allOption.value = '';
        allOption.textContent = '全部分类';
        elements.categoryFilter.appendChild(allOption);
        state.categories.forEach(function (category) {
            state.categoryMap[String(category.id)] = category.categoryName;
            var option = document.createElement('option');
            option.value = String(category.id);
            option.textContent = ui.text(category.categoryName, '未命名分类');
            elements.categoryFilter.appendChild(option);
        });
    }

    function buildQuery(page) {
        var params = ['page=' + encodeURIComponent(page), 'pageSize=' + PAGE_SIZE];
        if (elements.statusFilter.value !== '') {
            params.push('auditStatus=' + encodeURIComponent(elements.statusFilter.value));
        }
        if (elements.categoryFilter.value !== '') {
            params.push('categoryId=' + encodeURIComponent(elements.categoryFilter.value));
        }
        return params.join('&');
    }

    async function loadDemands(targetPage) {
        elements.refreshButton.disabled = true;
        elements.previousPage.disabled = true;
        elements.nextPage.disabled = true;
        try {
            var body = await ui.request('/api/admin/demands?' + buildQuery(targetPage));
            var data = body.data || {};
            state.records = Array.isArray(data.records) ? data.records : [];
            state.page = Number(data.page) || targetPage;
            state.total = Number(data.total) || 0;
            state.totalPages = Math.max(1, Number(data.totalPages) || 1);
            if (state.records.length === 0 && state.total > 0 && state.page > 1) {
                await loadDemands(state.page - 1);
                return;
            }
            renderList();
        } catch (error) {
            state.records = [];
            state.total = 0;
            state.totalPages = 1;
            renderList();
            ui.showMessage(elements.pageMessage,
                    ui.errorText(error, '采购需求列表加载失败，请稍后重试。'), 'error');
        } finally {
            elements.refreshButton.disabled = false;
            if (state.records.length > 0) {
                elements.previousPage.disabled = state.page <= 1;
                elements.nextPage.disabled = state.page >= state.totalPages;
            }
        }
    }

    async function openDetailDialog(demand) {
        var requestId = ++state.detailRequestId;
        elements.detailId.textContent = '#' + demand.id;
        elements.detailTitle.textContent = ui.text(demand.title, '—');
        elements.detailCategory.textContent = categoryName(demand.categoryId);
        elements.detailQuantity.textContent = ui.text(demand.quantity, '—');
        elements.detailPrice.textContent = ui.formatAmount(demand.expectedPrice);
        elements.detailDeadline.textContent = ui.text(demand.deadline, '—');
        elements.detailAddress.textContent = ui.text(demand.deliveryAddress, '—');
        elements.detailStatus.textContent = auditStatusLabel(demand.auditStatus);
        elements.detailCreated.textContent = ui.formatDateTime(demand.createTime);
        elements.detailDescription.textContent = ui.text(demand.description, '—');
        elements.detailRemark.textContent = ui.text(demand.auditRemark, '—');
        var cachedUser = state.userCache[String(demand.buyerId)];
        elements.detailBuyer.textContent = cachedUser
                ? displayUser(cachedUser, demand.buyerId)
                : '采购商 #' + demand.buyerId + '（正在加载用户信息…）';
        elements.detailDialog.showModal();
        if (cachedUser) {
            return;
        }
        try {
            var body = await ui.request('/api/admin/users/'
                    + encodeURIComponent(demand.buyerId));
            if (requestId !== state.detailRequestId) {
                return;
            }
            if (body.data) {
                state.userCache[String(demand.buyerId)] = body.data;
                elements.detailBuyer.textContent = displayUser(body.data, demand.buyerId);
            }
        } catch (error) {
            if (requestId === state.detailRequestId) {
                elements.detailBuyer.textContent = '采购商 #' + demand.buyerId
                        + '（用户信息暂不可用）';
            }
        }
    }

    function displayUser(user, fallbackId) {
        var name = user.realName || user.username || ('采购商 #' + fallbackId);
        var details = [];
        if (user.username && user.username !== name) {
            details.push('账号 ' + user.username);
        }
        details.push('用户编号 #' + (user.userId || fallbackId));
        return name + '（' + details.join(' · ') + '）';
    }

    function openAuditDialog(demand, status) {
        state.auditTarget = demand;
        state.auditStatus = status;
        elements.auditTitle.textContent = status === 1 ? '通过采购需求审核' : '拒绝采购需求';
        elements.auditTarget.textContent = '需求 #' + demand.id + ' · '
                + ui.text(demand.title, '未命名需求') + ' · ' + buyerLabel(demand);
        elements.auditRemark.value = '';
        elements.auditRemarkField.hidden = status === 1;
        ui.showMessage(elements.auditError, '', '');
        elements.auditDialog.showModal();
    }

    function showAuditResult(demand) {
        elements.lastAuditDemand.textContent = '需求 #' + demand.id + ' · '
                + ui.text(demand.title, '未命名需求');
        elements.lastAuditStatus.textContent = '';
        elements.lastAuditStatus.appendChild(ui.createBadge(
                auditStatusLabel(demand.auditStatus), auditStatusClass(demand.auditStatus)));
        elements.lastAuditMeta.textContent = '采购商 #' + demand.buyerId
                + '；分类：' + categoryName(demand.categoryId);
        elements.lastAuditRemark.textContent = '审核意见：'
                + ui.text(demand.auditRemark, '无');
        elements.lastAuditCard.hidden = false;
    }

    async function submitAudit(event) {
        event.preventDefault();
        if (state.auditing || !state.auditTarget) {
            return;
        }
        var status = state.auditStatus;
        var remark = elements.auditRemark.value.trim();
        if (status === 2 && !remark) {
            ui.showMessage(elements.auditError, '拒绝采购需求时必须填写审核意见。', 'error');
            elements.auditRemark.focus();
            return;
        }
        if (status === 2 && remark.length > 255) {
            ui.showMessage(elements.auditError, '审核意见不能超过 255 个字符。', 'error');
            return;
        }
        var demand = state.auditTarget;
        state.auditing = true;
        ui.setButtonBusy(elements.auditSubmitButton, true, '提交中…');
        try {
            var body = await ui.request('/api/admin/demands/'
                    + encodeURIComponent(demand.id) + '/audit', {
                method: 'PATCH',
                body: {auditStatus: status, auditRemark: status === 2 ? remark : null}
            });
            var updated = body.data || {};
            elements.auditDialog.close();
            showAuditResult(updated);
            await loadDemands(state.page);
            if (typeof ui.refreshAdminDemandBadge === 'function') {
                await ui.refreshAdminDemandBadge();
            }
            ui.showMessage(elements.pageMessage,
                    status === 1 ? '采购需求已审核通过。' : '采购需求已审核拒绝。', 'success');
        } catch (error) {
            ui.showMessage(elements.auditError,
                    ui.errorText(error, '审核提交失败，请稍后重试。'), 'error');
        } finally {
            state.auditing = false;
            ui.setButtonBusy(elements.auditSubmitButton, false);
        }
    }

    elements.filterForm.addEventListener('submit', async function (event) {
        event.preventDefault();
        ui.showMessage(elements.pageMessage, '', '');
        await loadDemands(1);
    });
    elements.resetFilter.addEventListener('click', async function () {
        elements.statusFilter.value = '';
        elements.categoryFilter.value = '';
        ui.showMessage(elements.pageMessage, '', '');
        await loadDemands(1);
    });
    elements.refreshButton.addEventListener('click', async function () {
        ui.showMessage(elements.pageMessage, '', '');
        await loadDemands(state.page);
    });
    elements.previousPage.addEventListener('click', async function () {
        if (state.page > 1) {
            await loadDemands(state.page - 1);
        }
    });
    elements.nextPage.addEventListener('click', async function () {
        if (state.page < state.totalPages) {
            await loadDemands(state.page + 1);
        }
    });
    elements.detailCloseButton.addEventListener('click', function () {
        state.detailRequestId += 1;
        elements.detailDialog.close();
    });
    elements.auditCancelButton.addEventListener('click', function () {
        elements.auditDialog.close();
    });
    elements.auditForm.addEventListener('submit', submitAudit);
    elements.detailDialog.addEventListener('click', function (event) {
        if (event.target === elements.detailDialog) {
            state.detailRequestId += 1;
            elements.detailDialog.close();
        }
    });
    elements.auditDialog.addEventListener('click', function (event) {
        if (event.target === elements.auditDialog) {
            elements.auditDialog.close();
        }
    });

    (async function initialize() {
        await loadCategories();
        await loadDemands(1);
    }());
}());
