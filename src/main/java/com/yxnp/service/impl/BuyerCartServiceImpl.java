package com.yxnp.service.impl;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.yxnp.dto.BuyerCartItemResponse;
import com.yxnp.dto.BuyerCartResponse;
import com.yxnp.dto.CartCheckoutItemResult;
import com.yxnp.dto.CartCheckoutRequest;
import com.yxnp.dto.CartCheckoutResponse;
import com.yxnp.dto.CartItemAddRequest;
import com.yxnp.dto.CartItemUpdateRequest;
import com.yxnp.dto.OrderCreateRequest;
import com.yxnp.dto.OrderCreateResult;
import com.yxnp.dto.OrderDetailResponse;
import com.yxnp.dto.SupplyInfoResponse;
import com.yxnp.entity.CartCheckoutRecord;
import com.yxnp.entity.SysUser;
import com.yxnp.entity.VirtualOrder;
import com.yxnp.entity.VirtualOrderItem;
import com.yxnp.exception.OrderBusinessException;
import com.yxnp.exception.SupplyInfoBusinessException;
import com.yxnp.mapper.CartCheckoutRecordMapper;
import com.yxnp.mapper.SupplyInfoMapper;
import com.yxnp.mapper.SysUserMapper;
import com.yxnp.mapper.VirtualOrderItemMapper;
import com.yxnp.mapper.VirtualOrderMapper;
import com.yxnp.service.BuyerCartService;
import com.yxnp.service.VirtualOrderService;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.regex.Pattern;
import javax.servlet.http.HttpSession;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;

/**
 * 购物车只保存在当前采购商 Session 中，键为 supplyInfoId，值为购买数量。
 * 商品名称、当前价格和可购买状态每次查询时从数据库重新读取。
 */
@Service
public class BuyerCartServiceImpl implements BuyerCartService {

    static final String CART_ATTRIBUTE_PREFIX = "YXNP_BUYER_CART_";

    private static final int ROLE_BUYER = 2;

    private static final int STATUS_ENABLED = 1;

    private static final int MAX_QUANTITY = 99999999;

    private static final int MAX_CONTACT_NAME_LENGTH = 50;

    private static final int MAX_CONTACT_PHONE_LENGTH = 20;

    private static final int MAX_ADDRESS_LENGTH = 255;

    private static final Pattern UUID_PATTERN = Pattern.compile(
            "^[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}$");

    private final SupplyInfoMapper supplyInfoMapper;

    private final SysUserMapper sysUserMapper;

    private final VirtualOrderService virtualOrderService;

    private final CartCheckoutRecordMapper cartCheckoutRecordMapper;

    private final ObjectMapper objectMapper;

    private final VirtualOrderMapper virtualOrderMapper;

    private final VirtualOrderItemMapper virtualOrderItemMapper;

    public BuyerCartServiceImpl(SupplyInfoMapper supplyInfoMapper, SysUserMapper sysUserMapper,
                                VirtualOrderService virtualOrderService,
                                CartCheckoutRecordMapper cartCheckoutRecordMapper,
                                ObjectMapper objectMapper,
                                VirtualOrderMapper virtualOrderMapper,
                                VirtualOrderItemMapper virtualOrderItemMapper) {
        this.supplyInfoMapper = supplyInfoMapper;
        this.sysUserMapper = sysUserMapper;
        this.virtualOrderService = virtualOrderService;
        this.cartCheckoutRecordMapper = cartCheckoutRecordMapper;
        this.objectMapper = objectMapper;
        this.virtualOrderMapper = virtualOrderMapper;
        this.virtualOrderItemMapper = virtualOrderItemMapper;
    }

    @Override
    public BuyerCartResponse getCart(Long currentUserId, HttpSession session) {
        requireActiveBuyer(currentUserId);
        synchronized (session) {
            return buildCart(getOrCreateCart(session, currentUserId));
        }
    }

