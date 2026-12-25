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
    var imageFileInput = document.getElementById('supply-image-file');
    var imageUrlInput = document.getElementById('supply-image-url');
    var imagePreview = document.getElementById('supply-image-preview');
    var imagePlaceholder = document.getElementById('supply-image-placeholder');
    var imagePreviewNote = document.getElementById('supply-image-preview-note');
    var imageClearButton = document.getElementById('supply-image-clear');
    var descriptionInput = document.getElementById('supply-description');
    var editStockHint = document.getElementById('supply-edit-stock-hint');
    var submitButton = document.getElementById('supply-submit');
    var supplyIdValue = document.body.getAttribute('data-supply-id') || '';
    var supplyId = /^\d+$/.test(supplyIdValue) ? Number(supplyIdValue) : null;
    var isEdit = supplyId !== null;
    var busy = false;
    var originalImageUrl = '';
    var selectedFile = null;
    var localPreviewUrl = null;

    var IMAGE_UPLOAD_URL = '/api/farmer/supplies/image';
    var MAX_IMAGE_SIZE = 2 * 1024 * 1024;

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

    function formatFileSize(size) {
        if (size >= 1024 * 1024) {
            return (size / (1024 * 1024)).toFixed(2) + ' MB';
        }
        return Math.max(1, Math.round(size / 1024)) + ' KB';
    }

    function revokeLocalPreview() {
        if (localPreviewUrl) {
            URL.revokeObjectURL(localPreviewUrl);
            localPreviewUrl = null;
        }
    }

    function showImagePlaceholder(message, note) {
        imagePreview.hidden = true;
        imagePreview.removeAttribute('src');
        imagePlaceholder.textContent = message;
        imagePlaceholder.hidden = false;
        imagePreviewNote.textContent = note || message;
    }

    function renderPreview(url, note, errorPlaceholder) {
        imagePreview.onload = null;
        imagePreview.onerror = null;
        if (!url) {
            showImagePlaceholder('暂无图片', note || '尚未选择图片');
            return;
        }
        imagePreview.onload = function () {
            imagePreview.hidden = false;
            imagePlaceholder.hidden = true;
        };
        imagePreview.onerror = function () {
            showImagePlaceholder(errorPlaceholder || '图片加载失败', note);
        };
        imagePreview.alt = valueOf(productNameInput) ? valueOf(productNameInput) + ' 商品图片' : '商品图片预览';
        imagePreview.hidden = false;
        imagePlaceholder.hidden = true;
        imagePreviewNote.textContent = note || '';
        imagePreview.src = url;
    }

    function showOriginalPreview() {
        revokeLocalPreview();
        if (originalImageUrl) {
            renderPreview(originalImageUrl, '当前图片', '图片加载失败');
        } else {
            showImagePlaceholder('暂无图片', '尚未选择图片');
        }
    }

    function showSelectedPreview(file) {
        revokeLocalPreview();
        localPreviewUrl = URL.createObjectURL(file);
        renderPreview(localPreviewUrl, '已选择新图片：' + file.name + '（' + formatFileSize(file.size) + '）', '图片预览失败');
    }

    function fileExtension(filename) {
        var dot = filename ? filename.lastIndexOf('.') : -1;
        return dot >= 0 ? filename.substring(dot + 1).toLowerCase() : '';
    }

    function validateSelectedFile(file) {
        if (!file) {
            return '请选择要上传的图片。';
        }
        if (file.size === 0) {
            return '请选择非空的图片文件。';
        }
        if (file.size > MAX_IMAGE_SIZE) {
            return '图片大小不能超过 2MB。';
        }
        var extension = fileExtension(file.name);
        if (extension !== 'jpg' && extension !== 'jpeg' && extension !== 'png') {
            return '仅支持 JPG、JPEG、PNG 格式的图片。';
        }
        return '';
    }

    function resetFileSelection() {
        selectedFile = null;
        imageFileInput.value = '';
        imageClearButton.hidden = true;
        showOriginalPreview();
    }

    imageFileInput.addEventListener('change', function () {
        ui.clearMessage();
        var files = imageFileInput.files;
        var file = files && files.length > 0 ? files[0] : null;
        var message = validateSelectedFile(file);
        if (message) {
            resetFileSelection();
            imagePreviewNote.textContent = message;
            ui.showMessage(message, 'error');
            return;
        }
        selectedFile = file;
        imageClearButton.hidden = false;
        showSelectedPreview(file);
    });

    imageClearButton.addEventListener('click', function () {
        ui.clearMessage();
        resetFileSelection();
    });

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
        originalImageUrl = valueOf(imageUrlInput);
        descriptionInput.value = supply.description || '';
        selectCurrentCategory(supply);
        showOriginalPreview();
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

    async function uploadSelectedImage(file) {
        var formData = new FormData();
        formData.append('file', file);
        var body = await ui.requestJson(IMAGE_UPLOAD_URL, {
            method: 'POST',
            body: formData
        });
        var uploadedUrl = body && body.data ? body.data.imageUrl : null;
        if (typeof uploadedUrl !== 'string' || uploadedUrl.indexOf('/uploads/supply/') !== 0) {
            throw new Error('图片上传返回格式不正确，请重试。');
        }
        return uploadedUrl;
    }

    async function cleanupUploadedImage(uploadedUrl) {
        if (!uploadedUrl) {
            return;
        }
        try {
            await ui.requestJson(IMAGE_UPLOAD_URL + '?imageUrl=' + encodeURIComponent(uploadedUrl), {
                method: 'DELETE'
            });
        } catch (ignored) {
            // 清理失败不覆盖本次保存失败的主要原因；遗留的随机文件名图片不会影响业务数据。
        }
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
        var uploadedUrl = null;
        var previousImageUrl = valueOf(imageUrlInput);
        try {
            if (selectedFile) {
                ui.setButtonBusy(submitButton, true, '图片上传中…');
                uploadedUrl = await uploadSelectedImage(selectedFile);
                imageUrlInput.value = uploadedUrl;
            }
            ui.setButtonBusy(submitButton, true, isEdit ? '保存中…' : '提交中…');
            var url = isEdit
                ? '/api/farmer/supplies/' + encodeURIComponent(supplyId)
                : '/api/farmer/supplies';
            try {
                await ui.requestJson(url, {
                    method: isEdit ? 'PUT' : 'POST',
                    body: payloadFromForm()
                });
            } catch (saveError) {
                if (uploadedUrl) {
                    await cleanupUploadedImage(uploadedUrl);
                    imageUrlInput.value = previousImageUrl;
                }
                throw saveError;
            }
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
