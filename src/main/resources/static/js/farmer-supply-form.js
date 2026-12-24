(function () {
    'use strict';

    var ui = window.BuyerUi;
    var form = document.getElementById('supply-form');
    var loading = document.getElementById('supply-form-loading');
    var title = document.getElementById('supply-form-title');
    var subtitle = document.getElementById('supply-form-subtitle');
    var categorySelect = document.getElementById('supply-category');
    var productNameInput = document.getElementById('supply-product-name');
    var priceInput = document.getElementById('supply-price');
    var stockField = document.getElementById('supply-stock-field');
    var stockInput = document.getElementById('supply-stock');
    var unitInput = document.getElementById('supply-unit');
    var originInput = document.getElementById('supply-origin');
    var imageUrlInput = document.getElementById('supply-image-url');
    var descriptionInput = document.getElementById('supply-description');
    var editStockHint = document.getElementById('supply-edit-stock-hint');
    var submitButton = document.getElementById('supply-submit');
    var supplyIdValue = document.body.getAttribute('data-supply-id') || '';
    var supplyId = /^\d+$/.test(supplyIdValue) ? Number(supplyIdValue) : null;
    var isEdit = supplyId !== null;
    var busy = false;

    function valueOf(input) {
        return input.value === null || input.value === undefined ? '' : String(input.value).trim();
    }

    function validateNumericFields() {
        var priceRaw = valueOf(priceInput);
        if (!/^\d+(\.\d{1,2})?$/.test(priceRaw) || Number(priceRaw) <= 0 || Number(priceRaw) > 9999999999.99) {
            ui.showMessage('价格必须是大于 0 且最多两位小数的数字。', 'error');
            priceInput.focus();
            return false;
        }
        if (!isEdit) {
            var stockRaw = valueOf(stockInput);
            if (!/^\d+(\.\d{1,2})?$/.test(stockRaw) || Number(stockRaw) > 9999999999.99) {
                ui.showMessage('库存必须是大于等于 0 且最多两位小数的数字。', 'error');
                stockInput.focus();
                return false;
            }
        }
        return true;
    }

    function selectCurrentCategory(supply) {
        var value = supply.categoryId === null || supply.categoryId === undefined ? '' : String(supply.categoryId);
        if (!value) {
            return;
        }
        var exists = Array.prototype.some.call(categorySelect.options, function (option) {
            return option.value === value;
        });
        if (!exists) {
            var option = document.createElement('option');
            option.value = value;
            option.textContent = ui.displayText(supply.categoryName, '当前分类') + '（当前不可用）';
            categorySelect.appendChild(option);
        }
        categorySelect.value = value;
    }

    function fillForm(supply) {
        productNameInput.value = supply.productName || '';
        priceInput.value = supply.price === null || supply.price === undefined ? '' : String(supply.price);
        unitInput.value = supply.unit || '';
        originInput.value = supply.origin || '';
        imageUrlInput.value = supply.imageUrl || '';
        descriptionInput.value = supply.description || '';
        selectCurrentCategory(supply);
    }

    function payloadFromForm() {
        var payload = {
            categoryId: Number(categorySelect.value),
            productName: valueOf(productNameInput),
            description: valueOf(descriptionInput) || null,
            price: valueOf(priceInput),
            unit: valueOf(unitInput),
            origin: valueOf(originInput) || null,
            imageUrl: valueOf(imageUrlInput) || null
        };
        if (!isEdit) {
            payload.stock = valueOf(stockInput);
        }
        return payload;
    }

    async function initialize() {
        submitButton.disabled = true;
        loading.hidden = false;
        if (isEdit) {
            title.textContent = '修改供应信息';
            subtitle.textContent = '修改后供应信息会重新进入待审核状态，审核通过前不能上架。';
            submitButton.textContent = '保存修改';
            stockField.hidden = true;
            stockInput.disabled = true;
            stockInput.required = false;
            editStockHint.hidden = false;
        }
        try {
            var categories = await ui.loadEnabledCategories();
            ui.populateCategorySelect(categorySelect, categories, '请选择分类');
            if (isEdit) {
                var body = await ui.requestJson('/api/farmer/supplies/' + encodeURIComponent(supplyId));
                fillForm(body.data || {});
            }
            submitButton.disabled = false;
        } catch (error) {
            ui.showError(error, '供应信息加载失败，请稍后重试。');
        } finally {
            loading.hidden = true;
        }
    }

    form.addEventListener('submit', async function (event) {
        event.preventDefault();
        if (busy) {
            return;
        }
        ui.clearMessage();
        if (!form.checkValidity()) {
            form.reportValidity();
            return;
        }
        if (!validateNumericFields()) {
            return;
        }
        busy = true;
        ui.setButtonBusy(submitButton, true, isEdit ? '保存中…' : '提交中…');
        try {
            var url = isEdit
                ? '/api/farmer/supplies/' + encodeURIComponent(supplyId)
                : '/api/farmer/supplies';
            await ui.requestJson(url, {
                method: isEdit ? 'PUT' : 'POST',
                body: payloadFromForm()
            });
            ui.showMessage(isEdit ? '供应信息已修改，等待管理员重新审核。' : '供应信息已提交，等待管理员审核。', 'success');
            setTimeout(function () {
                window.location.assign('/farmer/supplies');
            }, 900);
        } catch (error) {
            busy = false;
            ui.setButtonBusy(submitButton, false);
            ui.showError(error, isEdit ? '供应信息修改失败，请稍后重试。' : '供应信息发布失败，请稍后重试。');
        }
    });

    initialize();
}());