    @Override
    public BuyerCartResponse addItem(Long currentUserId, HttpSession session,
                                      CartItemAddRequest request) {
        requireActiveBuyer(currentUserId);
        if (request == null) {
            throw SupplyInfoBusinessException.invalidRequest("请求体不能为空");
        }
        Long supplyId = request.getSupplyInfoId();
        validateSupplyId(supplyId);
        int quantity = validateQuantity(request.getQuantity());
        synchronized (session) {
            SupplyInfoResponse visible = supplyInfoMapper.selectBuyerSupplyById(supplyId);
            if (visible == null) {
                throw SupplyInfoBusinessException.supplyNotFound();
            }
            LinkedHashMap<Long, Integer> cart = getOrCreateCart(session, currentUserId);
            long merged = (long) cart.getOrDefault(supplyId, 0) + quantity;
            if (merged > MAX_QUANTITY) {
                throw SupplyInfoBusinessException.invalidRequest("购买数量超出允许范围");
            }
            requireStockSufficient(visible, merged);
            cart.put(supplyId, (int) merged);
            return buildCart(cart);
        }
    }

    @Override
    public BuyerCartResponse updateItemQuantity(Long currentUserId, HttpSession session,
                                                Long supplyId, CartItemUpdateRequest request) {
        requireActiveBuyer(currentUserId);
        validateSupplyId(supplyId);
        if (request == null) {
            throw SupplyInfoBusinessException.invalidRequest("请求体不能为空");
        }
        int quantity = validateQuantity(request.getQuantity());
        synchronized (session) {
            SupplyInfoResponse visible = supplyInfoMapper.selectBuyerSupplyById(supplyId);
            if (visible == null) {
                throw SupplyInfoBusinessException.supplyNotFound();
            }
            LinkedHashMap<Long, Integer> cart = getOrCreateCart(session, currentUserId);
            if (!cart.containsKey(supplyId)) {
                throw SupplyInfoBusinessException.cartItemNotFound();
            }
            requireStockSufficient(visible, quantity);
            cart.put(supplyId, quantity);
            return buildCart(cart);
        }
    }

    @Override
    public BuyerCartResponse removeItem(Long currentUserId, HttpSession session, Long supplyId) {
        requireActiveBuyer(currentUserId);
        validateSupplyId(supplyId);
        synchronized (session) {
            LinkedHashMap<Long, Integer> cart = getOrCreateCart(session, currentUserId);
            cart.remove(supplyId);
            return buildCart(cart);
        }
    }

    @Override
    public BuyerCartResponse clearCart(Long currentUserId, HttpSession session) {
        requireActiveBuyer(currentUserId);
        synchronized (session) {
            LinkedHashMap<Long, Integer> cart = getOrCreateCart(session, currentUserId);
            cart.clear();
            return buildCart(cart);
        }
    }

