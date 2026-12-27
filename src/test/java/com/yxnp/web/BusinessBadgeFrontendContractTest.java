package com.yxnp.web;

import org.junit.jupiter.api.Test;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 不启动浏览器，检查三端业务徽标的模板、数量口径和刷新契约。
 */
class BusinessBadgeFrontendContractTest {

    private static final String COMMON_JS = compact(resource("/static/js/common.js"));
    private static final String BUYER_COMMON_JS = compact(resource("/static/js/buyer-common.js"));
    private static final String ADMIN_COMMON_JS =
            compact(resource("/static/js/admin-business-common.js"));
    private static final String BUYER_CART_JS = compact(resource("/static/js/buyer-cart.js"));
    private static final String BUYER_SUPPLIES_JS = compact(resource("/static/js/buyer-supplies.js"));
    private static final String BUYER_SUPPLY_DETAIL_JS =
            compact(resource("/static/js/buyer-supply-detail.js"));
    private static final String BUYER_ORDERS_JS = compact(resource("/static/js/buyer-orders.js"));
    private static final String BUYER_ORDER_DETAIL_JS =
            compact(resource("/static/js/buyer-order-detail.js"));
    private static final String FARMER_ORDERS_JS = compact(resource("/static/js/farmer-orders.js"));
    private static final String FARMER_ORDER_DETAIL_JS =
            compact(resource("/static/js/farmer-order-detail.js"));
    private static final String BUYER_DEMANDS_JS =
            compact(resource("/static/js/buyer-demands.js"));
    private static final String ADMIN_SUPPLIES_JS =
            compact(resource("/static/js/admin-supplies.js"));
    private static final String ADMIN_DEMANDS_JS =
            compact(resource("/static/js/admin-demands.js"));
    private static final String CHAT_JS = compact(resource("/static/js/chat.js"));
    private static final String FARMER_LAYOUT =
            compact(resource("/templates/fragments/farmer-layout.html"));
    private static final String BUYER_LAYOUT =
            compact(resource("/templates/fragments/buyer-layout.html"));
    private static final String ADMIN_LAYOUT =
            compact(resource("/templates/fragments/admin-layout.html"));

    @Test
    void sidebarsRenderOnlyTheKeptBusinessBadgesSeparateFromChatUnread() {
        String farmerSupply = section(FARMER_LAYOUT,
                "th:href=\"@{/farmer/supplies}\"", "th:href=\"@{/farmer/demands}\"");
        assertThat(farmerSupply)
                .contains("供应管理<spanclass=\"portal-nav-badge\"data-farmer-supply-badgehidden></span></a>")
                .doesNotContain("data-unread-badge");

        String farmerOrders = section(FARMER_LAYOUT,
                "th:href=\"@{/farmer/orders}\"", "th:href=\"@{/farmer/messages}\"");
        assertThat(farmerOrders)
                .contains("订单管理<spanclass=\"portal-nav-badge\"data-order-badge=\"farmer\"hidden></span></a>")
                .doesNotContain("data-unread-badge");

        String buyerCart = section(BUYER_LAYOUT,
                "th:href=\"@{/buyer/cart}\"", "th:href=\"@{/buyer/orders}\"");
        assertThat(buyerCart)
                .contains("购物车<spanclass=\"portal-nav-badge\"data-cart-badgehidden></span></a>");
        String buyerOrders = section(BUYER_LAYOUT,
                "th:href=\"@{/buyer/orders}\"", "th:href=\"@{/buyer/demands}\"");
        assertThat(buyerOrders)
                .contains("订单管理<spanclass=\"portal-nav-badge\"data-order-badge=\"buyer\"hidden></span></a>");
        String buyerDemands = section(BUYER_LAYOUT,
                "th:href=\"@{/buyer/demands}\"", "th:href=\"@{/buyer/messages}\"");
        assertThat(buyerDemands)
                .contains("采购需求</a>")
                .doesNotContain("data-buyer-demand-badge")
                .doesNotContain("portal-nav-badge");
        assertThat(buyerOrders + buyerDemands).doesNotContain("data-unread-badge");

        String adminSupply = section(ADMIN_LAYOUT,
                "th:href=\"@{/admin/supplies}\"", "th:href=\"@{/admin/demands}\"");
        assertThat(adminSupply)
                .contains("供应审核<spanclass=\"portal-nav-badge\"data-admin-supply-badgehidden></span></a>");
        String adminDemand = section(ADMIN_LAYOUT,
                "th:href=\"@{/admin/demands}\"", "th:href=\"@{/admin/messages}\"");
        assertThat(adminDemand)
                .contains("需求管理<spanclass=\"portal-nav-badge\"data-admin-demand-badgehidden></span></a>");
        assertThat(adminSupply + adminDemand).doesNotContain("data-unread-badge");
    }

