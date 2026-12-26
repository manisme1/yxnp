(function () {
    'use strict';

    var ui = window.AdminUi;
    var PAGE_SIZE = 10;
    var state = {
        records: [],
        page: 1,
        total: 0,
        totalPages: 1,
        auditTarget: null,
        auditStatus: null,
        auditing: false
    };
    var elements = {
        pageMessage: document.getElementById('page-message'),
        refreshButton: document.getElementById('supply-refresh-button'),
        tableBody: document.getElementById('supply-table-body'),
        previousPage: document.getElementById('previous-page'),
        nextPage: document.getElementById('next-page'),
        pageSummary: document.getElementById('page-summary'),
        totalSummary: document.getElementById('total-summary'),
        detailDialog: document.getElementById('supply-detail-dialog'),
        detailCloseButton: document.getElementById('detail-close-button'),
        detailImage: document.getElementById('admin-supply-detail-image'),
        detailProductName: document.getElementById('detail-product-name'),
        detailSupplyId: document.getElementById('detail-supply-id'),
        detailFarmer: document.getElementById('detail-farmer'),
        detailCategory: document.getElementById('detail-category'),
        detailPrice: document.getElementById('detail-price'),
        detailStock: document.getElementById('detail-stock'),
        detailOrigin: document.getElementById('detail-origin'),
        detailAuditStatus: document.getElementById('detail-audit-status'),
        detailCreateTime: document.getElementById('detail-create-time'),
        detailDescription: document.getElementById('detail-description'),
        detailAuditRemark: document.getElementById('detail-audit-remark'),
        auditDialog: document.getElementById('audit-dialog'),
        auditForm: document.getElementById('audit-form'),
        auditDialogTitle: document.getElementById('audit-dialog-title'),
        auditTargetText: document.getElementById('audit-target-text'),
        auditRemarkField: document.getElementById('audit-remark-field'),
        auditRemark: document.getElementById('audit-remark'),
        auditFormError: document.getElementById('audit-form-error'),
        auditCancelButton: document.getElementById('audit-cancel-button'),
        auditSubmitButton: document.getElementById('audit-submit-button'),
        lastAuditCard: document.getElementById('last-audit-card'),
        lastAuditProduct: document.getElementById('last-audit-product'),
        lastAuditStatus: document.getElementById('last-audit-status'),
        lastAuditMeta: document.getElementById('last-audit-meta'),
        lastAuditRemark: document.getElementById('last-audit-remark')
    };

    function auditStatusLabel(status) {
        if (Number(status) === 0) {
            return '待审核';
        }
        if (Number(status) === 1) {
            return '审核通过';
        }
        if (Number(status) === 2) {
            return '审核拒绝';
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

    function farmerText(supply) {
        var name = supply.farmerRealName || supply.farmerUsername;
        return name ? name : '农户 #' + supply.farmerId;
    }

    function categoryText(supply) {
        return supply.categoryName ? supply.categoryName : '分类 #' + supply.categoryId;
    }

    function imagePlaceholder() {
        var placeholder = document.createElement('span');
        placeholder.className = 'admin-supply-image-placeholder';
        placeholder.textContent = '暂无图片';
        return placeholder;
    }

    function renderSupplyImage(container, url, alt) {
        container.textContent = '';
        if (url) {
            var image = document.createElement('img');
            image.src = url;
            image.alt = alt || '供应商品图片';
            image.addEventListener('error', function () {
                container.textContent = '';
                container.appendChild(imagePlaceholder());
            });
            container.appendChild(image);
        } else {
            container.appendChild(imagePlaceholder());
        }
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
            elements.tableBody.appendChild(emptyRow(
                    '当前没有待审核的供应信息。'));
        } else {
            state.records.forEach(function (supply) {
                var row = document.createElement('tr');
                var displayName = ui.text(supply.productName, '未命名商品');

                var imageCell = document.createElement('td');
                imageCell.className = 'supply-thumb-cell';
                var thumbnail = document.createElement('div');
                thumbnail.className = 'admin-supply-thumb';
                renderSupplyImage(thumbnail, supply.imageUrl, displayName + ' 商品图片');
                imageCell.appendChild(thumbnail);
                row.appendChild(imageCell);

                var productCell = document.createElement('td');
                var productName = document.createElement('span');
                productName.className = 'cell-title';
                productName.textContent = displayName;
                productCell.appendChild(productName);
                var productCode = document.createElement('span');
                productCode.className = 'cell-note';
                productCode.textContent = '编号 #' + supply.id;
                productCell.appendChild(productCode);
                row.appendChild(productCell);

                ui.appendCell(row, farmerText(supply));
                ui.appendCell(row, categoryText(supply));

                var priceCell = document.createElement('td');
                var price = document.createElement('span');
                price.className = 'cell-title';
                price.textContent = ui.formatAmount(supply.price)
                        + (supply.unit ? ' / ' + supply.unit : '');
                priceCell.appendChild(price);
                var stock = document.createElement('span');
                stock.className = 'cell-note';
                stock.textContent = '库存 ' + ui.text(supply.stock, '—')
                        + (supply.unit ? ' ' + supply.unit : '');
                priceCell.appendChild(stock);
                row.appendChild(priceCell);

                ui.appendCell(row, ui.text(supply.origin, '—'), 'cell-wrap');
                ui.appendCell(row, ui.formatDateTime(supply.createTime));

                var statusCell = document.createElement('td');
                statusCell.appendChild(ui.createBadge(
                        auditStatusLabel(supply.auditStatus),
                        auditStatusClass(supply.auditStatus)));
                row.appendChild(statusCell);

                var actionsCell = document.createElement('td');
                var actions = document.createElement('div');
                actions.className = 'cell-actions';
                var detailButton = document.createElement('button');
                detailButton.type = 'button';
                detailButton.className = 'btn btn-secondary btn-small';
                detailButton.textContent = '查看详情';
                detailButton.addEventListener('click', function () {
                    openDetailDialog(supply);
                });
                actions.appendChild(detailButton);
                if (Number(supply.auditStatus) === 0) {
                    var approveButton = document.createElement('button');
                    approveButton.type = 'button';
                    approveButton.className = 'btn btn-enable btn-small';
                    approveButton.textContent = '通过';
                    approveButton.addEventListener('click', function () {
                        openAuditDialog(supply, 1);
                    });
                    var rejectButton = document.createElement('button');
                    rejectButton.type = 'button';
                    rejectButton.className = 'btn btn-disable btn-small';
                    rejectButton.textContent = '拒绝';
                    rejectButton.addEventListener('click', function () {
                        openAuditDialog(supply, 2);
                    });
                    actions.appendChild(approveButton);
                    actions.appendChild(rejectButton);
                }
                actionsCell.appendChild(actions);
                row.appendChild(actionsCell);
                elements.tableBody.appendChild(row);
            });
        }
        elements.totalSummary.textContent = '共 ' + ui.formatInteger(state.total) + ' 条待审核';
        elements.pageSummary.textContent = '第 ' + state.page + ' / '
                + Math.max(1, state.totalPages) + ' 页';
        elements.previousPage.disabled = state.page <= 1;
        elements.nextPage.disabled = state.page >= state.totalPages;
    }

    async function loadSupplies(targetPage) {
        elements.refreshButton.disabled = true;
        elements.previousPage.disabled = true;
        elements.nextPage.disabled = true;
        try {
            var body = await ui.request('/api/admin/supplies/pending?page='
                    + encodeURIComponent(targetPage) + '&pageSize=' + PAGE_SIZE);
            var data = body.data || {};
            state.records = Array.isArray(data.records) ? data.records : [];
            state.page = Number(data.page) || targetPage;
            state.total = Number(data.total) || 0;
            state.totalPages = Math.max(1, Number(data.totalPages) || 1);
            if (state.records.length === 0 && state.total > 0 && state.page > 1) {
                await loadSupplies(state.page - 1);
                return;
            }
            renderList();
        } catch (error) {
            state.records = [];
            state.total = 0;
            state.totalPages = 1;
            renderList();
            ui.showMessage(elements.pageMessage,
                    ui.errorText(error, '待审核供应列表加载失败，请稍后重试。'), 'error');
        } finally {
            elements.refreshButton.disabled = false;
            if (state.records.length > 0) {
                elements.previousPage.disabled = state.page <= 1;
                elements.nextPage.disabled = state.page >= state.totalPages;
            }
        }
    }

    function openDetailDialog(supply) {
        renderSupplyImage(elements.detailImage, supply.imageUrl,
                ui.text(supply.productName, '供应商品') + ' 商品图片');
        elements.detailProductName.textContent = ui.text(supply.productName, '—');
        elements.detailSupplyId.textContent = '#' + supply.id;
        elements.detailFarmer.textContent = farmerText(supply)
                + (supply.farmerUsername ? '（' + supply.farmerUsername + '）' : '');
        elements.detailCategory.textContent = categoryText(supply);
        elements.detailPrice.textContent = ui.formatAmount(supply.price)
                + (supply.unit ? ' / ' + supply.unit : '');
        elements.detailStock.textContent = ui.text(supply.stock, '—')
                + (supply.unit ? ' ' + supply.unit : '');
        elements.detailOrigin.textContent = ui.text(supply.origin, '—');
        elements.detailAuditStatus.textContent = auditStatusLabel(supply.auditStatus);
        elements.detailCreateTime.textContent = ui.formatDateTime(supply.createTime);
        elements.detailDescription.textContent = ui.text(supply.description, '—');
        elements.detailAuditRemark.textContent = ui.text(supply.auditRemark, '—');
        elements.detailDialog.showModal();
    }

    function openAuditDialog(supply, status) {
        state.auditTarget = supply;
        state.auditStatus = status;
        elements.auditDialogTitle.textContent = status === 1 ? '通过供应审核' : '拒绝供应信息';
        elements.auditTargetText.textContent = '供应 #' + supply.id + ' · '
                + ui.text(supply.productName, '未命名商品') + ' · '
                + farmerText(supply);
        elements.auditRemark.value = '';
        elements.auditRemarkField.hidden = status === 1;
        ui.showMessage(elements.auditFormError, '', '');
        elements.auditDialog.showModal();
    }

    function showAuditResult(supply) {
        elements.lastAuditProduct.textContent = '供应 #' + supply.id + ' · '
                + ui.text(supply.productName, '未命名商品');
        elements.lastAuditStatus.textContent = '';
        elements.lastAuditStatus.appendChild(ui.createBadge(
                auditStatusLabel(supply.auditStatus), auditStatusClass(supply.auditStatus)));
        elements.lastAuditMeta.textContent = '农户：' + farmerText(supply)
                + '；分类：' + categoryText(supply);
        elements.lastAuditRemark.textContent = '审核意见：'
                + ui.text(supply.auditRemark, '无');
        elements.lastAuditCard.hidden = false;
    }

    async function submitAudit(event) {
        event.preventDefault();
        if (state.auditing || !state.auditTarget) {
            return;
        }
        var status = state.auditStatus;
        var remark = elements.auditRemark.value.trim();
        if (status === 2 && remark.length > 255) {
            ui.showMessage(elements.auditFormError, '审核意见不能超过 255 个字符。', 'error');
            return;
        }
        var supply = state.auditTarget;
        state.auditing = true;
        ui.setButtonBusy(elements.auditSubmitButton, true, '提交中…');
        try {
            var body = await ui.request('/api/admin/supplies/'
                    + encodeURIComponent(supply.id) + '/audit', {
                method: 'PATCH',
                body: {auditStatus: status, auditRemark: status === 2 ? (remark || null) : null}
            });
            var updated = body.data || {};
            elements.auditDialog.close();
            showAuditResult(updated);
            await loadSupplies(state.page);
            if (typeof ui.refreshAdminSupplyBadge === 'function') {
                await ui.refreshAdminSupplyBadge();
            }
            ui.showMessage(elements.pageMessage,
                    status === 1 ? '供应信息已审核通过。' : '供应信息已审核拒绝。', 'success');
        } catch (error) {
            ui.showMessage(elements.auditFormError,
                    ui.errorText(error, '审核提交失败，请稍后重试。'), 'error');
        } finally {
            state.auditing = false;
            ui.setButtonBusy(elements.auditSubmitButton, false);
        }
    }

    elements.refreshButton.addEventListener('click', async function () {
        ui.showMessage(elements.pageMessage, '', '');
        await loadSupplies(state.page);
    });
    elements.previousPage.addEventListener('click', async function () {
        if (state.page > 1) {
            ui.showMessage(elements.pageMessage, '', '');
            await loadSupplies(state.page - 1);
        }
    });
    elements.nextPage.addEventListener('click', async function () {
        if (state.page < state.totalPages) {
            ui.showMessage(elements.pageMessage, '', '');
            await loadSupplies(state.page + 1);
        }
    });
    elements.detailCloseButton.addEventListener('click', function () {
        elements.detailDialog.close();
    });
    elements.auditCancelButton.addEventListener('click', function () {
        elements.auditDialog.close();
    });
    elements.auditForm.addEventListener('submit', submitAudit);
    elements.detailDialog.addEventListener('click', function (event) {
        if (event.target === elements.detailDialog) {
            elements.detailDialog.close();
        }
    });
    elements.auditDialog.addEventListener('click', function (event) {
        if (event.target === elements.auditDialog) {
            elements.auditDialog.close();
        }
    });

    loadSupplies(1);
}());