    @Override
    public CartCheckoutResponse checkout(Long currentUserId, HttpSession session,
                                         String idempotencyKey, CartCheckoutRequest request) {
        requireActiveBuyer(currentUserId);
        String normalizedKey = normalizeIdempotencyKey(idempotencyKey);
        if (request == null) {
            throw SupplyInfoBusinessException.invalidRequest("请求体不能为空");
        }
        String contactName = requireText(request.getContactName(), "联系人姓名",
                MAX_CONTACT_NAME_LENGTH);
        String contactPhone = requireText(request.getContactPhone(), "联系电话",
                MAX_CONTACT_PHONE_LENGTH);
        String shippingAddress = requireText(request.getShippingAddress(), "收货地址",
                MAX_ADDRESS_LENGTH);

        synchronized (session) {
            CartCheckoutRecord record = cartCheckoutRecordMapper.selectByBuyerAndKey(
                    currentUserId, normalizedKey);
            if (record != null) {
                return handleExistingCheckout(record, currentUserId, session,
                        contactName, contactPhone, shippingAddress);
            }
            LinkedHashMap<Long, Integer> cart = getOrCreateCart(session, currentUserId);
            String requestJson = buildRequestSnapshot(currentUserId, contactName, contactPhone,
                    shippingAddress, cart);
            CartCheckoutRecord fresh = new CartCheckoutRecord();
            fresh.setBuyerId(currentUserId);
            fresh.setIdempotencyKey(normalizedKey);
            fresh.setRequestFingerprint(sha256Hex(requestJson));
            fresh.setRequestJson(requestJson);
            fresh.setStatus(CartCheckoutRecord.STATUS_PROCESSING);
            fresh.setProcessingToken(UUID.randomUUID().toString());
            try {
                int inserted = cartCheckoutRecordMapper.insert(fresh);
                if (inserted != 1 || fresh.getId() == null) {
                    throw new IllegalStateException("购物车结算幂等记录插入失败");
                }
            } catch (DuplicateKeyException ex) {
                CartCheckoutRecord concurrent = cartCheckoutRecordMapper.selectByBuyerAndKey(
                        currentUserId, normalizedKey);
                if (concurrent == null) {
                    throw new IllegalStateException("幂等记录插入冲突后查询不到已有记录");
                }
                return handleExistingCheckout(concurrent, currentUserId, session,
                        contactName, contactPhone, shippingAddress);
            }
            return processCheckoutRecord(fresh, currentUserId, session);
        }
    }

    private CartCheckoutResponse handleExistingCheckout(CartCheckoutRecord record,
                                                        Long currentUserId, HttpSession session,
                                                        String contactName, String contactPhone,
                                                        String shippingAddress) {
        verifyRequestFingerprint(record);
        JsonNode snapshot = readRequestSnapshot(record.getRequestJson());
        if (!buyerMatches(record, snapshot, currentUserId)) {
            throw new IllegalStateException("购物车结算幂等记录的采购商信息不一致");
        }
        if (!contactMatches(snapshot, contactName, contactPhone, shippingAddress)) {
            throw idempotencyConflict();
        }
        Integer status = record.getStatus();
        if (Integer.valueOf(CartCheckoutRecord.STATUS_COMPLETED).equals(status)) {
            CartCheckoutResponse stored = readStoredResult(record);
            LinkedHashMap<Long, Integer> expected = snapshotItems(snapshot);
            for (CartCheckoutItemResult item : stored.getResults()) {
                if (item.isSuccess()) {
                    Integer originalQuantity = expected.get(item.getSupplyId());
                    if (originalQuantity == null || item.getQuantity() == null
                            || originalQuantity.intValue() != item.getQuantity().intValue()) {
                        throw new IllegalStateException("购物车结算幂等记录结果与请求快照不一致");
                    }
                    expected.remove(item.getSupplyId());
                }
            }
            if (!expected.equals(getOrCreateCart(session, currentUserId))) {
                throw idempotencyConflict();
            }
            return stored;
        }
        if (Integer.valueOf(CartCheckoutRecord.STATUS_PROCESSING).equals(status)) {
            ensureProcessingRequestConsistent(record, snapshot, currentUserId, session);
            String newToken = UUID.randomUUID().toString();
            if (cartCheckoutRecordMapper.claimStale(record.getId(), newToken) == 1) {
                record.setProcessingToken(newToken);
                return processCheckoutRecord(record, currentUserId, session);
            }
            CartCheckoutRecord latest = cartCheckoutRecordMapper.selectByBuyerAndKey(
                    currentUserId, record.getIdempotencyKey());
            if (latest != null && Integer.valueOf(CartCheckoutRecord.STATUS_COMPLETED)
                    .equals(latest.getStatus())) {
                return handleExistingCheckout(latest, currentUserId, session,
                        contactName, contactPhone, shippingAddress);
            }
            throw checkoutInProgress();
        }
        throw new IllegalStateException("未知的购物车结算记录状态");
    }