    @Test
    void orderBadgesCountOnlyActionableStatusesWithoutRemovedCompletionUnread() {
        String config = section(COMMON_JS,
                "varORDER_BADGE_CONFIG={", "varBUSINESS_TOTAL_BADGES={");
        assertThat(config)
                .contains("farmer:{statuses:[0,2],url:'/api/orders/farmer'}")
                .contains("buyer:{statuses:[1,3],url:'/api/orders/my'}")
                .doesNotContain("unreadUrl");

        String orderRefresh = section(COMMON_JS,
                "asyncfunctionrefreshOrderBadge(){", "asyncfunctionrefreshCartBadge(){");
        assertThat(orderRefresh)
                .contains("varconfig=ORDER_BADGE_CONFIG[badge.getAttribute('data-order-badge')];")
                .contains("varrequests=config.statuses.map(asyncfunction(status){")
                .contains("requestJson(config.url+'?status='+status+'&page=1&pageSize=1')")
                .contains("vartotals=awaitPromise.all(requests);")
                .contains("vartotal=0;for(varindex=0;index<totals.length;index++){total+=totals[index];}")
                .contains("applyOrderBadgeCount(total);returntotal;")
                .doesNotContain("unreadUrl")
                .doesNotContain("completed-unread-count");
        assertThat(COMMON_JS)
                .doesNotContain("/api/orders/farmer/completed-unread-count")
                .doesNotContain("订单未读数量格式无效");
    }

    @Test
    void remainingBusinessBadgesReuseExistingPaginatedTotalFields() {
        String config = section(COMMON_JS,
                "varBUSINESS_TOTAL_BADGES={", "functionhasOrderBadge(){");
        assertThat(config)
                .contains("'farmer-supply':{selector:'[data-farmer-supply-badge]',"
                        + "url:'/api/farmer/supplies?auditStatus=1&shelfStatus=0&page=1&pageSize=1'}")
                .contains("'admin-supply':{selector:'[data-admin-supply-badge]',"
                        + "url:'/api/admin/supplies/pending?page=1&pageSize=1'}")
                .contains("'admin-demand':{selector:'[data-admin-demand-badge]',"
                        + "url:'/api/admin/demands?auditStatus=0&page=1&pageSize=1'}")
                .doesNotContain("'buyer-demand'");

        assertThat(COMMON_JS).doesNotContain("refreshBuyerDemandBadge");

        String totalValue = section(COMMON_JS,
                "functiontotalBadgeValue(body){", "functionapplyTotalBadgeCount(kind,value){");
        assertThat(totalValue)
                .contains("vartotal=body&&body.data?body.data.total:null;")
                .contains("typeoftotal!=='number'||!Number.isInteger(total)||total<0")
                .contains("returnnull;");
        String refresh = section(COMMON_JS,
                "asyncfunctionrefreshTotalBadge(kind){", "functionrefreshFarmerSupplyBadge(){");
        assertThat(refresh)
                .contains("if(!config||!document.querySelector(config.selector)){returnnull;}")
                .contains("varrequestVersion=(totalBadgeRequestVersions[kind]||0)+1;")
                .contains("vartotal=totalBadgeValue(body);")
                .contains("if(total===null||requestVersion!==totalBadgeRequestVersions[kind]){")
                .contains("applyTotalBadgeCount(kind,null);")
                .contains("catch(ignored){if(requestVersion===totalBadgeRequestVersions[kind]){"
                        + "applyTotalBadgeCount(kind,null);}returnnull;}");
    }

