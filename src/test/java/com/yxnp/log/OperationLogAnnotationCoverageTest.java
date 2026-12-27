package com.yxnp.log;

import static org.assertj.core.api.Assertions.assertThat;

import com.yxnp.controller.AdminCategoryController;
import com.yxnp.controller.AdminDemandController;
import com.yxnp.controller.AdminSupplyController;
import com.yxnp.controller.AdminUserController;
import com.yxnp.controller.AuthController;
import com.yxnp.controller.BuyerCartController;
import com.yxnp.controller.BuyerDemandController;
import com.yxnp.controller.ChatMessageController;
import com.yxnp.controller.SupplyInfoController;
import com.yxnp.controller.VirtualOrderController;
import java.lang.reflect.Method;
import java.util.LinkedHashMap;
import java.util.Map;
import org.junit.jupiter.api.Test;

/**
 * 核对首批业务入口均已标注操作类型，查询与高频操作不应被标注。
 */
class OperationLogAnnotationCoverageTest {

    @Test
    void firstBatchBusinessOperationsAreAnnotatedWithExpectedTypes() throws Exception {
        Map<String, String> expected = new LinkedHashMap<String, String>();
        expected.put("AuthController#login", "AUTH_LOGIN");
        expected.put("AuthController#register", "AUTH_REGISTER");
        expected.put("AuthController#logout", "AUTH_LOGOUT");
        expected.put("AuthController#changePassword", "AUTH_PASSWORD_CHANGE");
        expected.put("AuthController#updateProfile", "PROFILE_UPDATE");
        expected.put("SupplyInfoController#createSupply", "SUPPLY_CREATE");
        expected.put("SupplyInfoController#updateSupply", "SUPPLY_UPDATE");
        expected.put("SupplyInfoController#deleteSupply", "SUPPLY_DELETE");
        expected.put("SupplyInfoController#updateShelfStatus", "SUPPLY_SHELF_CHANGE");
        expected.put("SupplyInfoController#updateStock", "SUPPLY_STOCK_CHANGE");
        expected.put("AdminSupplyController#auditSupply", "SUPPLY_AUDIT");
        expected.put("BuyerDemandController#createDemand", "DEMAND_CREATE");
        expected.put("BuyerDemandController#updateDemand", "DEMAND_UPDATE");
        expected.put("BuyerDemandController#deleteDemand", "DEMAND_DELETE");
        expected.put("AdminDemandController#auditDemand", "DEMAND_AUDIT");
        expected.put("VirtualOrderController#createOrder", "ORDER_CREATE");
        expected.put("VirtualOrderController#confirmOrder", "ORDER_CONFIRM");
        expected.put("VirtualOrderController#payOrder", "ORDER_PAY");
        expected.put("VirtualOrderController#shipOrder", "ORDER_SHIP");
        expected.put("VirtualOrderController#receiveOrder", "ORDER_RECEIVE");
        expected.put("BuyerCartController#checkout", "ORDER_CHECKOUT");
        expected.put("AdminUserController#updateUserStatus", "USER_STATUS_CHANGE");
        expected.put("AdminCategoryController#createCategory", "CATEGORY_CREATE");
        expected.put("AdminCategoryController#updateCategory", "CATEGORY_UPDATE");
        expected.put("AdminCategoryController#updateCategoryStatus", "CATEGORY_STATUS_CHANGE");
        expected.put("ChatMessageController#sendTextMessage", "CHAT_SEND_TEXT");
        expected.put("ChatMessageController#sendProductCard", "CHAT_SEND_PRODUCT_CARD");

        assertThat(expected).hasSize(27);
        for (Map.Entry<String, String> item : expected.entrySet()) {
            String[] parts = item.getKey().split("#");
            OperationLog annotation = findOperation(parts[0], parts[1]);
            assertThat(annotation).as(item.getKey()).isNotNull();
            assertThat(annotation.operationType()).as(item.getKey()).isEqualTo(item.getValue());
            assertThat(annotation.description()).as(item.getKey()).isNotBlank()
                    .doesNotContain("password", "token", "Cookie");
        }
    }

    @Test
    void queryPollingAndHighFrequencyCartMethodsStayOutsideOperationLog() throws Exception {
        assertThat(findOperation("AuthController", "csrf")).isNull();
        assertThat(findOperation("AuthController", "me")).isNull();
        assertThat(findOperation("SupplyInfoController", "getFarmerSupplies")).isNull();
        assertThat(findOperation("SupplyInfoController", "getFarmerSupplyDetail")).isNull();
        assertThat(findOperation("AdminSupplyController", "getPendingSupplies")).isNull();
        assertThat(findOperation("BuyerDemandController", "getMyDemands")).isNull();
        assertThat(findOperation("BuyerDemandController", "getDemandDetail")).isNull();
        assertThat(findOperation("BuyerDemandController", "getApprovedUnreadCount")).isNull();
        assertThat(findOperation("BuyerDemandController", "markApprovedUnreadAsRead")).isNull();
        assertThat(findOperation("AdminDemandController", "getDemands")).isNull();
        assertThat(findOperation("AdminDemandController", "getDemandDetail")).isNull();
        assertThat(findOperation("AdminCategoryController", "getCategories")).isNull();
        assertThat(findOperation("AdminUserController", "getAdminUsers")).isNull();
        assertThat(findOperation("AdminUserController", "getUserDetail")).isNull();
        assertThat(findOperation("VirtualOrderController", "getMyOrders")).isNull();
        assertThat(findOperation("VirtualOrderController", "getFarmerOrders")).isNull();
        assertThat(findOperation("VirtualOrderController", "getOrderDetail")).isNull();
        assertThat(findOperation("VirtualOrderController", "getFarmerCompletedUnreadCount")).isNull();
        assertThat(findOperation("VirtualOrderController", "markFarmerCompletedUnreadAsRead")).isNull();
        assertThat(findOperation("BuyerCartController", "getCart")).isNull();
        assertThat(findOperation("BuyerCartController", "addItem")).isNull();
        assertThat(findOperation("BuyerCartController", "updateItemQuantity")).isNull();
        assertThat(findOperation("BuyerCartController", "removeItem")).isNull();
        assertThat(findOperation("BuyerCartController", "clearCart")).isNull();
        assertThat(findOperation("ChatMessageController", "getConversationMessages")).isNull();
        assertThat(findOperation("ChatMessageController", "getCurrentUserConversations")).isNull();
        assertThat(findOperation("ChatMessageController", "markConversationRead")).isNull();
        assertThat(findOperation("ChatMessageController", "getUnreadMessageCount")).isNull();
    }

    private static OperationLog findOperation(String simpleControllerName, String methodName)
            throws Exception {
        Class<?> controller = controllerClass(simpleControllerName);
        for (Method method : controller.getDeclaredMethods()) {
            if (method.getName().equals(methodName)) {
                return method.getAnnotation(OperationLog.class);
            }
        }
        throw new NoSuchMethodException(controller.getName() + "#" + methodName);
    }

    private static Class<?> controllerClass(String simpleName) throws Exception {
        String[] names = {
                "AuthController", "SupplyInfoController", "AdminSupplyController",
                "BuyerDemandController", "AdminDemandController", "AdminCategoryController",
                "AdminUserController", "VirtualOrderController", "BuyerCartController",
                "ChatMessageController"
        };
        for (String name : names) {
            if (name.equals(simpleName)) {
                return Class.forName("com.yxnp.controller." + simpleName);
            }
        }
        throw new ClassNotFoundException(simpleName);
    }
}