    private void verifyRequestFingerprint(CartCheckoutRecord record) {
        String requestJson = record.getRequestJson();
        String fingerprint = record.getRequestFingerprint();
        if (requestJson == null || fingerprint == null
                || !fingerprint.equals(sha256Hex(requestJson))) {
            throw new IllegalStateException("购物车结算幂等记录请求快照与指纹不一致");
        }
    }

    private boolean buyerMatches(CartCheckoutRecord record, JsonNode snapshot,
                                 Long currentUserId) {
        JsonNode buyerNode = snapshot.path("buyerId");
        return currentUserId != null
                && currentUserId.equals(record.getBuyerId())
                && buyerNode.isIntegralNumber()
                && buyerNode.asLong() == currentUserId.longValue();
    }

    private void ensureProcessingRequestConsistent(CartCheckoutRecord record, JsonNode snapshot,
                                                   Long currentUserId, HttpSession session) {
        LinkedHashMap<Long, Integer> snapshotItems = snapshotItems(snapshot);
        LinkedHashMap<Long, Integer> currentCart = getOrCreateCart(session, currentUserId);
        for (Map.Entry<Long, Integer> entry : currentCart.entrySet()) {
            Integer snapshotQuantity = snapshotItems.get(entry.getKey());
            if (snapshotQuantity == null || entry.getValue() == null
                    || snapshotQuantity.intValue() != entry.getValue().intValue()) {
                throw idempotencyConflict();
            }
        }
        for (Map.Entry<Long, Integer> entry : snapshotItems.entrySet()) {
            if (currentCart.containsKey(entry.getKey())) {
                continue;
            }
            if (!hasMatchingOrder(record, snapshot, currentUserId,
                    entry.getKey(), entry.getValue().intValue())) {
                throw idempotencyConflict();
            }
        }
    }

    private boolean hasMatchingOrder(CartCheckoutRecord record, JsonNode snapshot,
                                     Long currentUserId, Long supplyId, int quantity) {
        String itemKey = deriveItemIdempotencyKey(record.getIdempotencyKey(), supplyId);
        String orderNo = VirtualOrderServiceImpl.buildOrderNumber(currentUserId, itemKey);
        VirtualOrder order = virtualOrderMapper.selectByOrderNo(orderNo);
        if (order == null
                || !Objects.equals(order.getBuyerId(), currentUserId)
                || !Objects.equals(order.getSupplyInfoId(), supplyId)
                || !Objects.equals(order.getContactName(), snapshot.path("contactName").asText())
                || !Objects.equals(order.getContactPhone(), snapshot.path("contactPhone").asText())
                || !Objects.equals(order.getShippingAddress(),
                        snapshot.path("shippingAddress").asText())) {
            return false;
        }
        VirtualOrderItem item = virtualOrderItemMapper.selectByOrderId(order.getId());
        return item != null
                && Objects.equals(item.getSupplyInfoId(), supplyId)
                && item.getQuantity() != null
                && item.getQuantity().compareTo(BigDecimal.valueOf(quantity)) == 0;
    }

