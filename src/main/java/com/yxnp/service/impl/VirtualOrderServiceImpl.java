package com.yxnp.service.impl;

import com.yxnp.dto.AdminOrderPageResponse;
import com.yxnp.dto.AdminOrderResponse;
import com.yxnp.dto.OrderCreateRequest;
import com.yxnp.dto.OrderCreateResult;
import com.yxnp.dto.OrderDetailResponse;
import com.yxnp.dto.OrderPageResponse;
import com.yxnp.dto.OrderSupplySnapshot;
import com.yxnp.entity.SysUser;
import com.yxnp.entity.VirtualOrder;
import com.yxnp.entity.VirtualOrderItem;
import com.yxnp.exception.OrderBusinessException;
import com.yxnp.mapper.SysUserMapper;
import com.yxnp.mapper.VirtualOrderItemMapper;
import com.yxnp.mapper.VirtualOrderMapper;
import com.yxnp.service.VirtualOrderService;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.DateTimeException;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.regex.Pattern;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * 采购商创建单商品订单。
 * 订单主表和唯一明细通过 Spring 事务模板在同一事务中写入。
 */
@Service
public class VirtualOrderServiceImpl implements VirtualOrderService {

    private static final Logger LOGGER = LoggerFactory.getLogger(VirtualOrderServiceImpl.class);

    private static final int ROLE_FARMER = 1;

    private static final int ROLE_BUYER = 2;

    private static final int ROLE_ADMIN = 3;

    private static final int STATUS_ENABLED = 1;

    private static final int AUDIT_APPROVED = 1;

    private static final int SHELF_ON = 1;

    private static final int ORDER_STATUS_PENDING_CONFIRM = 0;

    private static final int ORDER_STATUS_CONFIRMED = 1;

    private static final int ORDER_STATUS_PAID_PENDING_SHIP = 2;

    private static final int ORDER_STATUS_SHIPPED = 3;

    private static final int ORDER_STATUS_COMPLETED = 4;

    private static final int MAX_ORDER_STATUS = 4;

    private static final int MAX_PAGE_SIZE = 100;

    private static final int MAX_ORDER_NO_FILTER_LENGTH = 64;

    private static final int PAY_STATUS_UNPAID = 0;

    private static final int PAY_STATUS_PAID = 1;

    private static final String PAY_METHOD_SIMULATED = "SIMULATED";

    private static final int MAX_CONTACT_NAME_LENGTH = 50;

    private static final int MAX_CONTACT_PHONE_LENGTH = 20;

    private static final int MAX_ADDRESS_LENGTH = 255;

    private static final BigDecimal MAX_QUANTITY = new BigDecimal("99999999.99");

    private static final BigDecimal MAX_AMOUNT = new BigDecimal("9999999999.99");

    private static final int ORDER_NO_HASH_HEX_LENGTH = 28;

    private static final char[] HEX_UPPER = "0123456789ABCDEF".toCharArray();

    private static final Pattern UUID_PATTERN = Pattern.compile(
            "^[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}$");

    private final VirtualOrderMapper virtualOrderMapper;

    private final VirtualOrderItemMapper virtualOrderItemMapper;

    private final SysUserMapper sysUserMapper;

    private final TransactionTemplate transactionTemplate;

