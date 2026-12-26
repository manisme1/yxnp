(function () {
    'use strict';

    var ui = window.BuyerUi;
    var content = document.getElementById('demand-detail-content');
    var loading = document.getElementById('demand-detail-loading');
    var empty = document.getElementById('demand-detail-empty');
    var contactButton = document.getElementById('demand-contact-button');
    var demandId = content ? Number(content.getAttribute('data-demand-id')) : 0;
    var currentDemand = null;
    var categoryNames = {};

    function setText(id, value) {
        var element = document.getElementById(id);
        if (element) {
            element.textContent = value;
        }
    }

    function categoryNameFor(categoryId) {
        return categoryNames[String(categoryId)] || ('分类 #' + ui.displayText(categoryId));
    }

    function renderDemand(demand) {
        setText('demand-detail-title', ui.displayText(demand.title));
        setText('demand-detail-category', categoryNameFor(demand.categoryId));
        setText('demand-detail-quantity', ui.displayText(demand.quantity));
        setText('demand-detail-expected-price', ui.formatAmount(demand.expectedPrice));
        setText('demand-detail-deadline', ui.formatDate(demand.deadline));
        setText('demand-detail-address', ui.displayText(demand.deliveryAddress, '未填写'));
        setText('demand-detail-description', ui.displayText(demand.description, '暂无说明'));
        setText('demand-detail-times',
            '发布时间：' + ui.formatDateTime(demand.createTime)
            + '　更新时间：' + ui.formatDateTime(demand.updateTime));
        content.hidden = false;
        loading.hidden = true;
        empty.hidden = true;
        contactButton.disabled = false;
    }

    function showUnavailable(error) {
        currentDemand = null;
        content.hidden = true;
        loading.hidden = true;
        empty.hidden = false;
        contactButton.disabled = true;
        if (error) {
            ui.showError(error, '采购需求不存在或已不可查看。');
        }
    }

    async function loadDemand() {
        if (!content || !Number.isInteger(demandId) || demandId <= 0) {
            showUnavailable(null);
            return;
        }
        loading.hidden = false;
        empty.hidden = true;
        content.hidden = true;
        try {
            var results = await Promise.all([
                ui.requestJson('/api/farmer/demands/' + encodeURIComponent(demandId)),
                ui.loadEnabledCategories().catch(function () {
                    return [];
                })
            ]);
            var body = results[0];
            var categories = Array.isArray(results[1]) ? results[1] : [];
            categoryNames = {};
            categories.forEach(function (category) {
                categoryNames[String(category.id)] = category.categoryName;
            });
            currentDemand = body.data || null;
            if (!currentDemand || !currentDemand.id) {
                showUnavailable(null);
                return;
            }
            renderDemand(currentDemand);
        } catch (error) {
            showUnavailable(error);
        }
    }

    async function contactBuyer() {
        if (!currentDemand || contactButton.disabled) {
            return;
        }
        var buyerId = Number(currentDemand.buyerId);
        if (!Number.isInteger(buyerId) || buyerId <= 0) {
            ui.showMessage('该采购需求暂未关联可联系的采购商。', 'error');
            return;
        }
        ui.clearMessage();
        ui.setButtonBusy(contactButton, true, '正在打开会话…');
        try {
            var body = await ui.requestJson('/api/chat/conversations/direct', {
                method: 'POST',
                body: {targetUserId: buyerId}
            });
            var conversation = body.data || {};
            var conversationId = Number(conversation.id);
            if (!Number.isInteger(conversationId) || conversationId <= 0) {
                throw new Error('会话获取结果异常，请稍后重试。');
            }
            window.location.assign('/farmer/messages?conversationId='
                + encodeURIComponent(conversationId));
        } catch (error) {
            ui.showError(error, '暂时无法发起咨询，请稍后重试。');
            ui.setButtonBusy(contactButton, false);
        }
    }

    contactButton.addEventListener('click', contactBuyer);
    loadDemand();
}());