    private CartCheckoutResponse processCheckoutRecord(CartCheckoutRecord record, Long currentUserId,
                                                        HttpSession session) {
        JsonNode snapshot = readRequestSnapshot(record.getRequestJson());
        String contactName = snapshot.path("contactName").asText();
        String contactPhone = snapshot.path("contactPhone").asText();
        String shippingAddress = snapshot.path("shippingAddress").asText();
        List<CartCheckoutItemResult> results = new ArrayList<CartCheckoutItemResult>();
        int successCount = 0;
        int failureCount = 0;

        for (JsonNode item : snapshot.path("items")) {
            long supplyIdValue = item.path("supplyId").asLong();
            int quantity = item.path("quantity").asInt();
            Long supplyId = Long.valueOf(supplyIdValue);
            if (cartCheckoutRecordMapper.touchProcessing(record.getId(),
                    record.getProcessingToken()) != 1) {
                throw processingTokenLost();
            }
            SupplyInfoResponse visible = supplyInfoMapper.selectBuyerSupplyById(supplyId);
            SupplyInfoResponse detail = visible == null
                    ? supplyInfoMapper.selectResponseById(supplyId) : visible;
            String productName = detail == null ? "商品已不存在" : detail.getProductName();
            if (visible == null) {
                results.add(CartCheckoutItemResult.failure(supplyId, productName, quantity,
                        "SUPPLY_NOT_AVAILABLE", "商品不存在或当前不可购买"));
                failureCount++;
                continue;
            }
            OrderCreateRequest orderRequest = new OrderCreateRequest(supplyId,
                    BigDecimal.valueOf(quantity), contactName, contactPhone, shippingAddress);
            OrderCreateResult created;
            try {
                created = virtualOrderService.createOrder(
                        currentUserId, deriveItemIdempotencyKey(record.getIdempotencyKey(), supplyId),
                        orderRequest);
            } catch (OrderBusinessException ex) {
                results.add(CartCheckoutItemResult.failure(supplyId, productName, quantity,
                        ex.getCode(), ex.getMessage()));
                failureCount++;
                continue;
            }
            OrderDetailResponse order = created.getOrder();
            results.add(CartCheckoutItemResult.success(supplyId, productName, quantity,
                    created.isReplayed(), order));
            if (cartCheckoutRecordMapper.touchProcessing(record.getId(),
                    record.getProcessingToken()) != 1) {
                throw processingTokenLost();
            }
            removeCartItemIfUnchanged(session, currentUserId, supplyId, quantity);
            successCount++;
        }

        CartCheckoutResponse response = new CartCheckoutResponse(results, successCount,
                failureCount, buildCart(getOrCreateCart(session, currentUserId)));
        String resultJson;
        try {
            resultJson = objectMapper.writeValueAsString(response);
        } catch (Exception ex) {
            throw new IllegalStateException("购物车结算结果序列化失败", ex);
        }
        int completed = cartCheckoutRecordMapper.complete(record.getId(),
                record.getProcessingToken(), resultJson);
        if (completed != 1) {
            CartCheckoutRecord latest = cartCheckoutRecordMapper.selectByBuyerAndKey(
                    currentUserId, record.getIdempotencyKey());
            if (latest != null && Integer.valueOf(CartCheckoutRecord.STATUS_COMPLETED)
                    .equals(latest.getStatus())) {
                return readStoredResult(latest);
            }
            throw processingTokenLost();
        }
        return response;
    }

    private void removeCartItemIfUnchanged(HttpSession session, Long currentUserId,
                                           Long supplyId, int quantity) {
        LinkedHashMap<Long, Integer> current = getOrCreateCart(session, currentUserId);
        Integer currentQuantity = current.get(supplyId);
        if (currentQuantity != null && currentQuantity.intValue() == quantity) {
            current.remove(supplyId);
        }
    }

    private String buildRequestSnapshot(Long buyerId, String contactName, String contactPhone,
                                        String shippingAddress, LinkedHashMap<Long, Integer> cart) {
        ObjectNode root = objectMapper.createObjectNode();
        root.put("buyerId", buyerId.longValue());
        root.put("contactName", contactName);
        root.put("contactPhone", contactPhone);
        root.put("shippingAddress", shippingAddress);
        ArrayNode items = root.putArray("items");
        List<Long> supplyIds = new ArrayList<Long>(cart.keySet());
        Collections.sort(supplyIds);
        for (Long supplyId : supplyIds) {
            ObjectNode item = items.addObject();
            item.put("supplyId", supplyId.longValue());
            item.put("quantity", cart.get(supplyId).intValue());
        }
        try {
            return objectMapper.writeValueAsString(root);
        } catch (Exception ex) {
            throw new IllegalStateException("购物车结算请求快照序列化失败", ex);
        }
    }

