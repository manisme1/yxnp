(function () {
    'use strict';

    var ui = window.BuyerUi;
    var state = {page: 1, pageSize: 10};
    var filterForm = document.getElementById('demand-filter-form');
    var keywordInput = document.getElementById('demand-keyword');
    var categorySelect = document.getElementById('demand-category-filter');
    var regionInput = document.getElementById('demand-region');
    var resetButton = document.getElementById('demand-filter-reset');
    var loading = document.getElementById('demands-loading');
    var empty = document.getElementById('demands-empty');
    var list = document.getElementById('demand-list');
    var total = document.getElementById('demands-total');
    var pagination = document.getElementById('demands-pagination');
    var categoryNames = {};

    function categoryNameFor(categoryId) {
        return categoryNames[String(categoryId)] || ('分类 #' + ui.displayText(categoryId));
    }

    function detailUrl(demandId) {
        return '/farmer/demands/' + encodeURIComponent(demandId);
    }

    function renderDemand(demand) {
        var card = ui.element('article', 'demand-card farmer-demand-card');
        var head = ui.element('div', 'demand-card-head');
        head.appendChild(ui.element('h3', '', ui.displayText(demand.title)));
        card.appendChild(head);

        var meta = ui.element('div', 'demand-meta');
        var fields = [
            ['农产品分类', categoryNameFor(demand.categoryId)],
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
        card.appendChild(ui.element('p', 'demand-note',
            '发布时间：' + ui.formatDateTime(demand.createTime)));

        var actions = ui.element('div', 'demand-card-actions');
        var detailLink = ui.element('a', 'btn btn-secondary', '查看详情');
        detailLink.setAttribute('href', detailUrl(demand.id));
        actions.appendChild(detailLink);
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

    function appendFilter(params, name, value) {
        var normalized = value.trim();
        if (normalized) {
            params.set(name, normalized);
        }
    }

    async function loadDemands(page) {
        state.page = page || 1;
        ui.clearMessage();
        loading.hidden = false;
        empty.hidden = true;
        list.textContent = '';
        pagination.textContent = '';
        var params = new URLSearchParams();
        appendFilter(params, 'keyword', keywordInput.value);
        appendFilter(params, 'region', regionInput.value);
        if (categorySelect.value) {
            params.set('categoryId', categorySelect.value);
        }
        params.set('page', String(state.page));
        params.set('pageSize', String(state.pageSize));
        try {
            var body = await ui.requestJson('/api/farmer/demands?' + params.toString());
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
            ui.populateCategorySelect(categorySelect, categories, '全部类别');
            return null;
        } catch (error) {
            return error;
        }
    }

    filterForm.addEventListener('submit', function (event) {
        event.preventDefault();
        loadDemands(1);
    });

    resetButton.addEventListener('click', function () {
        filterForm.reset();
        ui.clearMessage();
        loadDemands(1);
    });

    loadCategories().then(function (categoryError) {
        return loadDemands(1).then(function (loaded) {
            if (categoryError && loaded) {
                ui.showError(categoryError, '分类选项加载失败，暂时无法按分类筛选。');
            }
        });
    });
}());