    @Test
    void businessBadgesReuseOnlyThePositiveNumberFormatting() {
        String badgeText = section(COMMON_JS,
                "functionunreadBadgeText(value){", "functionapplyUnreadBadgeCount(value){");
        assertThat(badgeText)
                .contains("if(count<=0){return'';}")
                .contains("returncount>99?'99+':String(count);");

        String apply = section(COMMON_JS,
                "functionapplyTotalBadgeCount(kind,value){", "asyncfunctionrefreshTotalBadge(kind){");
        assertThat(apply)
                .contains("vartext=unreadBadgeText(value);")
                .contains("document.querySelectorAll(config.selector)")
                .contains("badge.textContent=text;badge.hidden=text==='';");
    }

    @Test
    void allBusinessBadgesRefreshOnInitialLoadAndVisibilityWithoutNewTimers() {
        String refreshAll = section(COMMON_JS,
                "functionrefreshBusinessBadges(){", "functionhasChatComponent(){");
        assertThat(refreshAll)
                .contains("if(hasOrderBadge()){requests.push(refreshOrderBadge());}")
                .contains("if(hasCartBadge()){requests.push(refreshCartBadge());}")
                .contains("Object.keys(BUSINESS_TOTAL_BADGES).forEach(function(kind){"
                        + "if(document.querySelector(BUSINESS_TOTAL_BADGES[kind].selector)){"
                        + "requests.push(refreshTotalBadge(kind));}});")
                .contains("returnPromise.all(requests);");
        String initialize = section(COMMON_JS,
                "functioninitialize(){", "if(document.readyState==='loading')");
        assertThat(initialize)
                .contains("initializeUnreadBadge();")
                .contains("refreshBusinessBadges();");
        String visibility = section(COMMON_JS,
                "functionhandleUnreadVisibilityChange(){", "functioninitializeUnreadBadge(){");
        assertThat(visibility)
                .contains("if(document.hidden){stopUnreadPolling();return;}")
                .contains("refreshUnreadCount();startUnreadPolling();refreshBusinessBadges();");
        assertThat(occurrences(COMMON_JS, "window.setInterval")).isEqualTo(1);
        assertThat(occurrences(COMMON_JS, "setInterval")).isEqualTo(1);
        String unreadTimer = section(COMMON_JS,
                "functionstartUnreadPolling(){", "asyncfunctionrefreshUnreadCount(){");
        assertThat(unreadTimer)
                .contains("if(!document.hidden){refreshUnreadCount();refreshBusinessBadges();}");
    }

    @Test
    void invalidCartShapesHideTheCartBadge() {
        String cartCount = section(COMMON_JS,
                "functioncartBadgeCount(cart){", "functionapplyCartBadgeFromCart(cart){");
        assertThat(cartCount)
                .contains("if(!cart||!Array.isArray(cart.items)){returnnull;}")
                .contains("typeofquantity!=='number'||!Number.isInteger(quantity)||quantity<0")
                .contains("total+=quantity;");
        String applyCart = section(COMMON_JS,
                "functionapplyCartBadgeFromCart(cart){", "asyncfunctionrefreshOrderBadge(){");
        assertThat(applyCart)
                .contains("vartotal=cartBadgeCount(cart);applyCartBadgeCount(total);returntotal;");
    }