    private JsonNode readRequestSnapshot(String requestJson) {
        try {
            return objectMapper.readTree(requestJson);
        } catch (Exception ex) {
            throw new IllegalStateException("购物车结算请求快照读取失败", ex);
        }
    }

    private boolean contactMatches(JsonNode snapshot, String contactName, String contactPhone,
                                   String shippingAddress) {
        return contactName.equals(snapshot.path("contactName").asText())
                && contactPhone.equals(snapshot.path("contactPhone").asText())
                && shippingAddress.equals(snapshot.path("shippingAddress").asText());
    }

    private LinkedHashMap<Long, Integer> snapshotItems(JsonNode snapshot) {
        LinkedHashMap<Long, Integer> items = new LinkedHashMap<Long, Integer>();
        for (JsonNode item : snapshot.path("items")) {
            items.put(Long.valueOf(item.path("supplyId").asLong()),
                    Integer.valueOf(item.path("quantity").asInt()));
        }
        return items;
    }

    private CartCheckoutResponse readStoredResult(CartCheckoutRecord record) {
        try {
            return objectMapper.readValue(record.getCheckoutResult(), CartCheckoutResponse.class);
        } catch (Exception ex) {
            throw new IllegalStateException("购物车结算已完成结果读取失败", ex);
        }
    }