    public VirtualOrderServiceImpl(VirtualOrderMapper virtualOrderMapper,
                                   VirtualOrderItemMapper virtualOrderItemMapper,
                                   SysUserMapper sysUserMapper,
                                   PlatformTransactionManager transactionManager) {
        this.virtualOrderMapper = virtualOrderMapper;
        this.virtualOrderItemMapper = virtualOrderItemMapper;
        this.sysUserMapper = sysUserMapper;
        this.transactionTemplate = new TransactionTemplate(transactionManager);
        this.transactionTemplate.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRED);
    }

    @Override
    public OrderCreateResult createOrder(Long currentUserId, String idempotencyKey,
                                        OrderCreateRequest request) {
        SysUser buyer = requireActiveBuyer(currentUserId);
        NormalizedOrderRequest normalized = validateRequest(currentUserId, request);
        String normalizedKey = normalizeIdempotencyKey(idempotencyKey);
        String orderNo = buildOrderNumber(currentUserId, normalizedKey);

        VirtualOrder existing = virtualOrderMapper.selectByOrderNo(orderNo);
        if (existing != null) {
            return OrderCreateResult.replayed(loadReplay(existing, normalized));
        }

        try {
            OrderCreateResult result = transactionTemplate.execute(
                    status -> createInTransaction(buyer, orderNo, normalized));
            if (result == null) {
                throw new IllegalStateException("创建订单事务没有返回结果");
            }
            return result;
        } catch (OrderBusinessException ex) {
            // 并发重试同一幂等键时，领先请求可能刚好用完库存。它提交后，后续请求会
            // 因库存不足而回滚；此时仍应返回已提交的同一订单，而不是新增一次错误。
            if (OrderBusinessException.CODE_SUPPLY_STOCK_INSUFFICIENT.equals(ex.getCode())) {
                VirtualOrder winner = virtualOrderMapper.selectByOrderNo(orderNo);
                if (winner != null) {
                    return OrderCreateResult.replayed(loadReplay(winner, normalized));
                }
            }
            throw ex;
        } catch (DuplicateKeyException ex) {
            // 同一个 buyerId + Idempotency-Key 的并发请求会计算出相同 order_no，
            // 由数据库唯一索引兜底；失败事务已回滚，随后在事务外查询胜出的订单。
            LOGGER.warn("订单编号唯一键冲突，按幂等键查询已有订单，buyerId={}", currentUserId);
            VirtualOrder winner = virtualOrderMapper.selectByOrderNo(orderNo);
            if (winner == null) {
                throw OrderBusinessException.conflict(
                        OrderBusinessException.CODE_ORDER_NUMBER_CONFLICT,
                        "订单编号冲突，请稍后重试");
            }
            return OrderCreateResult.replayed(loadReplay(winner, normalized));
        }
    }

    @Override
    public OrderPageResponse getMyOrders(Long currentUserId, Integer status, int page,
                                         int pageSize, String sort) {
        SysUser buyer = requireActiveRole(currentUserId, ROLE_BUYER);
        validateOrderStatus(status);
        PageBounds bounds = validatePage(page, pageSize);
        boolean sortOldest = isOldestSort(sort);
        long total = virtualOrderMapper.countForBuyer(buyer.getId(), status);
        if (bounds.offset >= total) {
            return new OrderPageResponse(Collections.<OrderDetailResponse>emptyList(),
                    total, page, pageSize);
        }
        List<VirtualOrder> orders = virtualOrderMapper.selectForBuyer(
                buyer.getId(), status, sortOldest, bounds.offset, bounds.pageSize);
        return buildPage(orders, total, bounds);
    }

    @Override
    public OrderPageResponse getFarmerOrders(Long currentUserId, Integer status, int page,
                                             int pageSize, String sort) {
        SysUser farmer = requireActiveRole(currentUserId, ROLE_FARMER);
        validateOrderStatus(status);
        PageBounds bounds = validatePage(page, pageSize);
        boolean sortOldest = isOldestSort(sort);
        long total = virtualOrderMapper.countForFarmer(farmer.getId(), status);
        if (bounds.offset >= total) {
            return new OrderPageResponse(Collections.<OrderDetailResponse>emptyList(),
                    total, page, pageSize);
        }
        List<VirtualOrder> orders = virtualOrderMapper.selectForFarmer(
                farmer.getId(), status, sortOldest, bounds.offset, bounds.pageSize);
        return buildPage(orders, total, bounds);
    }

    @Override
    public OrderPageResponse getFarmerShippingOrders(Long currentUserId, int page, int pageSize,
                                                      String sort) {
        return getFarmerOrders(currentUserId, Integer.valueOf(ORDER_STATUS_PAID_PENDING_SHIP),
                page, pageSize, sort);
    }

    @Override
    public OrderPageResponse getBuyerShippedOrders(Long currentUserId, int page, int pageSize,
                                                    String sort) {
        return getMyOrders(currentUserId, Integer.valueOf(ORDER_STATUS_SHIPPED),
                page, pageSize, sort);
    }

    @Override
    public AdminOrderPageResponse getAdminOrders(Long currentUserId, Integer status, String orderNo,
                                                  Long buyerId, Long farmerId, Integer payStatus,
                                                  String startTime, String endTime,
                                                  int page, int pageSize, String sort) {
        requireActiveRole(currentUserId, ROLE_ADMIN);
        validateOrderStatus(status);
        validatePayStatus(payStatus);
        validatePositiveIdFilter(buyerId, "采购商ID");
        validatePositiveIdFilter(farmerId, "农户ID");
        String normalizedOrderNo = normalizeOrderNoFilter(orderNo);
        AdminDateRange dateRange = validateAdminDateRange(startTime, endTime);
        PageBounds bounds = validatePage(page, pageSize);
        boolean sortOldest = isOldestSort(sort);
        long total = virtualOrderMapper.countForAdmin(status, normalizedOrderNo, buyerId,
                farmerId, payStatus, dateRange.startTime, dateRange.endTimeExclusive);
        if (bounds.offset >= total) {
            return new AdminOrderPageResponse(Collections.<AdminOrderResponse>emptyList(),
                    total, page, pageSize);
        }
        List<VirtualOrder> orders = virtualOrderMapper.selectForAdmin(
                status, normalizedOrderNo, buyerId, farmerId, payStatus, dateRange.startTime,
                dateRange.endTimeExclusive, sortOldest, bounds.offset, bounds.pageSize);
        return buildAdminPage(orders, total, bounds);
    }

    @Override
    public AdminOrderResponse getAdminOrderDetail(Long currentUserId, Long orderId) {
        requireActiveRole(currentUserId, ROLE_ADMIN);
        validateOrderId(orderId);
        VirtualOrder order = virtualOrderMapper.selectForAdminById(orderId);
        if (order == null) {
            throw OrderBusinessException.notFound(
                    OrderBusinessException.CODE_ORDER_NOT_FOUND, "订单不存在");
        }
        VirtualOrderItem item = virtualOrderItemMapper.selectByOrderId(order.getId());
        if (item == null) {
            throw new IllegalStateException("订单缺少唯一明细");
        }
        return AdminOrderResponse.from(order, item);
    }

    @Override
    public OrderDetailResponse getOrderDetail(Long currentUserId, Long orderId) {
        SysUser user = requireActiveUser(currentUserId);
        validateOrderId(orderId);
        VirtualOrder order = virtualOrderMapper.selectById(orderId);
        if (order == null) {
            throw OrderBusinessException.notFound(
                    OrderBusinessException.CODE_ORDER_NOT_FOUND, "订单不存在");
        }
        requireOrderVisible(user, order);
        return toDetail(order);
    }

    @Override
    public OrderDetailResponse confirmOrder(Long currentUserId, Long orderId) {
        SysUser farmer = requireActiveRole(currentUserId, ROLE_FARMER);
        validateOrderId(orderId);
        OrderDetailResponse result = transactionTemplate.execute(status -> {
            VirtualOrder locked = virtualOrderMapper.selectByIdForUpdate(orderId);
            if (locked == null) {
                throw OrderBusinessException.notFound(
                        OrderBusinessException.CODE_ORDER_NOT_FOUND, "订单不存在");
            }
            if (virtualOrderMapper.countFarmerOwnedOrder(orderId, farmer.getId()) == 0) {
                throw OrderBusinessException.forbiddenOrder();
            }
            if (!Integer.valueOf(ORDER_STATUS_PENDING_CONFIRM).equals(locked.getOrderStatus())) {
                throw confirmConflict(locked.getOrderStatus());
            }
            int affected = virtualOrderMapper.confirmPendingOrder(orderId, farmer.getId());
            if (affected != 1) {
                VirtualOrder latest = virtualOrderMapper.selectById(orderId);
                throw confirmConflict(latest == null ? null : latest.getOrderStatus());
            }
            VirtualOrder updated = virtualOrderMapper.selectById(orderId);
            if (updated == null) {
                throw new IllegalStateException("订单确认后回读失败");
            }
            return toDetail(updated);
        });
        if (result == null) {
            throw new IllegalStateException("确认订单事务没有返回结果");
        }
        return result;
    }

    @Override
    public OrderDetailResponse payOrder(Long currentUserId, Long orderId) {
        SysUser buyer = requireActiveRole(currentUserId, ROLE_BUYER);
        validateOrderId(orderId);
        OrderDetailResponse result = transactionTemplate.execute(status -> {
            VirtualOrder locked = virtualOrderMapper.selectByIdForUpdate(orderId);
            if (locked == null) {
                throw OrderBusinessException.notFound(
                        OrderBusinessException.CODE_ORDER_NOT_FOUND, "订单不存在");
            }
            if (!Objects.equals(buyer.getId(), locked.getBuyerId())) {
                throw OrderBusinessException.forbiddenOrder();
            }
            if (!Integer.valueOf(ORDER_STATUS_CONFIRMED).equals(locked.getOrderStatus())
                    || !Integer.valueOf(PAY_STATUS_UNPAID).equals(locked.getPayStatus())) {
                throw payConflict(locked);
            }
            LocalDateTime payTime = LocalDateTime.now();
            int affected = virtualOrderMapper.payConfirmedOrder(
                    orderId, buyer.getId(), payTime);
            if (affected != 1) {
                throw payConflict(virtualOrderMapper.selectById(orderId));
            }
            VirtualOrder updated = virtualOrderMapper.selectById(orderId);
            if (updated == null) {
                throw new IllegalStateException("订单支付后回读失败");
            }
            return toDetail(updated);
        });
        if (result == null) {
            throw new IllegalStateException("订单支付事务没有返回结果");
        }
        return result;
    }

    @Override
    public OrderDetailResponse shipOrder(Long currentUserId, Long orderId) {
        SysUser farmer = requireActiveRole(currentUserId, ROLE_FARMER);
        validateOrderId(orderId);
        OrderDetailResponse result = transactionTemplate.execute(status -> {
            VirtualOrder locked = virtualOrderMapper.selectByIdForUpdate(orderId);
            if (locked == null) {
                throw OrderBusinessException.notFound(
                        OrderBusinessException.CODE_ORDER_NOT_FOUND, "订单不存在");
            }
            if (virtualOrderMapper.countFarmerOwnedOrder(orderId, farmer.getId()) == 0) {
                throw OrderBusinessException.forbiddenOrder();
            }
            if (!Integer.valueOf(ORDER_STATUS_PAID_PENDING_SHIP).equals(locked.getOrderStatus())) {
                throw shipConflict(locked.getOrderStatus());
            }
            if (!Integer.valueOf(PAY_STATUS_PAID).equals(locked.getPayStatus())) {
                throw OrderBusinessException.orderNotPaid();
            }
            LocalDateTime shipTime = LocalDateTime.now();
            int affected = virtualOrderMapper.shipPaidOrder(orderId, farmer.getId(), shipTime);
            if (affected != 1) {
                VirtualOrder latest = virtualOrderMapper.selectById(orderId);
                throw shipConflict(latest == null ? null : latest.getOrderStatus());
            }
            VirtualOrder updated = virtualOrderMapper.selectById(orderId);
            if (updated == null) {
                throw new IllegalStateException("订单发货后回读失败");
            }
            return toDetail(updated);
        });
        if (result == null) {
            throw new IllegalStateException("订单发货事务没有返回结果");
        }
        return result;
    }

    @Override
    public OrderDetailResponse receiveOrder(Long currentUserId, Long orderId) {
        SysUser buyer = requireActiveRole(currentUserId, ROLE_BUYER);
        validateOrderId(orderId);
        OrderDetailResponse result = transactionTemplate.execute(status -> {
            VirtualOrder locked = virtualOrderMapper.selectByIdForUpdate(orderId);
            if (locked == null) {
                throw OrderBusinessException.notFound(
                        OrderBusinessException.CODE_ORDER_NOT_FOUND, "订单不存在");
            }
            if (!Objects.equals(buyer.getId(), locked.getBuyerId())) {
                throw OrderBusinessException.forbiddenOrder();
            }
            if (!Integer.valueOf(ORDER_STATUS_SHIPPED).equals(locked.getOrderStatus())) {
                throw receiveConflict(locked.getOrderStatus());
            }
            LocalDateTime receiveTime = LocalDateTime.now();
            int affected = virtualOrderMapper.receiveShippedOrder(orderId, buyer.getId(), receiveTime);
            if (affected != 1) {
                VirtualOrder latest = virtualOrderMapper.selectById(orderId);
                throw receiveConflict(latest == null ? null : latest.getOrderStatus());
            }
            VirtualOrder updated = virtualOrderMapper.selectById(orderId);
            if (updated == null) {
                throw new IllegalStateException("订单收货后回读失败");
            }
            return toDetail(updated);
        });
        if (result == null) {
            throw new IllegalStateException("订单收货事务没有返回结果");
        }
        return result;
    }

    @Override
    public long getFarmerCompletedUnreadCount(Long currentUserId) {
        SysUser farmer = requireActiveRole(currentUserId, ROLE_FARMER);
        return virtualOrderMapper.countFarmerCompletedUnread(farmer.getId());
    }

    @Override
    public void markFarmerCompletedUnreadAsRead(Long currentUserId) {
        SysUser farmer = requireActiveRole(currentUserId, ROLE_FARMER);
        virtualOrderMapper.markFarmerCompletedUnreadAsRead(farmer.getId());
    }

    private SysUser requireActiveBuyer(Long currentUserId) {
        return requireActiveRole(currentUserId, ROLE_BUYER);
    }

    private SysUser requireActiveUser(Long currentUserId) {
        if (currentUserId == null) {
            throw OrderBusinessException.unauthorized();
        }
        SysUser user = sysUserMapper.selectCurrentUserById(currentUserId);
        if (user == null) {
            throw OrderBusinessException.unauthorized();
        }
        if (!Integer.valueOf(STATUS_ENABLED).equals(user.getStatus())) {
            throw OrderBusinessException.accountDisabled();
        }
        return user;
    }

    private SysUser requireActiveRole(Long currentUserId, int role) {
        SysUser user = requireActiveUser(currentUserId);
        if (!Integer.valueOf(role).equals(user.getRole())) {
            throw OrderBusinessException.forbiddenRole();
        }
        return user;
    }

    private void validateOrderStatus(Integer status) {
        if (status != null && (status < 0 || status > MAX_ORDER_STATUS)) {
            throw OrderBusinessException.badRequest(
                    OrderBusinessException.CODE_INVALID_REQUEST, "订单状态筛选值不合法");
        }
    }

    private void validatePayStatus(Integer payStatus) {
        if (payStatus != null && !Integer.valueOf(PAY_STATUS_UNPAID).equals(payStatus)
                && !Integer.valueOf(PAY_STATUS_PAID).equals(payStatus)) {
            throw OrderBusinessException.badRequest(
                    OrderBusinessException.CODE_INVALID_REQUEST, "支付状态筛选值仅支持0或1");
        }
    }

    private void validatePositiveIdFilter(Long value, String fieldName) {
        if (value != null && value <= 0L) {
            throw OrderBusinessException.badRequest(
                    OrderBusinessException.CODE_INVALID_REQUEST, fieldName + "必须为正整数");
        }
    }

    private String normalizeOrderNoFilter(String orderNo) {
        if (orderNo == null) {
            return null;
        }
        String normalized = orderNo.trim();
        if (normalized.isEmpty()) {
            return null;
        }
        if (normalized.length() > MAX_ORDER_NO_FILTER_LENGTH) {
            throw OrderBusinessException.badRequest(
                    OrderBusinessException.CODE_INVALID_REQUEST, "订单编号筛选条件过长");
        }
        return normalized;
    }

    private AdminDateRange validateAdminDateRange(String startTime, String endTime) {
        LocalDate startDate = parseAdminDate(startTime, "开始日期");
        LocalDate endDate = parseAdminDate(endTime, "结束日期");
        if (startDate != null && endDate != null && startDate.isAfter(endDate)) {
            throw OrderBusinessException.badRequest(
                    OrderBusinessException.CODE_INVALID_REQUEST, "开始日期不能晚于结束日期");
        }
        LocalDateTime startDateTime = startDate == null ? null : startDate.atStartOfDay();
        LocalDateTime endTimeExclusive = null;
        if (endDate != null) {
            try {
                endTimeExclusive = endDate.atStartOfDay().plusDays(1L);
            } catch (DateTimeException ex) {
                throw OrderBusinessException.badRequest(
                        OrderBusinessException.CODE_INVALID_REQUEST, "结束日期超出允许范围");
            }
        }
        return new AdminDateRange(startDateTime, endTimeExclusive);
    }

    private LocalDate parseAdminDate(String value, String fieldName) {
        if (value == null) {
            return null;
        }
        String normalized = value.trim();
        if (normalized.isEmpty()) {
            return null;
        }
        try {
            return LocalDate.parse(normalized, DateTimeFormatter.ISO_LOCAL_DATE);
        } catch (DateTimeParseException ex) {
            throw OrderBusinessException.badRequest(
                    OrderBusinessException.CODE_INVALID_REQUEST,
                    fieldName + "格式必须为 yyyy-MM-dd");
        }
    }

    private PageBounds validatePage(int page, int pageSize) {
        if (page < 1) {
            throw OrderBusinessException.badRequest(
                    OrderBusinessException.CODE_INVALID_REQUEST, "页码必须大于等于1");
        }
        if (pageSize < 1 || pageSize > MAX_PAGE_SIZE) {
            throw OrderBusinessException.badRequest(
                    OrderBusinessException.CODE_INVALID_REQUEST, "每页条数必须在1到100之间");
        }
        long offset = ((long) page - 1L) * (long) pageSize;
        return new PageBounds(page, pageSize, offset);
    }

    private boolean isOldestSort(String sort) {
        String normalized = sort == null ? "" : sort.trim().toLowerCase(Locale.ROOT);
        if (normalized.isEmpty() || "newest".equals(normalized)) {
            return false;
        }
        if ("oldest".equals(normalized)) {
            return true;
        }
        throw OrderBusinessException.badRequest(
                OrderBusinessException.CODE_INVALID_REQUEST, "排序方式仅支持 newest 或 oldest");
    }

    private void validateOrderId(Long orderId) {
        if (orderId == null || orderId <= 0L) {
            throw OrderBusinessException.badRequest(
                    OrderBusinessException.CODE_INVALID_REQUEST, "订单ID必须为正整数");
        }
    }

    private void requireOrderVisible(SysUser user, VirtualOrder order) {
        if (Integer.valueOf(ROLE_ADMIN).equals(user.getRole())) {
            return;
        }
        if (Integer.valueOf(ROLE_BUYER).equals(user.getRole())
                && Objects.equals(user.getId(), order.getBuyerId())) {
            return;
        }
        if (Integer.valueOf(ROLE_FARMER).equals(user.getRole())
                && virtualOrderMapper.countFarmerOwnedOrder(order.getId(), user.getId()) > 0) {
            return;
        }
        throw OrderBusinessException.forbiddenOrder();
    }

    private OrderDetailResponse toDetail(VirtualOrder order) {
        VirtualOrderItem item = virtualOrderItemMapper.selectByOrderId(order.getId());
        if (item == null) {
            throw new IllegalStateException("订单缺少唯一明细");
        }
        return OrderDetailResponse.from(order, item);
    }

    private OrderBusinessException confirmConflict(Integer orderStatus) {
        if (Integer.valueOf(ORDER_STATUS_CONFIRMED).equals(orderStatus)) {
            return OrderBusinessException.conflict(
                    OrderBusinessException.CODE_ORDER_ALREADY_CONFIRMED,
                    "订单已确认，请勿重复确认");
        }
        return OrderBusinessException.conflict(
                OrderBusinessException.CODE_ORDER_STATUS_CONFLICT, "当前订单状态不允许确认");
    }

    private OrderBusinessException payConflict(VirtualOrder order) {
        if (order != null && Integer.valueOf(PAY_STATUS_PAID).equals(order.getPayStatus())) {
            return OrderBusinessException.orderAlreadyPaid();
        }
        return OrderBusinessException.conflict(
                OrderBusinessException.CODE_ORDER_STATUS_CONFLICT, "当前订单状态不允许支付");
    }

    private OrderBusinessException shipConflict(Integer orderStatus) {
        if (Integer.valueOf(ORDER_STATUS_SHIPPED).equals(orderStatus)) {
            return OrderBusinessException.conflict(
                    OrderBusinessException.CODE_ORDER_ALREADY_SHIPPED,
                    "订单已发货，请勿重复发货");
        }
        return OrderBusinessException.conflict(
                OrderBusinessException.CODE_ORDER_STATUS_CONFLICT, "当前订单状态不允许发货");
    }

    private OrderBusinessException receiveConflict(Integer orderStatus) {
        if (Integer.valueOf(ORDER_STATUS_COMPLETED).equals(orderStatus)) {
            return OrderBusinessException.conflict(
                    OrderBusinessException.CODE_ORDER_ALREADY_RECEIVED,
                    "订单已收货，请勿重复确认收货");
        }
        return OrderBusinessException.conflict(
                OrderBusinessException.CODE_ORDER_STATUS_CONFLICT, "当前订单状态不允许确认收货");
    }

    private OrderPageResponse buildPage(List<VirtualOrder> orders, long total, PageBounds bounds) {
        if (orders == null || orders.isEmpty()) {
            return new OrderPageResponse(Collections.<OrderDetailResponse>emptyList(),
                    total, bounds.page, bounds.pageSize);
        }
        List<Long> orderIds = new ArrayList<Long>(orders.size());
        for (VirtualOrder order : orders) {
            orderIds.add(order.getId());
        }
        List<VirtualOrderItem> items = virtualOrderItemMapper.selectByOrderIds(orderIds);
        Map<Long, VirtualOrderItem> itemByOrderId = new HashMap<Long, VirtualOrderItem>();
        if (items != null) {
            for (VirtualOrderItem item : items) {
                itemByOrderId.put(item.getOrderId(), item);
            }
        }
        List<OrderDetailResponse> records = new ArrayList<OrderDetailResponse>(orders.size());
        for (VirtualOrder order : orders) {
            VirtualOrderItem item = itemByOrderId.get(order.getId());
            if (item == null) {
                throw new IllegalStateException("订单缺少唯一明细，orderId=" + order.getId());
            }
            records.add(OrderDetailResponse.from(order, item));
        }
        return new OrderPageResponse(records, total, bounds.page, bounds.pageSize);
    }

    private AdminOrderPageResponse buildAdminPage(List<VirtualOrder> orders, long total,
                                                   PageBounds bounds) {
        if (orders == null || orders.isEmpty()) {
            return new AdminOrderPageResponse(Collections.<AdminOrderResponse>emptyList(),
                    total, bounds.page, bounds.pageSize);
        }
        List<Long> orderIds = new ArrayList<Long>(orders.size());
        for (VirtualOrder order : orders) {
            orderIds.add(order.getId());
        }
        List<VirtualOrderItem> items = virtualOrderItemMapper.selectByOrderIds(orderIds);
        Map<Long, VirtualOrderItem> itemByOrderId = new HashMap<Long, VirtualOrderItem>();
        if (items != null) {
            for (VirtualOrderItem item : items) {
                itemByOrderId.put(item.getOrderId(), item);
            }
        }
        List<AdminOrderResponse> records = new ArrayList<AdminOrderResponse>(orders.size());
        for (VirtualOrder order : orders) {
            VirtualOrderItem item = itemByOrderId.get(order.getId());
            if (item == null) {
                throw new IllegalStateException("订单缺少唯一明细，orderId=" + order.getId());
            }
            records.add(AdminOrderResponse.from(order, item));
        }
        return new AdminOrderPageResponse(records, total, bounds.page, bounds.pageSize);
    }

    private NormalizedOrderRequest validateRequest(Long currentUserId, OrderCreateRequest request) {
        if (request == null) {
            throw OrderBusinessException.badRequest(
                    OrderBusinessException.CODE_INVALID_REQUEST, "请求体不能为空");
        }
        if (request.getSupplyInfoId() == null || request.getSupplyInfoId() <= 0L) {
            throw OrderBusinessException.badRequest(
                    OrderBusinessException.CODE_INVALID_REQUEST, "商品ID必须为正整数");
        }

        BigDecimal rawQuantity = request.getQuantity();
        if (rawQuantity == null) {
            throw OrderBusinessException.badRequest(
                    OrderBusinessException.CODE_INVALID_REQUEST, "购买数量不能为空");
        }
        if (rawQuantity.signum() <= 0) {
            throw OrderBusinessException.badRequest(
                    OrderBusinessException.CODE_INVALID_REQUEST, "购买数量必须大于0");
        }
        BigDecimal normalizedQuantity = rawQuantity.stripTrailingZeros();
        if (normalizedQuantity.scale() > 2) {
            throw OrderBusinessException.badRequest(
                    OrderBusinessException.CODE_INVALID_REQUEST, "购买数量最多保留两位小数");
        }
        if (normalizedQuantity.compareTo(MAX_QUANTITY) > 0) {
            throw OrderBusinessException.badRequest(
                    OrderBusinessException.CODE_INVALID_REQUEST, "购买数量超出字段允许范围");
        }
        normalizedQuantity = normalizedQuantity.setScale(2, RoundingMode.UNNECESSARY);

        String contactName = requireText(request.getContactName(), "联系人姓名",
                MAX_CONTACT_NAME_LENGTH);
        String contactPhone = requireText(request.getContactPhone(), "联系电话",
                MAX_CONTACT_PHONE_LENGTH);
        String shippingAddress = requireText(request.getShippingAddress(), "收货地址",
                MAX_ADDRESS_LENGTH);
        return new NormalizedOrderRequest(currentUserId, request.getSupplyInfoId(),
                normalizedQuantity, contactName, contactPhone, shippingAddress);
    }

    private String normalizeIdempotencyKey(String idempotencyKey) {
        if (idempotencyKey == null || idempotencyKey.trim().isEmpty()) {
            throw OrderBusinessException.badRequest(
                    OrderBusinessException.CODE_IDEMPOTENCY_KEY_REQUIRED,
                    "缺少请求头 Idempotency-Key，需为 UUID");
        }
        String normalized = idempotencyKey.trim();
        if (!UUID_PATTERN.matcher(normalized).matches()) {
            throw OrderBusinessException.badRequest(
                    OrderBusinessException.CODE_IDEMPOTENCY_KEY_REQUIRED,
                    "请求头 Idempotency-Key 必须是 UUID");
        }
        return normalized.toLowerCase(Locale.ROOT);
    }

    private String requireText(String value, String fieldName, int maxLength) {
        String normalized = value == null ? "" : value.trim();
        if (normalized.isEmpty()) {
            throw OrderBusinessException.badRequest(
                    OrderBusinessException.CODE_INVALID_REQUEST, fieldName + "不能为空");
        }
        if (normalized.length() > maxLength) {
            throw OrderBusinessException.badRequest(
                    OrderBusinessException.CODE_INVALID_REQUEST,
                    fieldName + "长度不能超过" + maxLength + "个字符");
        }
        return normalized;
    }

    /**
     * 订单编号：YXNP + SHA-256(buyerId + ":" + 小写规范化幂等键) 的前 28 位大写十六进制。
     * 同一采购商使用同一个幂等键的并发请求必然计算出相同订单编号。
     *
     * @param buyerId        当前登录采购商 ID
     * @param normalizedKey  已转为小写的 UUID 字符串
     * @return 32 位订单编号
     */
    static String buildOrderNumber(Long buyerId, String normalizedKey) {
        String payload = buyerId + ":" + normalizedKey;
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256")
                    .digest(payload.getBytes(StandardCharsets.UTF_8));
            StringBuilder builder = new StringBuilder("YXNP");
            for (int i = 0; i < ORDER_NO_HASH_HEX_LENGTH / 2; i++) {
                int value = digest[i] & 0xFF;
                builder.append(HEX_UPPER[value >>> 4]).append(HEX_UPPER[value & 0x0F]);
            }
            return builder.toString();
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("当前 JDK 不支持 SHA-256", ex);
        }
    }

    private OrderCreateResult createInTransaction(SysUser buyer, String orderNo,
                                                  NormalizedOrderRequest request) {
        OrderSupplySnapshot supply = virtualOrderMapper.selectSupplyForOrder(request.supplyInfoId);
        if (supply == null) {
            throw OrderBusinessException.notFound(
                    OrderBusinessException.CODE_SUPPLY_NOT_FOUND, "供应信息不存在");
        }
        if (!isSupplyAvailable(supply)) {
            throw OrderBusinessException.conflict(
                    OrderBusinessException.CODE_SUPPLY_NOT_AVAILABLE,
                    "商品已下架、审核未通过或当前不可交易");
        }
        if (buyer.getId().equals(supply.getFarmerId())) {
            throw OrderBusinessException.conflict(
                    OrderBusinessException.CODE_SELF_PURCHASE_NOT_ALLOWED,
                    "不能购买自己发布的商品");
        }

        BigDecimal unitPrice = supply.getPrice();
        BigDecimal subtotal = unitPrice.multiply(request.quantity)
                .setScale(2, RoundingMode.HALF_UP);
        if (subtotal.compareTo(MAX_AMOUNT) > 0) {
            throw OrderBusinessException.badRequest(
                    OrderBusinessException.CODE_AMOUNT_OUT_OF_RANGE,
                    "订单金额超出字段允许范围");
        }

        if (supply.getStock() == null
                || supply.getStock().compareTo(request.quantity) < 0) {
            throw OrderBusinessException.supplyStockInsufficient();
        }
        if (virtualOrderMapper.deductStock(supply.getId(), request.quantity) != 1) {
            throw OrderBusinessException.supplyStockInsufficient();
        }

        VirtualOrder order = new VirtualOrder();
        order.setOrderNo(orderNo);
        order.setSupplyInfoId(supply.getId());
        order.setBuyerId(buyer.getId());
        order.setFarmerId(supply.getFarmerId());
        order.setOrderAmount(subtotal);
        order.setOrderStatus(ORDER_STATUS_PENDING_CONFIRM);
        order.setPayStatus(PAY_STATUS_UNPAID);
        order.setPayMethod(PAY_METHOD_SIMULATED);
        order.setPayTime(null);
        order.setContactName(request.contactName);
        order.setContactPhone(request.contactPhone);
        order.setShippingAddress(request.shippingAddress);
        order.setShipTime(null);
        order.setReceiveTime(null);
        if (virtualOrderMapper.insert(order) != 1 || order.getId() == null) {
            throw new IllegalStateException("订单主表插入失败");
        }

        VirtualOrderItem item = new VirtualOrderItem();
        item.setOrderId(order.getId());
        item.setSupplyInfoId(supply.getId());
        item.setProductName(supply.getProductName());
        item.setProductPrice(unitPrice);
        item.setQuantity(request.quantity);
        item.setUnit(supply.getUnit());
        item.setSubtotal(subtotal);
        if (virtualOrderItemMapper.insert(item) != 1 || item.getId() == null) {
            throw new IllegalStateException("订单明细插入失败");
        }

        VirtualOrder savedOrder = virtualOrderMapper.selectById(order.getId());
        VirtualOrderItem savedItem = virtualOrderItemMapper.selectByOrderId(order.getId());
        if (savedOrder == null || savedItem == null) {
            throw new IllegalStateException("订单创建后回读失败");
        }
        return OrderCreateResult.created(OrderDetailResponse.from(savedOrder, savedItem));
    }

    private boolean isSupplyAvailable(OrderSupplySnapshot supply) {
        return Integer.valueOf(AUDIT_APPROVED).equals(supply.getAuditStatus())
                && Integer.valueOf(SHELF_ON).equals(supply.getShelfStatus())
                && Integer.valueOf(ROLE_FARMER).equals(supply.getFarmerRole())
                && Integer.valueOf(STATUS_ENABLED).equals(supply.getFarmerStatus())
                && supply.getFarmerId() != null
                && supply.getPrice() != null
                && supply.getPrice().signum() > 0;
    }

    private OrderDetailResponse loadReplay(VirtualOrder existing, NormalizedOrderRequest request) {
        VirtualOrderItem item = virtualOrderItemMapper.selectByOrderId(existing.getId());
        if (item == null) {
            throw new IllegalStateException("已有订单缺少唯一明细");
        }
        if (!matchesReplay(existing, item, request)) {
            throw OrderBusinessException.conflict(
                    OrderBusinessException.CODE_IDEMPOTENCY_CONFLICT,
                    "相同 Idempotency-Key 对应的请求内容不一致");
        }
        return OrderDetailResponse.from(existing, item);
    }

    private boolean matchesReplay(VirtualOrder order, VirtualOrderItem item,
                                  NormalizedOrderRequest request) {
        return Objects.equals(request.buyerId, order.getBuyerId())
                && Objects.equals(request.supplyInfoId, order.getSupplyInfoId())
                && Objects.equals(request.contactName, order.getContactName())
                && Objects.equals(request.contactPhone, order.getContactPhone())
                && Objects.equals(request.shippingAddress, order.getShippingAddress())
                && Objects.equals(order.getSupplyInfoId(), item.getSupplyInfoId())
                && item.getQuantity() != null
                && request.quantity.compareTo(item.getQuantity()) == 0;
    }

    private static final class NormalizedOrderRequest {

        private final Long buyerId;

        private final Long supplyInfoId;

        private final BigDecimal quantity;

        private final String contactName;

        private final String contactPhone;

        private final String shippingAddress;

        private NormalizedOrderRequest(Long buyerId, Long supplyInfoId, BigDecimal quantity,
                                       String contactName, String contactPhone,
                                       String shippingAddress) {
            this.buyerId = buyerId;
            this.supplyInfoId = supplyInfoId;
            this.quantity = quantity;
            this.contactName = contactName;
            this.contactPhone = contactPhone;
            this.shippingAddress = shippingAddress;
        }
    }

    private static final class PageBounds {

        private final int page;

        private final int pageSize;

        private final long offset;

        private PageBounds(int page, int pageSize, long offset) {
            this.page = page;
            this.pageSize = pageSize;
            this.offset = offset;
        }
    }

    private static final class AdminDateRange {

        private final LocalDateTime startTime;

        private final LocalDateTime endTimeExclusive;

        private AdminDateRange(LocalDateTime startTime, LocalDateTime endTimeExclusive) {
            this.startTime = startTime;
            this.endTimeExclusive = endTimeExclusive;
        }
    }
}