    @Test
    void cartMutationsReuseTheReturnedCartAndRefreshTheCartBadge() {
        String renderCartData = section(BUYER_CART_JS,
                "functionrenderCartData(data){", "asyncfunctionloadCart(){");
        assertThat(renderCartData)
                .contains("varcart=data||{items:[],totalAmount:0};")
                .contains("renderCart(cart);")
                .contains("ui.applyCartBadgeFromCart(cart);");

        String loadCart = section(BUYER_CART_JS,
                "asyncfunctionloadCart(){", "asyncfunctionupdateQuantity(");
        assertThat(loadCart)
                .contains("varbody=awaitui.requestJson('/api/buyer/cart');renderCartData(body.data);")
                .contains("catch(error){content.hidden=true;empty.hidden=true;"
                        + "ui.applyCartBadgeFromCart(null);");
        assertThat(loadCart).doesNotContain("awaitloadCart(");

        String update = section(BUYER_CART_JS,
                "asyncfunctionupdateQuantity(item,input,button){", "asyncfunctionremoveItem(");
        assertThat(update)
                .contains("method:'PUT'")
                .contains("resultSection.hidden=true;renderCartData(body.data);")
                .doesNotContain("awaitloadCart");
        String remove = section(BUYER_CART_JS,
                "asyncfunctionremoveItem(item,button){", "functionrenderCheckoutResult(");
        assertThat(remove)
                .contains("method:'DELETE'")
                .contains("resultSection.hidden=true;renderCartData(body.data);")
                .doesNotContain("awaitloadCart");
        String clear = section(BUYER_CART_JS,
                "clearButton.addEventListener('click',asyncfunction(){", "loadCart();");
        assertThat(clear)
                .contains("varbody=awaitui.requestJson('/api/buyer/cart',{method:'DELETE'});")
                .contains("renderCartData(body.data);")
                .doesNotContain("awaitloadCart");

        String checkout = section(BUYER_CART_JS,
                "checkoutForm.addEventListener('submit',asyncfunction(event){",
                "clearButton.addEventListener(");
        assertThat(checkout)
                .contains("if(body.data&&body.data.cart){renderCart(body.data.cart);"
                        + "ui.applyCartBadgeFromCart(body.data.cart);}")
                .contains("else{ui.refreshCartBadge();}");

        assertThat(BUYER_SUPPLIES_JS)
                .contains("varbody=awaitui.requestJson('/api/buyer/cart/items',{"
                        + "method:'POST',body:{supplyInfoId:supply.id,quantity:1}});"
                        + "ui.applyCartBadgeFromCart(body.data);");
        assertThat(BUYER_SUPPLY_DETAIL_JS)
                .contains("varbody=awaitui.requestJson('/api/buyer/cart/items',{"
                        + "method:'POST',body:{supplyInfoId:supplyId,quantity:quantity}});"
                        + "ui.applyCartBadgeFromCart(body.data);");
    }

    @Test
    void farmerConfirmAndShipRefreshTheActionableOrderCount() {
        String action = section(FARMER_ORDERS_JS,
                "functionrefreshAfterAction(button,url,successText,refreshOrderBadge){",
                "functionappendOrderStatus(");
        assertThat(action)
                .contains("awaitloadOrders(state.page);")
                .contains("if(refreshOrderBadge&&typeofui.refreshOrderBadge==='function'){"
                        + "awaitui.refreshOrderBadge();}");
        String confirm = section(FARMER_ORDERS_JS,
                "if(Number(order.orderStatus)===0){", "if(Number(order.orderStatus)===2");
        assertThat(confirm).contains("'订单已确认，等待采购商支付。',true)();");
        String ship = section(FARMER_ORDERS_JS,
                "if(Number(order.orderStatus)===2&&Number(order.payStatus)===1){", "returnactions;");
        assertThat(ship)
                .contains("'/ship'")
                .contains("'发货成功，等待采购商确认收货。',true)();");

        String detailAction = section(FARMER_ORDER_DETAIL_JS,
                "asyncfunctionperformAction(button,path,successText,confirmText,refreshOrderBadge){",
                "confirmButton.addEventListener(");
        assertThat(detailAction)
                .contains("awaitloadDetail();")
                .contains("if(refreshOrderBadge&&typeofui.refreshOrderBadge==='function'){"
                        + "awaitui.refreshOrderBadge();}");
        String bindings = section(FARMER_ORDER_DETAIL_JS,
                "confirmButton.addEventListener('click',function(){", "}());");
        assertThat(bindings)
                .contains("确认接受该采购订单吗？',true);")
                .contains("'确认该订单已经发货吗？',true);");
    }