    private static String sha256Hex(String value) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256")
                    .digest(value.getBytes(StandardCharsets.UTF_8));
            StringBuilder builder = new StringBuilder(64);
            for (byte b : digest) {
                builder.append(Character.forDigit((b >>> 4) & 0x0F, 16))
                        .append(Character.forDigit(b & 0x0F, 16));
            }
            return builder.toString();
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("当前JDK不支持SHA-256", ex);
        }
    }

    private OrderBusinessException idempotencyConflict() {
        return OrderBusinessException.conflict(
                OrderBusinessException.CODE_IDEMPOTENCY_CONFLICT,
                "相同 Idempotency-Key 对应的结算请求内容不一致");
    }

    private OrderBusinessException checkoutInProgress() {
        return OrderBusinessException.conflict(
                OrderBusinessException.CODE_CHECKOUT_IN_PROGRESS,
                "该结算请求正在处理中，请稍后使用相同 Idempotency-Key 重试");
    }

    private OrderBusinessException processingTokenLost() {
        return OrderBusinessException.conflict(
                OrderBusinessException.CODE_CHECKOUT_IN_PROGRESS,
                "该结算请求已不再由当前请求处理，请使用相同 Idempotency-Key 稍后重试");
    }

    /**
     * 同一个购物车结算幂等键和同一个商品总是得到相同的 UUID 幂等键。
     * 超时重试使用同一个请求头即可复用现有订单幂等机制，不会重复创建订单。
     */
    static String deriveItemIdempotencyKey(String normalizedCheckoutKey, Long supplyId) {
        String seed = "yxnp-cart:" + normalizedCheckoutKey + ":" + supplyId;
        return UUID.nameUUIDFromBytes(seed.getBytes(StandardCharsets.UTF_8)).toString();
    }

    private BuyerCartResponse buildCart(LinkedHashMap<Long, Integer> cart) {
        List<BuyerCartItemResponse> items = new ArrayList<BuyerCartItemResponse>();
        BigDecimal totalAmount = BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
        for (Map.Entry<Long, Integer> entry : cart.entrySet()) {
            Long supplyId = entry.getKey();
            int quantity = entry.getValue();
            SupplyInfoResponse visible = supplyInfoMapper.selectBuyerSupplyById(supplyId);
            SupplyInfoResponse detail = visible == null
                    ? supplyInfoMapper.selectResponseById(supplyId) : visible;
            if (detail == null) {
                items.add(new BuyerCartItemResponse(supplyId, "商品已不存在", null,
                        null, null, null, null, null, quantity,
                        BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP), false,
                        "商品当前不可购买"));
                continue;
            }
            BigDecimal price = detail.getPrice() == null
                    ? BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP) : detail.getPrice();
            BigDecimal subtotal = price.multiply(BigDecimal.valueOf(quantity))
                    .setScale(2, RoundingMode.HALF_UP);
            boolean available = visible != null;
            String unavailableReason = available ? null : "商品当前不可购买";
            if (available && !hasSufficientStock(detail, quantity)) {
                available = false;
                unavailableReason = "库存不足，当前可购买数量不足";
            }
            if (available) {
                totalAmount = totalAmount.add(subtotal);
            }
            String farmerName = detail.getFarmerRealName();
            if (farmerName == null || farmerName.trim().isEmpty()) {
                farmerName = detail.getFarmerUsername();
            }
            items.add(new BuyerCartItemResponse(supplyId, detail.getProductName(),
                    detail.getCategoryName(), detail.getPrice(), detail.getUnit(),
                    detail.getOrigin(), detail.getImageUrl(), farmerName, quantity, subtotal,
                    available, unavailableReason));
        }
        return new BuyerCartResponse(items, totalAmount);
    }

    @SuppressWarnings("unchecked")
    private LinkedHashMap<Long, Integer> getOrCreateCart(HttpSession session, Long currentUserId) {
        String attribute = CART_ATTRIBUTE_PREFIX + currentUserId;
        Object value = session.getAttribute(attribute);
        if (value == null) {
            LinkedHashMap<Long, Integer> cart = new LinkedHashMap<Long, Integer>();
            session.setAttribute(attribute, cart);
            return cart;
        }
        if (!(value instanceof LinkedHashMap)) {
            throw new IllegalStateException("购物车会话数据异常");
        }
        return (LinkedHashMap<Long, Integer>) value;
    }

    private SysUser requireActiveBuyer(Long currentUserId) {
        if (currentUserId == null) {
            throw SupplyInfoBusinessException.unauthorized();
        }
        SysUser user = sysUserMapper.selectCurrentUserById(currentUserId);
        if (user == null) {
            throw SupplyInfoBusinessException.unauthorized();
        }
        if (!Integer.valueOf(STATUS_ENABLED).equals(user.getStatus())) {
            throw SupplyInfoBusinessException.accountDisabled();
        }
        if (!Integer.valueOf(ROLE_BUYER).equals(user.getRole())) {
            throw SupplyInfoBusinessException.forbiddenRole();
        }
        return user;
    }

    private void validateSupplyId(Long supplyId) {
        if (supplyId == null || supplyId.longValue() <= 0L) {
            throw SupplyInfoBusinessException.invalidRequest("供应信息ID必须为正整数");
        }
    }

    private int validateQuantity(Integer quantity) {
        if (quantity == null || quantity.intValue() <= 0) {
            throw SupplyInfoBusinessException.invalidRequest("购买数量必须大于0");
        }
        if (quantity.intValue() > MAX_QUANTITY) {
            throw SupplyInfoBusinessException.invalidRequest("购买数量超出允许范围");
        }
        return quantity.intValue();
    }

    private void requireStockSufficient(SupplyInfoResponse supply, long quantity) {
        if (!hasSufficientStock(supply, quantity)) {
            throw OrderBusinessException.supplyStockInsufficient();
        }
    }

    private boolean hasSufficientStock(SupplyInfoResponse supply, long quantity) {
        return supply != null && supply.getStock() != null
                && supply.getStock().compareTo(BigDecimal.valueOf(quantity)) >= 0;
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
            throw SupplyInfoBusinessException.invalidRequest(fieldName + "不能为空");
        }
        if (normalized.length() > maxLength) {
            throw SupplyInfoBusinessException.invalidRequest(
                    fieldName + "长度不能超过" + maxLength + "个字符");
        }
        return normalized;
    }
}
