(function () {
    'use strict';

    var ui = window.BuyerUi;
    var state = {page: 1, pageSize: 10, editingId: null};
    var form = document.getElementById('demand-form');
    var formTitle = document.getElementById('demand-form-title');
    var categorySelect = document.getElementById('demand-category');
    var titleInput = document.getElementById('demand-title');
    var descriptionInput = document.getElementById('demand-description');
    var quantityInput = document.getElementById('demand-quantity');
    var priceInput = document.getElementById('demand-expected-price');
    var addressInput = document.getElementById('demand-delivery-address');
    var deadlineInput = document.getElementById('demand-deadline');
    var submitButton = document.getElementById('demand-submit');
    var cancelEditButton = document.getElementById('demand-cancel-edit');
    var filterForm = document.getElementById('demand-filter-form');
    var statusFilter = document.getElementById('demand-status-filter');
    var loading = document.getElementById('demands-loading');
    var empty = document.getElementById('demands-empty');
    var list = document.getElementById('demand-list');
    var total = document.getElementById('demands-total');
    var pagination = document.getElementById('demands-pagination');
    var categoryNames = {};

    function categoryNameFor(categoryId, fallback) {
        return categoryNames[String(categoryId)] || fallback || ('分类 #' + categoryId);
    }

    function resetForm() {
        form.reset();
        state.editingId = null;
        formTitle.textContent = '发布采购需求';
        submitButton.textContent = '发布需求';
        cancelEditButton.hidden = true;
    }

    function renderDemand(demand) {
        var card = ui.element('article', 'demand-card');
        var head = ui.element('div', 'demand-card-head');
        head.appendChild(ui.element('h3', '', ui.displayText(demand.title)));
        head.appendChild(ui.element('span', 'status-badge audit-status-' + demand.auditStatus,
            ui.auditStatusLabel(demand.auditStatus)));
        card.appendChild(head);

        var meta = ui.element('div', 'demand-meta');
        var fields = [
            ['农产品分类', categoryNameFor(demand.categoryId, demand.categoryName)],
            ['采购数量', ui.displayText(demand.quantity)],
            ['期望单价', ui.formatAmount(demand.expectedPrice)],
            ['期望交付日期', ui.formatDate(demand.deadline)],
            ['交付地址', ui.displayText(demand.deliveryAddress)]
        ];
        fields.forEach(function (field) {
            var line = document.createElement('p');
            line.appendChild(ui.element('strong', '', field[0]));
            line.appendChild(document.createTextNode(field[1]));
            meta.appendChild(line);
        });
        card.appendChild(meta);

        if (demand.description) {
            card.appendChild(ui.element('p', 'demand-description', demand.description));
        }
        if (demand.auditRemark) {
            card.appendChild(ui.element('p', 'demand-note', '审核备注：' + demand.auditRemark));
        }
        card.appendChild(ui.element('p', 'demand-note',
            '发布：' + ui.formatDateTime(demand.createTime)
            + '　更新：' + ui.formatDateTime(demand.updateTime)));

        var actions = ui.element('div', 'demand-card-actions');
        if (Number(demand.auditStatus) === 0) {
            var editButton = ui.element('button', 'btn btn-secondary', '修改');
            editButton.type = 'button';
            editButton.addEventListener('click', function () {
                beginEdit(demand);
            });
            actions.appendChild(editButton);
        }
        var deleteButton = ui.element('button', 'btn btn-secondary', '删除');
        deleteButton.type = 'button';
        deleteButton.addEventListener('click', function () {
            deleteDemand(demand, deleteButton);
        });
        actions.appendChild(deleteButton);
        card.appendChild(actions);
        return card;
    }

    function renderPage(data) {
        list.textContent = '';
        var records = Array.isArray(data.records) ? data.records : [];
        total.textContent = '共 ' + ui.displayText(data.total, '0') + ' 条';
        empty.hidden = records.length !== 0;
        records.forEach(function (demand) {
            list.appendChild(renderDemand(demand));
        });
        ui.renderPagination(pagination, Number(data.page) || state.page,
            Number(data.totalPages) || 0, loadDemands);
    }

    async function loadDemands(page) {
        state.page = page || 1;
        ui.clearMessage();
        loading.hidden = false;
        empty.hidden = true;
        list.textContent = '';
        pagination.textContent = '';
        var params = new URLSearchParams();
        if (statusFilter.value) {
            params.set('auditStatus', statusFilter.value);
        }
        params.set('page', String(state.page));
        params.set('pageSize', String(state.pageSize));
        try {
            var body = await ui.requestJson('/api/buyer/demands?' + params.toString());
            var data = body.data || {};
            if ((!data.records || data.records.length === 0) && Number(data.page) > 1) {
                return loadDemands(Number(data.page) - 1);
            }
            renderPage(data);
            return true;
        } catch (error) {
            total.textContent = '共 0 条';
            empty.hidden = true;
            ui.showError(error, '采购需求加载失败，请稍后重试。');
            return false;
        } finally {
            loading.hidden = true;
        }
    }

    async function loadCategories() {
        try {
            var categories = await ui.loadEnabledCategories();
            categoryNames = {};
            categories.forEach(function (category) {
                categoryNames[String(category.id)] = category.categoryName;
            });
            ui.populateCategorySelect(categorySelect, categories, '请选择分类');
            return null;
        } catch (error) {
            return error;
        }
    }

    function beginEdit(demand) {
        ui.clearMessage();
        state.editingId = demand.id;
        formTitle.textContent = '修改采购需求';
        submitButton.textContent = '保存修改';
        cancelEditButton.hidden = false;
        var categoryValue = String(demand.categoryId);
        var found = Array.prototype.some.call(categorySelect.options, function (option) {
            return option.value === categoryValue;
        });
        if (!found && demand.categoryId) {
            var unavailableOption = document.createElement('option');
            unavailableOption.value = categoryValue;
            unavailableOption.textContent = categoryNameFor(demand.categoryId, demand.categoryName)
                + '（已停用，请改选其他分类）';
            categorySelect.appendChild(unavailableOption);
        }
        categorySelect.value = categoryValue;
        titleInput.value = demand.title || '';
        descriptionInput.value = demand.description || '';
        quantityInput.value = demand.quantity === null || demand.quantity === undefined ? '' : String(demand.quantity);
        priceInput.value = demand.expectedPrice === null || demand.expectedPrice === undefined
            ? '' : String(demand.expectedPrice);
        addressInput.value = demand.deliveryAddress || '';
        deadlineInput.value = demand.deadline ? String(demand.deadline).substring(0, 10) : '';
        titleInput.focus();
    }

    async function deleteDemand(demand, button) {
        if (button.disabled) {
            return;
        }
        if (!window.confirm('确认删除采购需求“' + (demand.title || '') + '”吗？删除后无法恢复。')) {
            return;
        }
        ui.clearMessage();
        ui.setButtonBusy(button, true, '删除中…');
        try {
            await ui.requestJson('/api/buyer/demands/' + encodeURIComponent(demand.id), {method: 'DELETE'});
            if (state.editingId === demand.id) {
                resetForm();
            }
            await loadDemands(state.page);
            ui.showMessage('采购需求已删除。', 'success');
        } catch (error) {
            ui.showError(error, '删除失败，请稍后重试。');
            ui.setButtonBusy(button, false);
        }
    }

    form.addEventListener('submit', async function (event) {
        event.preventDefault();
        ui.clearMessage();
        if (submitButton.disabled) {
            return;
        }
        var categoryId = Number(categorySelect.value);
        var title = titleInput.value.trim();
        var quantity = Number(quantityInput.value);
        var expectedPrice = Number(priceInput.value);
        if (!Number.isInteger(categoryId) || categoryId <= 0) {
            ui.showMessage('请选择农产品分类。', 'error');
            return;
        }
        if (!title) {
            ui.showMessage('请填写需求标题。', 'error');
            return;
        }
        if (!isFinite(quantity) || quantity <= 0 || !isFinite(expectedPrice) || expectedPrice <= 0) {
            ui.showMessage('采购数量和期望单价必须大于 0。', 'error');
            return;
        }
        var payload = {
            categoryId: categoryId,
            title: title,
            description: descriptionInput.value.trim() || null,
            quantity: quantity,
            expectedPrice: expectedPrice,
            deliveryAddress: addressInput.value.trim() || null,
            deadline: deadlineInput.value || null
        };
        var editing = state.editingId !== null;
        ui.setButtonBusy(submitButton, true, editing ? '保存中…' : '发布中…');
        try {
            if (editing) {
                await ui.requestJson('/api/buyer/demands/' + encodeURIComponent(state.editingId), {
                    method: 'PUT', body: payload
                });
            } else {
                await ui.requestJson('/api/buyer/demands', {method: 'POST', body: payload});
            }
            resetForm();
            await loadDemands(editing ? state.page : 1);
            ui.showMessage(editing ? '采购需求已保存。' : '采购需求发布成功。', 'success');
        } catch (error) {
            ui.showError(error, editing ? '保存采购需求失败，请稍后重试。' : '发布采购需求失败，请稍后重试。');
            ui.setButtonBusy(submitButton, false);
        }
    });

    cancelEditButton.addEventListener('click', function () {
        resetForm();
        ui.clearMessage();
    });

    filterForm.addEventListener('submit', function (event) {
        event.preventDefault();
        loadDemands(1);
    });

    loadCategories().then(function (categoryError) {
        return loadDemands(1).then(function (loaded) {
            if (loaded && typeof ui.markBuyerDemandApprovedRead === 'function') {
                ui.markBuyerDemandApprovedRead();
            }
            if (categoryError && loaded) {
                ui.showError(categoryError, '分类选项加载失败，暂时无法发布需求。');
            }
        });
    });
}());