    @Test
    void buyerPayAndReceiveRefreshTheBuyerOrderBadge() {
        String listAction = section(BUYER_ORDERS_JS,
                "functionrefreshAfterAction(button,url,successText){", "functionbuildOrderActions(order){");
        assertThat(listAction)
                .contains("awaitloadOrders(state.page);")
                .contains("if(typeofui.refreshOrderBadge==='function'){awaitui.refreshOrderBadge();}");
        String detailAction = section(BUYER_ORDER_DETAIL_JS,
                "asyncfunctionperformAction(button,path,successText,confirmText){", "payButton.addEventListener(");
        assertThat(detailAction)
                .contains("awaitloadDetail();")
                .contains("if(typeofui.refreshOrderBadge==='function'){awaitui.refreshOrderBadge();}");
        assertThat(BUYER_COMMON_JS).contains("refreshOrderBadge:api.refreshOrderBadge");
    }

    @Test
    void adminAuditSuccessRefreshesItsOwnPendingBadge() {
        String supplyAudit = section(ADMIN_SUPPLIES_JS,
                "asyncfunctionsubmitAudit(event){", "elements.refreshButton.addEventListener(");
        assertThat(supplyAudit)
                .contains("awaitloadSupplies(state.page);")
                .contains("if(typeofui.refreshAdminSupplyBadge==='function'){"
                        + "awaitui.refreshAdminSupplyBadge();}");
        String demandAudit = section(ADMIN_DEMANDS_JS,
                "asyncfunctionsubmitAudit(event){", "elements.filterForm.addEventListener(");
        assertThat(demandAudit)
                .contains("awaitloadDemands(state.page);")
                .contains("if(typeofui.refreshAdminDemandBadge==='function'){"
                        + "awaitui.refreshAdminDemandBadge();}");
        assertThat(ADMIN_COMMON_JS)
                .contains("refreshAdminSupplyBadge:api.refreshAdminSupplyBadge")
                .contains("refreshAdminDemandBadge:api.refreshAdminDemandBadge");
        assertThat(BUYER_COMMON_JS)
                .contains("refreshFarmerSupplyBadge:api.refreshFarmerSupplyBadge")
                .doesNotContain("refreshBuyerDemandBadge");
    }

    @Test
    void chatPollingAlsoRefreshesBusinessBadgesWithoutAddingATimer() {
        String pollNow = section(CHAT_JS,
                "asyncfunctionpollNow(){", "functionstartPolling(){");
        assertThat(pollNow)
                .contains("if(typeofui.refreshBusinessBadges==='function'){"
                        + "awaitui.refreshBusinessBadges();}");
        String polling = section(CHAT_JS,
                "functionstartPolling(){", "functionstopPolling(){");
        assertThat(polling)
                .contains("state.pollTimer=window.setInterval(function(){pollNow();},POLL_INTERVAL_MS);");
        assertThat(occurrences(CHAT_JS, "window.setInterval")).isEqualTo(1);
        assertThat(occurrences(CHAT_JS, "setInterval")).isEqualTo(1);
    }

    @Test
    void completedOrderAndApprovedDemandStillMarkReadAfterPageLoad() {
        assertThat(COMMON_JS)
                .contains("asyncfunctionmarkFarmerCompletedOrdersRead(){")
                .contains("awaitrequestJson('/api/orders/farmer/completed-read',{method:'POST'});"
                        + "returnawaitrefreshOrderBadge();")
                .contains("asyncfunctionmarkBuyerDemandApprovedRead(){")
                .contains("awaitrequestJson('/api/buyer/demands/approved-read',{method:'POST'});")
                .doesNotContain("refreshBuyerDemandBadge");
        assertThat(FARMER_ORDERS_JS)
                .contains("loadOrders(1).then(function(loaded){if(loaded&&typeof"
                        + "ui.markFarmerCompletedOrdersRead==='function'){"
                        + "ui.markFarmerCompletedOrdersRead();}});");
        assertThat(FARMER_ORDER_DETAIL_JS)
                .contains("loadDetail().then(function(loaded){if(loaded&&typeof"
                        + "ui.markFarmerCompletedOrdersRead==='function'){"
                        + "ui.markFarmerCompletedOrdersRead();}});");
        assertThat(BUYER_DEMANDS_JS)
                .contains("returnloadDemands(1).then(function(loaded){if(loaded&&typeof"
                        + "ui.markBuyerDemandApprovedRead==='function'){"
                        + "ui.markBuyerDemandApprovedRead();}");
    }

