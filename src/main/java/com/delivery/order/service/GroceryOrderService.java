package com.delivery.order.service;

import com.delivery.common.exception.ApiException;
import com.delivery.common.exception.ErrorCode;
import com.delivery.common.util.Geo;
import com.delivery.config.GroceryCheckoutProperties;
import com.delivery.customer.model.Customer;
import com.delivery.customer.model.CustomerAddress;
import com.delivery.customer.service.CustomerService;
import com.delivery.dispatch.service.RiderAvailabilityService;
import com.delivery.grocery.model.GroceryProduct;
import com.delivery.grocery.repository.GroceryProductRepository;
import com.delivery.grocery.service.GroceryListing;
import com.delivery.grocery.service.GroceryStorefrontService;
import com.delivery.merchant.model.FulfilmentCenter;
import com.delivery.notification.OrderNotificationPublisher;

import com.delivery.order.dto.CheckoutRequest;
import com.delivery.order.dto.CheckoutResponse;
import com.delivery.order.dto.GroceryOrderResponse;
import com.delivery.order.dto.GroceryOrderSummaryResponse;
import com.delivery.order.model.CancelledBy;
import com.delivery.order.model.GroceryCart;
import com.delivery.order.model.GroceryCartItem;
import com.delivery.order.model.GroceryOrder;
import com.delivery.order.model.GroceryOrderItem;
import com.delivery.order.model.GroceryOrderStatus;
import com.delivery.order.model.OrderPaymentStatus;
import com.delivery.order.model.PaymentMethod;
import com.delivery.order.repository.GroceryCartRepository;
import com.delivery.order.repository.GroceryOrderRepository;
import com.delivery.payment.dto.RazorpayCheckoutResponse;
import com.delivery.payment.model.Payment;
import com.delivery.payment.model.PaymentStatus;
import com.delivery.payment.service.PaymentService;
import com.delivery.user.dto.PageResponse;
import com.delivery.user.model.User;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.security.SecureRandom;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Grocery orders of the signed-in customer: checkout of the cart (stock is reserved at once), order history and
 * cancellation (stock released, online payments refunded via Razorpay).
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class GroceryOrderService {

    private static final String ORDER_NUMBER_ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";
    private static final DateTimeFormatter ORDER_NUMBER_DATE = DateTimeFormatter.ofPattern("yyMMdd");
    private static final int MAX_STOCK = 1_000_000;

    private final SecureRandom random = new SecureRandom();

    private final CustomerService customerService;
    private final DeliveryAddressResolver deliveryAddresses;
    private final GroceryCartRepository cartRepository;
    private final GroceryOrderRepository orderRepository;
    private final GroceryProductRepository productRepository;
    private final PaymentService paymentService;
    private final GroceryPricing pricing;
    private final GroceryCheckoutProperties properties;
    private final RiderAvailabilityService riderAvailability;
    private final OrderNotificationPublisher notifications;


    // ---------------------------------------------------------------- checkout

    /**
     * Places an order for the whole cart: validates store hours, delivery address, availability and minimum order
     * value, reserves the stock, snapshots prices and empties the cart. ONLINE orders wait for the Razorpay
     * payment ({@code PAYMENT_PENDING}); CASH_ON_DELIVERY orders are {@code PLACED} immediately. Any failure
     * (including Razorpay being unreachable) rolls everything back.
     */
    @Transactional
    public CheckoutResponse checkout(UUID userId, CheckoutRequest request) {
        Customer customer = customerService.lockMyCustomer(userId);
        GroceryCart cart = cartRepository.findBareByCustomerId(customer.getId())
                .orElseThrow(() -> new ApiException(ErrorCode.CART_EMPTY));
        List<GroceryCartItem> cartItems = cartRepository.findItems(cart.getId());
        FulfilmentCenter center = cart.getCenter();
        if (cartItems.isEmpty() || center == null) {
            throw new ApiException(ErrorCode.CART_EMPTY);
        }
        if (!center.isOpenAt(LocalTime.now(GroceryStorefrontService.ZONE))) {
            throw new ApiException(ErrorCode.STORE_CLOSED);
        }
        CustomerAddress address = deliveryAddresses.resolve(customer, request);
        requireServiceable(center, address);

        Map<UUID, Integer> quantities = new LinkedHashMap<>();
        cartItems.forEach(i -> quantities.put(i.getProduct().getId(), i.getQuantity()));
        Map<UUID, GroceryProduct> products = productRepository.lockByIds(quantities.keySet()).stream()
                .collect(Collectors.toMap(GroceryProduct::getId, Function.identity()));
        requireAvailable(center, quantities, products);

        GroceryOrder order = new GroceryOrder();
        BigDecimal itemTotal = BigDecimal.ZERO;
        BigDecimal mrpTotal = BigDecimal.ZERO;
        int units = 0;
        for (Map.Entry<UUID, Integer> entry : quantities.entrySet()) {
            GroceryProduct p = products.get(entry.getKey());
            int quantity = entry.getValue();
            BigDecimal mrp = p.getMrp() != null ? p.getMrp() : p.getPrice();
            GroceryOrderItem item = new GroceryOrderItem();
            item.setProductId(p.getId());
            item.setSku(p.getSku());
            item.setProductName(p.getName());
            item.setBrand(p.getBrand());
            item.setPackSize(p.packSize());
            item.setImageUrl(p.getImageUrl());
            item.setUnitPrice(p.getPrice());
            item.setUnitMrp(mrp);
            item.setQuantity(quantity);
            item.setLineTotal(GroceryPricing.money(p.getPrice().multiply(BigDecimal.valueOf(quantity))));
            order.addItem(item);
            itemTotal = itemTotal.add(item.getLineTotal());
            mrpTotal = mrpTotal.add(mrp.multiply(BigDecimal.valueOf(quantity)));
            units += quantity;
            p.setStockQuantity(p.getStockQuantity() - quantity);
        }
        if (!pricing.meetsMinimum(itemTotal)) {
            throw new ApiException(ErrorCode.MIN_ORDER_VALUE_NOT_MET, "Add items worth "
                    + GroceryPricing.rupees(properties.minOrderValue().subtract(itemTotal))
                    + " more to place the order (minimum order " + GroceryPricing.rupees(properties.minOrderValue()) + ").");
        }
        GroceryPricing.Bill bill = pricing.bill(itemTotal, mrpTotal);

        Instant now = Instant.now();
        User user = customer.getUser();
        order.setOrderNumber(newOrderNumber());
        order.setDeliveryOtp(String.format("%04d", random.nextInt(10_000)));
        order.setDeliveryDistanceKm(BigDecimal.valueOf(Geo.distanceKm(
                        center.getLatitude().doubleValue(), center.getLongitude().doubleValue(),
                        address.getLatitude().doubleValue(), address.getLongitude().doubleValue()))
                .setScale(2, RoundingMode.HALF_UP));
        order.setCustomer(customer);
        order.setCenter(center);
        order.setPaymentMethod(request.paymentMethod());
        order.setPaymentStatus(OrderPaymentStatus.PENDING);
        if (request.paymentMethod() == PaymentMethod.ONLINE) {
            order.setStatus(GroceryOrderStatus.PAYMENT_PENDING);
            order.setPaymentExpiresAt(now.plus(properties.paymentTimeout()));
        } else {
            order.setStatus(GroceryOrderStatus.PLACED);
            order.setPlacedAt(now);
        }
        order.setItemCount(units);
        order.setItemTotal(bill.itemTotal());
        order.setMrpTotal(bill.mrpTotal());
        order.setDeliveryFee(bill.deliveryFee());
        order.setHandlingFee(bill.handlingFee());
        order.setTotalAmount(bill.grandTotal());
        order.setDeliveryName(user.getFullName());
        order.setDeliveryPhone(user.getPhone());
        order.setAddressLine1(address.getAddressLine1());
        order.setAddressLine2(address.getAddressLine2());
        order.setLandmark(address.getLandmark());
        order.setCity(address.getCity());
        order.setState(address.getState());
        order.setPostalCode(address.getPostalCode());
        order.setLatitude(address.getLatitude());
        order.setLongitude(address.getLongitude());
        order.setCustomerNote(request.customerNote() == null || request.customerNote().isBlank()
                ? null : request.customerNote().trim());
        order = orderRepository.saveAndFlush(order);

        cartRepository.deleteItems(cart.getId());
        cart.setCenter(null);

        RazorpayCheckoutResponse payment = order.getPaymentMethod() == PaymentMethod.ONLINE
                ? paymentService.openCheckout(order) : null;
        notifications.statusChanged(order);
        log.info("Grocery order created: orderId={} number={} customerId={} centerId={} method={} total={}",
                order.getId(), order.getOrderNumber(), customer.getId(), center.getId(), order.getPaymentMethod(),
                order.getTotalAmount());
        return new CheckoutResponse(GroceryOrderResponse.from(order), payment);
    }

    // ---------------------------------------------------------------- history

    /** Newest first, optionally only one status. */
    @Transactional
    public PageResponse<GroceryOrderSummaryResponse> list(UUID userId, GroceryOrderStatus status, Pageable pageable) {
        Customer customer = customerService.getMyCustomer(userId);
        Pageable page = PageRequest.of(pageable.getPageNumber(), pageable.getPageSize(),
                Sort.by(Sort.Direction.DESC, "createdAt").and(Sort.by("id")));
        Page<GroceryOrder> orders = status == null
                ? orderRepository.findByCustomerId(customer.getId(), page)
                : orderRepository.findByCustomerIdAndStatus(customer.getId(), status, page);
        return PageResponse.from(orders.map(GroceryOrderSummaryResponse::from));
    }

    @Transactional
    public GroceryOrderResponse get(UUID userId, UUID orderId) {
        Customer customer = customerService.getMyCustomer(userId);
        return GroceryOrderResponse.from(orderRepository.findByIdAndCustomerId(orderId, customer.getId())
                .orElseThrow(() -> new ApiException(ErrorCode.ORDER_NOT_FOUND)));
    }

    // ---------------------------------------------------------------- cancellation

    /** Customers can cancel until the store accepts the order; paid amounts are refunded. */
    @Transactional
    public GroceryOrderResponse cancelByCustomer(UUID userId, UUID orderId, String reason) {
        GroceryOrder order = lockOwnOrder(userId, orderId);
        if (!order.getStatus().isCustomerCancellable()) {
            throw new ApiException(ErrorCode.ORDER_NOT_CANCELLABLE);
        }
        cancel(order, CancelledBy.CUSTOMER, reason == null || reason.isBlank() ? "Cancelled by customer" : reason.trim());
        return GroceryOrderResponse.from(order);
    }

    /** Cancels a locked order: releases the reserved stock, voids open payments and refunds a captured one. */
    @Transactional(propagation = Propagation.MANDATORY)
    public void cancel(GroceryOrder order, CancelledBy cancelledBy, String reason) {
        order.setStatus(GroceryOrderStatus.CANCELLED);
        order.setCancelledBy(cancelledBy);
        order.setCancelReason(truncate(reason));
        order.setCancelledAt(Instant.now());
        releaseStock(order);
        settleUnfulfilledPayment(order, reason);
        orderRepository.flush();
        if (order.getDeliveryPerson() != null) {
            riderAvailability.refresh(order.getDeliveryPerson().getId());
        }
        notifications.statusChanged(order);
        log.info("Grocery order cancelled: orderId={} by={} paymentStatus={}", order.getId(), cancelledBy,
                order.getPaymentStatus());
    }

    /**
     * Marks a picked-up order as not deliverable (customer unreachable, refused, ...). The goods go back to the
     * store (stock is not restocked automatically); an online payment is refunded.
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public void failDelivery(GroceryOrder order, String reason) {
        order.setStatus(GroceryOrderStatus.DELIVERY_FAILED);
        order.setDeliveryFailureReason(truncate(reason));
        settleUnfulfilledPayment(order, reason);
        orderRepository.flush();
        notifications.statusChanged(order);
        log.info("Grocery delivery failed: orderId={} paymentStatus={}", order.getId(), order.getPaymentStatus());
    }

    /** Voids open payments; refunds a captured payment (REFUND_PENDING when Razorpay rejects); COD becomes VOID. */
    private void settleUnfulfilledPayment(GroceryOrder order, String reason) {
        paymentService.cancelOpen(order);
        if (order.getPaymentStatus() == OrderPaymentStatus.PAID) {
            Payment paid = paymentService.paymentsOf(order).stream()
                    .filter(p -> p.getStatus() == PaymentStatus.PAID)
                    .findFirst()
                    .orElse(null);
            boolean refunded = paid != null && paymentService.refund(paid, reason);
            order.setPaymentStatus(refunded ? OrderPaymentStatus.REFUNDED : OrderPaymentStatus.REFUND_PENDING);
        } else {
            order.setPaymentStatus(OrderPaymentStatus.VOID);
        }
    }

    private static String truncate(String reason) {
        return reason.length() > 300 ? reason.substring(0, 300) : reason;
    }

    /** Row-locked order of the signed-in customer (404 for other customers' orders). */
    @Transactional(propagation = Propagation.MANDATORY)
    public GroceryOrder lockOwnOrder(UUID userId, UUID orderId) {
        Customer customer = customerService.getMyCustomer(userId);
        return orderRepository.findByIdAndCustomerIdForUpdate(orderId, customer.getId())
                .orElseThrow(() -> new ApiException(ErrorCode.ORDER_NOT_FOUND));
    }

    // ---------------------------------------------------------------- helpers

    private void releaseStock(GroceryOrder order) {
        Map<UUID, Integer> quantities = order.getItems().stream()
                .filter(i -> i.getProductId() != null)
                .collect(Collectors.toMap(GroceryOrderItem::getProductId, GroceryOrderItem::getQuantity, Integer::sum));
        if (quantities.isEmpty()) {
            return;
        }
        for (GroceryProduct product : productRepository.lockByIds(quantities.keySet())) {
            product.setStockQuantity(Math.min(MAX_STOCK, product.getStockQuantity() + quantities.get(product.getId())));
        }
    }

    private static void requireServiceable(FulfilmentCenter center, CustomerAddress address) {
        if (address.getLatitude() == null || address.getLongitude() == null) {
            throw new ApiException(ErrorCode.ADDRESS_NOT_SERVICEABLE,
                    "Add the map location (latitude / longitude) to this address to order groceries.");
        }
        double distanceKm = Geo.distanceKm(address.getLatitude().doubleValue(), address.getLongitude().doubleValue(),
                center.getLatitude().doubleValue(), center.getLongitude().doubleValue());
        if (distanceKm > center.getServiceRadiusKm().doubleValue()) {
            throw new ApiException(ErrorCode.ADDRESS_NOT_SERVICEABLE);
        }
    }

    private static void requireAvailable(FulfilmentCenter center, Map<UUID, Integer> quantities,
                                         Map<UUID, GroceryProduct> products) {
        List<String> problems = new ArrayList<>();
        for (Map.Entry<UUID, Integer> entry : quantities.entrySet()) {
            GroceryProduct p = products.get(entry.getKey());
            if (p == null || !Objects.equals(p.getCenter().getId(), center.getId()) || !GroceryListing.isListed(p)) {
                problems.add((p == null ? "A product" : p.getName()) + " is no longer available");
            } else if (entry.getValue() > p.maxOrderQuantity()) {
                problems.add(p.getStockQuantity() == 0 ? p.getName() + " is out of stock"
                        : "only " + p.maxOrderQuantity() + " unit(s) of " + p.getName() + " can be ordered");
            }
        }
        if (!problems.isEmpty()) {
            throw new ApiException(ErrorCode.CART_ITEMS_UNAVAILABLE, String.join("; ", problems) + ".");
        }
    }

    /** e.g. G261223-K7M2QX (date in IST + 6 random characters). */
    private String newOrderNumber() {
        StringBuilder sb = new StringBuilder("G")
                .append(LocalDate.now(GroceryStorefrontService.ZONE).format(ORDER_NUMBER_DATE)).append('-');
        for (int i = 0; i < 6; i++) {
            sb.append(ORDER_NUMBER_ALPHABET.charAt(random.nextInt(ORDER_NUMBER_ALPHABET.length())));
        }
        return sb.toString();
    }
}



