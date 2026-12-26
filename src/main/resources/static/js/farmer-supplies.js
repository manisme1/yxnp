(function () {
    'use strict';

    var ui = window.BuyerUi;
    var state = {page: 1, pageSize: 9};
    var filterForm = document.getElementById('supply-filter-form');
    var auditFilter = document.getElementById('supply-audit-filter');
    var shelfFilter = document.getElementById('supply-shelf-filter');
    var loading = document.getElementById('supplies-loading');
    var empty = document.getElementById('supplies-empty');
    var list = document.getElementById('supply-list');
    var total = document.getElementById('supplies-total');
    var pagination = document.getElementById('supplies-pagination');

    function auditLabel(status) {
        return ui.auditStatusLabel(status);
    }

    function shelfLabel(status, auditStatus) {
        if (Number(status) === 1) {
            return '已上架';
        }
        if (Number(status) === 0) {
            return Number(auditStatus) === 1 ? '已下架' : '未上架';
        }
        return '未知上架状态';
    }

    function addInfoLine(container, label, value) {
        var line = document.createElement('p');
        line.appendChild(ui.element('strong', '', label));
        line.appendChild(document.createTextNode(ui.displayText(value)));
        container.appendChild(line);
    }

    function isPlainNonNegative(value) {
        return /^\d+(\.\d{1,2})?$/.test(value) && Number(value) <= 9999999999.99;
    }

    async function saveStock(button, supply, input) {
        if (button.disabled) {
            return;
        }
        ui.clearMessage();
        var raw = input.value.trim();
        if (!isPlainNonNegative(raw)) {
            ui.showMessage('库存必须是大于等于 0 且最多两位小数的数字。', 'error');
            input.focus();
            return;
        }
        ui.setButtonBusy(button, true, '保存中…');
        try {
            await ui.requestJson('/api/farmer/supplies/' + encodeURIComponent(supply.id) + '/stock', {
                method: 'PATCH',
                body: {stock: raw}
            });
            await loadSupplies(state.page);
            ui.showMessage('库存已更新。', 'success');
        } catch (error) {
            ui.showError(error, '库存修改失败，请稍后重试。');
            ui.setButtonBusy(button, false);
        }
    }

    async function toggleShelf(button, supply) {
        if (button.disabled) {
            return;
        }
        ui.clearMessage();
        var nextStatus = Number(supply.shelfStatus) === 1 ? 0 : 1;
        var actionName = nextStatus === 1 ? '上架' : '下架';
        if (!window.confirm('确认' + actionName + '供应“' + (supply.productName || ('#' + supply.id)) + '”吗？')) {
            return;
        }
        ui.setButtonBusy(button, true, '处理中…');
        try {
            await ui.requestJson('/api/farmer/supplies/' + encodeURIComponent(supply.id) + '/shelf-status', {
                method: 'PATCH',
                body: {shelfStatus: nextStatus}
            });
            await loadSupplies(state.page);
            ui.showMessage(actionName + '成功，供应状态已更新。', 'success');
        } catch (error) {
            ui.showError(error, '上下架操作失败，请稍后重试。');
            ui.setButtonBusy(button, false);
        }
    }

    async function deleteSupply(button, supply) {
        if (button.disabled) {
            return;
        }
        ui.clearMessage();
        var supplyName = supply.productName || ('#' + supply.id);
        if (!window.confirm('确认删除供应“' + supplyName + '”吗？删除后无法恢复。')) {
            return;
        }
        ui.setButtonBusy(button, true, '删除中…');
        try {
            await ui.requestJson('/api/farmer/supplies/' + encodeURIComponent(supply.id), {
                method: 'DELETE'
            });
            await loadSupplies(state.page);
            ui.showMessage('供应信息已删除。', 'success');
        } catch (error) {
            ui.showError(error, '删除失败，请稍后重试。');
            ui.setButtonBusy(button, false);
        }
    }

    function renderSupply(supply) {
        var card = ui.element('article', 'supply-card farmer-supply-card');
        card.appendChild(ui.supplyImage(supply.imageUrl, supply.productName));
        var body = ui.element('div', 'supply-card-body');
        body.appendChild(ui.element('h3', '', ui.displayText(supply.productName, '未命名供应')));

        var badges = ui.element('div', 'farmer-badge-row');
        badges.appendChild(ui.element('span', 'status-badge audit-status-' + Number(supply.auditStatus),
            auditLabel(supply.auditStatus)));
        badges.appendChild(ui.element('span', 'status-badge farmer-shelf-badge',
            shelfLabel(supply.shelfStatus, supply.auditStatus)));
        body.appendChild(badges);

        body.appendChild(ui.element('p', 'supply-price',
            ui.formatAmount(supply.price) + ' / ' + ui.displayText(supply.unit)));

        var meta = ui.element('div', 'farmer-supply-meta');
        addInfoLine(meta, '农产品分类：', supply.categoryName);
        addInfoLine(meta, '产地：', supply.origin);
        addInfoLine(meta, '审核备注：', supply.auditRemark || '无');
        body.appendChild(meta);
        if (supply.description) {
            body.appendChild(ui.element('p', 'supply-description', supply.description));
        }
        body.appendChild(ui.element('p', 'hint',
            Number(supply.auditStatus) === 1
                ? (Number(supply.shelfStatus) === 1
                    ? '已上架，可修改库存或下架；下架后才可删除无引用的供应。'
                    : '审核已通过，当前未上架，可按需修改库存、上架或删除无引用的供应。')
                : '当前未上架，审核通过后才能上架或下架。'));

        var stockForm = ui.element('div', 'farmer-stock-form');
        var stockLabel = ui.element('label', '', '当前库存');
        var stockInput = document.createElement('input');
        stockInput.id = 'stock-input-' + supply.id;
        stockLabel.htmlFor = stockInput.id;
        stockInput.type = 'number';
        stockInput.min = '0';
        stockInput.step = '0.01';
        stockInput.className = 'farmer-stock-input';
        stockInput.setAttribute('aria-label', '库存数量');
        stockInput.value = ui.displayText(supply.stock, '0');
        var unitText = ui.element('span', 'farmer-stock-unit', ui.displayText(supply.unit));
        var stockButton = ui.element('button', 'btn btn-secondary', '保存库存');
        stockButton.type = 'button';
        stockButton.addEventListener('click', function () {
            saveStock(stockButton, supply, stockInput);
        });
        stockForm.appendChild(stockLabel);
        stockForm.appendChild(stockInput);
        stockForm.appendChild(unitText);
        stockForm.appendChild(stockButton);
        body.appendChild(stockForm);

        var actions = ui.element('div', 'supply-actions farmer-supply-actions');
        var editLink = ui.element('a', 'btn btn-secondary', '修改供应');
        editLink.href = '/farmer/supplies/' + encodeURIComponent(supply.id) + '/edit';
        actions.appendChild(editLink);

        var deleteButton = ui.element('button', 'btn btn-secondary farmer-supply-delete', '删除供应');
        deleteButton.type = 'button';
        deleteButton.addEventListener('click', function () {
            deleteSupply(deleteButton, supply);
        });
        actions.appendChild(deleteButton);

        var shelfButton = ui.element('button', 'btn btn-primary',
            Number(supply.shelfStatus) === 1 ? '下架' : '上架');
        shelfButton.type = 'button';
        if (Number(supply.auditStatus) !== 1) {
            shelfButton.disabled = true;
            shelfButton.title = '审核通过后才能上架或下架';
        } else {
            shelfButton.addEventListener('click', function () {
                toggleShelf(shelfButton, supply);
            });
        }
        actions.appendChild(shelfButton);
        body.appendChild(actions);
        card.appendChild(body);
        return card;
    }

    function renderPage(data) {
        list.textContent = '';
        var records = Array.isArray(data.records) ? data.records : [];
        total.textContent = '共 ' + ui.displayText(data.total, '0') + ' 条';
        empty.hidden = records.length !== 0;
        records.forEach(function (supply) {
            list.appendChild(renderSupply(supply));
        });
        ui.renderPagination(pagination, Number(data.page) || state.page,
            Number(data.totalPages) || 0, loadSupplies);
    }

    async function loadSupplies(page) {
        state.page = page || 1;
        ui.clearMessage();
        loading.hidden = false;
        empty.hidden = true;
        list.textContent = '';
        pagination.textContent = '';
        var params = new URLSearchParams();
        if (auditFilter.value) {
            params.set('auditStatus', auditFilter.value);
        }
        if (shelfFilter.value) {
            params.set('shelfStatus', shelfFilter.value);
        }
        params.set('page', String(state.page));
        params.set('pageSize', String(state.pageSize));
        try {
            var body = await ui.requestJson('/api/farmer/supplies?' + params.toString());
            renderPage(body.data || {});
        } catch (error) {
            total.textContent = '共 0 条';
            empty.hidden = true;
            ui.showError(error, '供应信息加载失败，请稍后重试。');
        } finally {
            loading.hidden = true;
        }
    }

    filterForm.addEventListener('submit', function (event) {
        event.preventDefault();
        loadSupplies(1);
    });

    document.getElementById('supply-filter-reset').addEventListener('click', function () {
        auditFilter.value = '';
        shelfFilter.value = '';
        loadSupplies(1);
    });

    loadSupplies(1);
}());
