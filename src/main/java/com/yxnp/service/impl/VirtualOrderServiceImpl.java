package com.yxnp.service.impl;

import com.yxnp.dto.OrderCreateRequest;
import com.yxnp.dto.OrderCreateResult;
import com.yxnp.dto.OrderDetailResponse;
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
import java.util.Locale;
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

    private static final int STATUS_ENABLED = 1;

    private static final int AUDIT_APPROVED = 1;

    private static final int SHELF_ON = 1;

    private static final int ORDER_STATUS_PENDING_CONFIRM = 0;

    private static final int PAY_STATUS_UNPAID = 0;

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

    private SysUser requireActiveBuyer(Long currentUserId) {
        if (currentUserId == null) {
            throw OrderBusinessException.unauthorized();
        }
        SysUser buyer = sysUserMapper.selectCurrentUserById(currentUserId);
        if (buyer == null) {
            throw OrderBusinessException.unauthorized();
        }
        if (!Integer.valueOf(STATUS_ENABLED).equals(buyer.getStatus())) {
            throw OrderBusinessException.accountDisabled();
        }
        if (!Integer.valueOf(ROLE_BUYER).equals(buyer.getRole())) {
            throw OrderBusinessException.forbiddenRole();
        }
        return buyer;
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
}
