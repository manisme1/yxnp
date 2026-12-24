(function () {
    'use strict';

    var ui = window.AdminUi;
    var state = {
        categories: [],
        editingId: null,
        saving: false
    };
    var elements = {
        pageMessage: document.getElementById('page-message'),
        addButton: document.getElementById('category-add-button'),
        refreshButton: document.getElementById('category-refresh-button'),
        filterForm: document.getElementById('category-filter-form'),
        statusFilter: document.getElementById('category-status-filter'),
        keywordFilter: document.getElementById('category-keyword-filter'),
        resetFilter: document.getElementById('category-filter-reset'),
        summary: document.getElementById('category-list-summary'),
        tableBody: document.getElementById('category-table-body'),
        dialog: document.getElementById('category-dialog'),
        dialogTitle: document.getElementById('category-dialog-title'),
        dialogHint: document.getElementById('category-dialog-hint'),
        form: document.getElementById('category-form'),
        nameInput: document.getElementById('category-name'),
        sortInput: document.getElementById('category-sort-order'),
        descriptionInput: document.getElementById('category-description'),
        formError: document.getElementById('category-form-error'),
        cancelButton: document.getElementById('category-form-cancel'),
        submitButton: document.getElementById('category-form-submit')
    };

    function statusLabel(status) {
        return Number(status) === 1 ? '启用' : '停用';
    }

    function statusClass(status) {
        return Number(status) === 1 ? 'status-enabled' : 'status-disabled';
    }

    function filteredCategories() {
        var statusValue = elements.statusFilter.value;
        var keyword = elements.keywordFilter.value.trim().toLowerCase();
        return state.categories.filter(function (category) {
            if (statusValue !== '' && String(category.status) !== statusValue) {
                return false;
            }
            if (!keyword) {
                return true;
            }
            var haystack = (ui.text(category.categoryName, '') + ' '
                    + ui.text(category.description, '')).toLowerCase();
            return haystack.indexOf(keyword) !== -1;
        });
    }

    function emptyRow(message) {
        var row = document.createElement('tr');
        var cell = document.createElement('td');
        cell.colSpan = 6;
        cell.className = 'table-empty';
        cell.textContent = message;
        row.appendChild(cell);
        return row;
    }

    function render() {
        var rows = filteredCategories();
        elements.tableBody.textContent = '';
        if (rows.length === 0) {
            elements.tableBody.appendChild(emptyRow(
                    state.categories.length === 0 ? '暂无分类数据' : '没有符合条件的分类'));
        } else {
            rows.forEach(function (category) {
                var row = document.createElement('tr');
                ui.appendCell(row, ui.formatInteger(category.sortOrder));

                var nameCell = document.createElement('td');
                var name = document.createElement('span');
                name.className = 'cell-title';
                name.textContent = ui.text(category.categoryName, '未命名分类');
                nameCell.appendChild(name);
                var code = document.createElement('span');
                code.className = 'cell-note';
                code.textContent = '编号 #' + category.id;
                nameCell.appendChild(code);
                row.appendChild(nameCell);

                ui.appendCell(row, ui.text(category.description, '—'), 'cell-wrap');

                var statusCell = document.createElement('td');
                statusCell.appendChild(ui.createBadge(
                        statusLabel(category.status), statusClass(category.status)));
                row.appendChild(statusCell);
                ui.appendCell(row, ui.formatDateTime(category.createTime));

                var actionCell = document.createElement('td');
                var actions = document.createElement('div');
                actions.className = 'cell-actions';
                var editButton = document.createElement('button');
                editButton.type = 'button';
                editButton.className = 'btn btn-secondary btn-small';
                editButton.textContent = '编辑';
                editButton.addEventListener('click', function () {
                    openEditDialog(category);
                });
                var toggleButton = document.createElement('button');
                toggleButton.type = 'button';
                toggleButton.className = 'btn btn-small '
                        + (Number(category.status) === 1 ? 'btn-disable' : 'btn-enable');
                toggleButton.textContent = Number(category.status) === 1 ? '停用' : '启用';
                toggleButton.addEventListener('click', function () {
                    toggleStatus(category, toggleButton);
                });
                actions.appendChild(editButton);
                actions.appendChild(toggleButton);
                actionCell.appendChild(actions);
                row.appendChild(actionCell);
                elements.tableBody.appendChild(row);
            });
        }
        elements.summary.textContent = '显示 ' + rows.length + ' 条，共 '
                + state.categories.length + ' 条分类';
    }

    async function loadCategories(silent) {
        elements.refreshButton.disabled = true;
        try {
            var body = await ui.request('/api/admin/categories');
            state.categories = Array.isArray(body.data) ? body.data : [];
            render();
        } catch (error) {
            state.categories = [];
            render();
            if (!silent) {
                ui.showMessage(elements.pageMessage,
                        ui.errorText(error, '分类列表加载失败，请稍后重试。'), 'error');
            }
        } finally {
            elements.refreshButton.disabled = false;
        }
    }

    function resetFormError() {
        ui.showMessage(elements.formError, '', '');
    }

    function openCreateDialog() {
        state.editingId = null;
        elements.dialogTitle.textContent = '新增分类';
        elements.dialogHint.textContent = '新增分类保存后默认为启用状态。';
        elements.nameInput.value = '';
        elements.sortInput.value = '0';
        elements.descriptionInput.value = '';
        resetFormError();
        elements.dialog.showModal();
        elements.nameInput.focus();
    }

    function openEditDialog(category) {
        state.editingId = category.id;
        elements.dialogTitle.textContent = '编辑分类';
        elements.dialogHint.textContent = '修改不会改变分类启用状态；启停请使用列表中的按钮。';
        elements.nameInput.value = ui.text(category.categoryName, '');
        elements.sortInput.value = category.sortOrder === null || category.sortOrder === undefined
                ? '0' : String(category.sortOrder);
        elements.descriptionInput.value = ui.text(category.description, '');
        resetFormError();
        elements.dialog.showModal();
        elements.nameInput.focus();
    }

    function validationError(message) {
        ui.showMessage(elements.formError, message, 'error');
    }

    async function submitCategory(event) {
        event.preventDefault();
        resetFormError();
        var categoryName = elements.nameInput.value.trim();
        var description = elements.descriptionInput.value.trim();
        var sortOrderText = elements.sortInput.value.trim();
        if (!categoryName) {
            validationError('分类名称不能为空。');
            elements.nameInput.focus();
            return;
        }
        if (categoryName.length > 50) {
            validationError('分类名称不能超过 50 个字符。');
            elements.nameInput.focus();
            return;
        }
        if (description.length > 255) {
            validationError('分类说明不能超过 255 个字符。');
            elements.descriptionInput.focus();
            return;
        }
        if (!/^\d+$/.test(sortOrderText)
                || Number(sortOrderText) > 2147483647) {
            validationError('排序值必须为非负整数。');
            elements.sortInput.focus();
            return;
        }
        if (state.saving) {
            return;
        }
        var payload = {
            categoryName: categoryName,
            description: description || null,
            sortOrder: Number(sortOrderText)
        };
        var editingId = state.editingId;
        var successText = editingId === null ? '分类新增成功。' : '分类修改成功。';
        state.saving = true;
        ui.setButtonBusy(elements.submitButton, true, '保存中…');
        try {
            if (editingId === null) {
                await ui.request('/api/admin/categories', {method: 'POST', body: payload});
            } else {
                await ui.request('/api/admin/categories/' + encodeURIComponent(editingId),
                        {method: 'PUT', body: payload});
            }
            elements.dialog.close();
            await loadCategories(true);
            ui.showMessage(elements.pageMessage, successText, 'success');
        } catch (error) {
            validationError(ui.errorText(error, '分类保存失败，请稍后重试。'));
        } finally {
            state.saving = false;
            ui.setButtonBusy(elements.submitButton, false);
        }
    }

    async function toggleStatus(category, button) {
        if (state.saving) {
            return;
        }
        var nextStatus = Number(category.status) === 1 ? 0 : 1;
        var action = nextStatus === 1 ? '启用' : '停用';
        var confirmText = nextStatus === 0
                ? '确认停用“' + category.categoryName + '”吗？停用后，新发布的供应和采购需求将不能选择该分类。'
                : '确认启用“' + category.categoryName + '”吗？';
        if (!window.confirm(confirmText)) {
            return;
        }
        state.saving = true;
        ui.setButtonBusy(button, true, '处理中…');
        try {
            await ui.request('/api/admin/categories/' + encodeURIComponent(category.id)
                    + '/status', {method: 'PATCH', body: {status: nextStatus}});
            await loadCategories(true);
            ui.showMessage(elements.pageMessage,
                    '分类“' + category.categoryName + '”已' + action + '。', 'success');
        } catch (error) {
            ui.showMessage(elements.pageMessage,
                    ui.errorText(error, '分类状态更新失败，请稍后重试。'), 'error');
        } finally {
            state.saving = false;
            if (document.body.contains(button)) {
                ui.setButtonBusy(button, false);
            }
        }
    }

    elements.addButton.addEventListener('click', openCreateDialog);
    elements.cancelButton.addEventListener('click', function () {
        elements.dialog.close();
    });
    elements.form.addEventListener('submit', submitCategory);
    elements.filterForm.addEventListener('submit', function (event) {
        event.preventDefault();
        ui.showMessage(elements.pageMessage, '', '');
        render();
    });
    elements.resetFilter.addEventListener('click', function () {
        elements.statusFilter.value = '';
        elements.keywordFilter.value = '';
        ui.showMessage(elements.pageMessage, '', '');
        render();
    });
    elements.refreshButton.addEventListener('click', async function () {
        ui.showMessage(elements.pageMessage, '', '');
        await loadCategories(false);
    });
    elements.dialog.addEventListener('click', function (event) {
        if (event.target === elements.dialog) {
            elements.dialog.close();
        }
    });

    loadCategories(false);
}());
