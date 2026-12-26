(function () {
    'use strict';

    var ui = window.BuyerUi;
    var state = {page: 1, pageSize: 9};
    var form = document.getElementById('supply-filter-form');
    var keywordInput = document.getElementById('supply-keyword');
    var categorySelect = document.getElementById('supply-category');
    var sortSelect = document.getElementById('supply-sort');
    var submitButton = document.getElementById('supply-filter-submit');
    var resetButton = document.getElementById('supply-filter-reset');
    var loading = document.getElementById('supply-loading');
    var empty = document.getElementById('supply-empty');
    var list = document.getElementById('supply-list');
    var total = document.getElementById('supply-total');
    var pagination = document.getElementById('supply-pagination');

    function renderSupply(supply) {
        var card = ui.element('article', 'supply-card');
        card.appendChild(ui.supplyImage(supply.imageUrl, supply.productName));

        var body = ui.element('div', 'supply-card-body');
        body.appendChild(ui.element('h3', '', supply.productName || '未命名农产品'));
        body.appendChild(ui.element('p', 'supply-meta',
            '分类：' + ui.displayText(supply.categoryName)));
        body.appendChild(ui.element('p', 'supply-price',
            ui.formatAmount(supply.price) + ' / ' + ui.displayText(supply.unit)));
        body.appendChild(ui.element('p', 'supply-stock',
            '库存：' + ui.displayText(supply.stock) + ' ' + ui.displayText(supply.unit, '')));
        body.appendChild(ui.element('p', 'supply-farmer',
            '农户：' + ui.displayText(supply.farmerRealName || supply.farmerUsername)));
        if (supply.origin) {
            body.appendChild(ui.element('p', 'supply-meta', '产地：' + supply.origin));
        }
        if (supply.description) {
            body.appendChild(ui.element('p', 'supply-description', supply.description));
        }

        var actions = ui.element('div', 'supply-actions');
        var detailLink = ui.element('a', 'btn btn-secondary', '查看详情');
        detailLink.href = '/buyer/supplies/' + encodeURIComponent(supply.id);
        actions.appendChild(detailLink);

        var cartButton = ui.element('button', 'btn btn-primary', '加入购物车');
        cartButton.type = 'button';
        var stockNumber = Number(supply.stock);
        if (isFinite(stockNumber) && stockNumber <= 0) {
            cartButton.disabled = true;
            cartButton.textContent = '暂时缺货';
        }
        cartButton.addEventListener('click', async function () {
            if (cartButton.disabled) {
                return;
            }
            ui.clearMessage();
            ui.setButtonBusy(cartButton, true, '加入中…');
            try {
                var body = await ui.requestJson('/api/buyer/cart/items', {
                    method: 'POST',
                    body: {supplyInfoId: supply.id, quantity: 1}
                });
                ui.applyCartBadgeFromCart(body.data);
                ui.showMessage('“' + supply.productName + '”已加入购物车。', 'success');
            } catch (error) {
                ui.showError(error, '加入购物车失败，请稍后重试。');
            } finally {
                ui.setButtonBusy(cartButton, false);
            }
        });
        actions.appendChild(cartButton);

        var messageLink = ui.element('a', 'btn btn-secondary', '咨询农户');
        messageLink.href = '/buyer/messages?supplyId=' + encodeURIComponent(supply.id);
        actions.appendChild(messageLink);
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
        if (keywordInput.value.trim()) {
            params.set('keyword', keywordInput.value.trim());
        }
        if (categorySelect.value) {
            params.set('categoryId', categorySelect.value);
        }
        if (sortSelect.value) {
            params.set('sortPrice', sortSelect.value);
        }
        params.set('page', String(state.page));
        params.set('pageSize', String(state.pageSize));
        try {
            var body = await ui.requestJson('/api/buyer/supplies?' + params.toString());
            renderPage(body.data || {});
            return true;
        } catch (error) {
            total.textContent = '共 0 条';
            empty.hidden = true;
            ui.showError(error, '供应信息加载失败，请稍后重试。');
            return false;
        } finally {
            loading.hidden = true;
        }
    }

    async function loadCategories() {
        try {
            ui.populateCategorySelect(categorySelect, await ui.loadEnabledCategories(), '全部分类');
            return null;
        } catch (error) {
            return error;
        }
    }

    form.addEventListener('submit', function (event) {
        event.preventDefault();
        if (submitButton.disabled) {
            return;
        }
        loadSupplies(1);
    });

    resetButton.addEventListener('click', function () {
        keywordInput.value = '';
        categorySelect.value = '';
        sortSelect.value = '';
        loadSupplies(1);
    });

    loadCategories().then(function (categoryError) {
        return loadSupplies(1).then(function (loaded) {
            if (categoryError && loaded) {
                ui.showError(categoryError, '分类选项加载失败，仍可按关键词查找供应。');
            }
        });
    });
}());