    @Test
    void removedOrderCompletionAndBuyerDemandBadgeCountersAreGone() {
        assertThat(COMMON_JS)
                .doesNotContain("buyerDemandBadgeRequestVersion")
                .doesNotContain("applyBuyerDemandBadgeCount")
                .doesNotContain("refreshBuyerDemandBadge")
                .doesNotContain("data-buyer-demand-badge")
                .doesNotContain("/api/buyer/demands/approved-unread-count")
                .doesNotContain("/api/orders/farmer/completed-unread-count")
                .doesNotContain("unreadUrl");
        assertThat(BUYER_LAYOUT).doesNotContain("data-buyer-demand-badge");
        assertThat(BUYER_COMMON_JS).doesNotContain("refreshBuyerDemandBadge");
        assertThat(FARMER_LAYOUT)
                .contains("data-order-badge=\"farmer\"")
                .doesNotContain("completed-unread-count");
    }

    @Test
    void buyerDemandDeleteIsAvailableForEveryStatusAndUsesOwnerScopedEndpoint() {
        String render = section(BUYER_DEMANDS_JS,
                "functionrenderDemand(demand){", "functionrenderPage(data){");
        assertThat(render)
                .contains("if(Number(demand.auditStatus)===0){")
                .contains("vardeleteButton=ui.element('button','btnbtn-secondary','删除');")
                .contains("deleteDemand(demand,deleteButton);")
                .doesNotContain("撤回");
        String delete = section(BUYER_DEMANDS_JS,
                "asyncfunctiondeleteDemand(demand,button){",
                "form.addEventListener('submit'");
        assertThat(delete)
                .contains("确认删除采购需求“")
                .contains("删除后无法恢复。")
                .contains("awaitui.requestJson('/api/buyer/demands/'"
                        + "+encodeURIComponent(demand.id),{method:'DELETE'});")
                .contains("awaitloadDemands(state.page);")
                .contains("ui.showMessage('采购需求已删除。','success');");
        assertThat(BUYER_DEMANDS_JS).doesNotContain("撤回");
    }

    private static int occurrences(String source, String token) {
        int count = 0;
        int index = 0;
        while ((index = source.indexOf(token, index)) >= 0) {
            count++;
            index += token.length();
        }
        return count;
    }

    private static String section(String source, String startMarker, String endMarker) {
        int start = source.indexOf(startMarker);
        assertThat(start).as("start marker: %s", startMarker).isGreaterThanOrEqualTo(0);
        int end = source.indexOf(endMarker, start + startMarker.length());
        assertThat(end).as("end marker after start: %s", endMarker).isGreaterThan(start);
        return source.substring(start, end);
    }

    private static String compact(String source) {
        return source.replaceAll("\\s+", "");
    }

    private static String resource(String path) {
        try (InputStream input = BusinessBadgeFrontendContractTest.class.getResourceAsStream(path)) {
            assertThat(input).as("classpath resource: %s", path).isNotNull();
            ByteArrayOutputStream output = new ByteArrayOutputStream();
            byte[] buffer = new byte[4096];
            int read;
            while ((read = input.read(buffer)) != -1) {
                output.write(buffer, 0, read);
            }
            return new String(output.toByteArray(), StandardCharsets.UTF_8);
        } catch (IOException error) {
            throw new IllegalStateException("读取前端测试资源失败: " + path, error);
        }
    }
}
