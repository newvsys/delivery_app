package com.delivery.order.service;

import com.delivery.common.exception.ApiException;
import com.delivery.common.exception.ErrorCode;
import com.delivery.common.util.Geo;
import com.delivery.config.FoodCheckoutProperties;
import com.delivery.customer.model.Customer;
import com.delivery.customer.model.CustomerAddress;
import com.delivery.customer.service.CustomerService;
import com.delivery.dispatch.service.RiderAvailabilityService;
import com.delivery.menu.model.MenuItem;
import com.delivery.menu.service.CatalogService;
import com.delivery.merchant.model.FoodVendor;
import com.delivery.notification.OrderNotificationPublisher;
import com.delivery.order.dto.CheckoutRequest;
import com.delivery.order.dto.FoodCheckoutResponse;
import com.delivery.order.dto.FoodOrderResponse;
import com.delivery.order.dto.FoodOrderSummaryResponse;
import com.delivery.order.model.CancelledBy;
import com.delivery.order.model.FoodCart;
import com.delivery.order.model.FoodCartItem;
import com.delivery.order.model.FoodOrder;
import com.delivery.order.model.FoodOrderItem;
import com.delivery.order.model.FoodOrderStatus;
import com.delivery.order.model.OrderPaymentStatus;
import com.delivery.order.model.PaymentMethod;
import com.delivery.order.repository.FoodCartRepository;
import com.delivery.order.repository.FoodOrderRepository;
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
import java.util.List;
import java.util.UUID;

/**
 * Food orders of the signed-in customer: checkout of the food cart, order history and cancellation (online
 * payments refunded via Razorpay). Food orders are never combined with grocery orders: they have their own cart,
 * their own order numbers (prefix {@code F}), are prepared by the restaurant and delivered by their own rider.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class FoodOrderService {

    private static final String ORDER_NUMBER_ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";
    private static final DateTimeFormatter ORDER_NUMBER_DATE = DateTimeFormatter.ofPattern("yyMMdd");

    private final SecureRandom random = new SecureRandom();

    private final CustomerService customerService;
    private final DeliveryAddressResolver deliveryAddresses;
    private final FoodCartRepository cartRepository;
    private final FoodOrderRepository orderRepository;
    private final PaymentService paymentService;
    private final FoodPricing pricing;
    private final FoodCheckoutProperties properties;
    private final RiderAvailabilityService riderAvailability;
    private final OrderNotificationPublisher notifications;

    // ---------------------------------------------------------------- checkout

    /**
     * Places a food order for the whole food cart: validates opening hours, delivery address, dish availability
     * and the restaurant's minimum order amount, snapshots prices and empties the cart. ONLINE orders wait for the
     * Razorpay payment ({@code PAYMENT_PENDING}); CASH_ON_DELIVERY orders are {@code PLACED} immediately.
     */
    @Transactional
    public FoodCheckoutResponse checkout(UUID userId, CheckoutRequest request) {
        Customer customer = customerService.lockMyCustomer(userId);
        FoodCart cart = cartRepository.findBareByCustomerId(customer.getId())
                .orElseThrow(() -> new ApiException(ErrorCode.CART_EMPTY));
        List<FoodCartItem> lines = cartRepository.findItems(cart.getId());
        FoodVendor vendor = cart.getVendor();
        if (lines.isEmpty() || vendor == null) {
            throw new ApiException(ErrorCode.CART_EMPTY);
        }
        if (!vendor.isOpenAt(LocalTime.now(CatalogService.ZONE))) {
            throw new ApiException(ErrorCode.RESTAURANT_CLOSED);
        }
        CustomerAddress address = deliveryAddresses.resolve(customer, request);
        double distanceKm = requireServiceable(vendor, address);
        requireAvailable(vendor, lines);

        FoodOrder order = new FoodOrder();
        BigDecimal itemTotal = BigDecimal.ZERO;
        int units = 0;
        for (FoodCartItem line : lines) {
            MenuItem dish = line.getMenuItem();
            FoodOrderItem item = new FoodOrderItem();
            item.setMenuItemId(dish.getId());
            item.setVariantId(line.getVariant() == null ? null : line.getVariant().getId());
            item.setItemName(dish.getName());
            item.setVariantName(line.getVariant() == null ? null : line.getVariant().getName());
            item.setFoodType(dish.getFoodType());
            item.setImageUrl(dish.getImageUrl());
            item.setUnitPrice(line.unitPrice());
            item.setQuantity(line.getQuantity());
            item.setLineTotal(FoodPricing.money(line.unitPrice().multiply(BigDecimal.valueOf(line.getQuantity()))));
            order.addItem(item);
            itemTotal = itemTotal.add(item.getLineTotal());
            units += line.getQuantity();
        }
        if (!pricing.meetsMinimum(vendor, itemTotal)) {
            throw new ApiException(ErrorCode.MIN_ORDER_VALUE_NOT_MET, "Add dishes worth "
                    + FoodPricing.money(FoodPricing.minOrderValue(vendor).subtract(itemTotal))
                    + " more to place the order.");
        }
        FoodPricing.Bill bill = pricing.bill(vendor, itemTotal);

        Instant now = Instant.now();
        User user = customer.getUser();
        order.setOrderNumber(newOrderNumber());
        order.setDeliveryOtp(String.format("%04d", random.nextInt(10_000)));
        order.setDeliveryDistanceKm(BigDecimal.valueOf(distanceKm).setScale(2, RoundingMode.HALF_UP));
        order.setCustomer(customer);
        order.setVendor(vendor);
        order.setPaymentMethod(request.paymentMethod());
        order.setPaymentStatus(OrderPaymentStatus.PENDING);
        if (request.paymentMethod() == PaymentMethod.ONLINE) {
            order.setStatus(FoodOrderStatus.PAYMENT_PENDING);
            order.setPaymentExpiresAt(now.plus(properties.paymentTimeout()));
        } else {
            order.setStatus(FoodOrderStatus.PLACED);
            order.setPlacedAt(now);
        }
        order.setItemCount(units);
        order.setItemTotal(bill.itemTotal());
        order.setPackagingCharge(bill.packagingCharge());
        order.setDeliveryFee(bill.deliveryFee());
        order.setPlatformFee(bill.platformFee());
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
        cart.setVendor(null);

        RazorpayCheckoutResponse payment = order.getPaymentMethod() == PaymentMethod.ONLINE
                ? paymentService.openCheckout(order) : null;
        notifications.statusChanged(order);
        log.info("Food order created: orderId={} number={} customerId={} vendorId={} method={} total={}",
                order.getId(), order.getOrderNumber(), customer.getId(), vendor.getId(), order.getPaymentMethod(),
                order.getTotalAmount());
        return new FoodCheckoutResponse(FoodOrderResponse.from(order), payment);
    }

    // ---------------------------------------------------------------- history

    /** Newest first, optionally only one status. */
    @Transactional
    public PageResponse<FoodOrderSummaryResponse> list(UUID userId, FoodOrderStatus status, Pageable pageable) {
        Customer customer = customerService.getMyCustomer(userId);
        Pageable page = PageRequest.of(pageable.getPageNumber(), pageable.getPageSize(),
                Sort.by(Sort.Direction.DESC, "createdAt").and(Sort.by("id")));
        Page<FoodOrder> orders = status == null
                ? orderRepository.findByCustomerId(customer.getId(), page)
                : orderRepository.findByCustomerIdAndStatus(customer.getId(), status, page);
        return PageResponse.from(orders.map(FoodOrderSummaryResponse::from));
    }

    @Transactional
    public FoodOrderResponse get(UUID userId, UUID orderId) {
        Customer customer = customerService.getMyCustomer(userId);
        return FoodOrderResponse.from(orderRepository.findByIdAndCustomerId(orderId, customer.getId())
                .orElseThrow(() -> new ApiException(ErrorCode.ORDER_NOT_FOUND)));
    }

    // ---------------------------------------------------------------- cancellation

    /** Customers can cancel until the restaurant accepts the order; paid amounts are refunded. */
    @Transactional
    public FoodOrderResponse cancelByCustomer(UUID userId, UUID orderId, String reason) {
        FoodOrder order = lockOwnOrder(userId, orderId);
        if (!order.getStatus().isCustomerCancellable()) {
            throw new ApiException(ErrorCode.ORDER_NOT_CANCELLABLE);
        }
        cancel(order, CancelledBy.CUSTOMER, reason == null || reason.isBlank() ? "Cancelled by customer" : reason.trim());
        return FoodOrderResponse.from(order);
    }

    /** Cancels a locked order: voids open payments, refunds a captured one and frees the assigned rider. */
    @Transactional(propagation = Propagation.MANDATORY)
    public void cancel(FoodOrder order, CancelledBy cancelledBy, String reason) {
        order.setStatus(FoodOrderStatus.CANCELLED);
        order.setCancelledBy(cancelledBy);
        order.setCancelReason(truncate(reason));
        order.setCancelledAt(Instant.now());
        settleUnfulfilledPayment(order, reason);
        orderRepository.flush();
        if (order.getDeliveryPerson() != null) {
            riderAvailability.refresh(order.getDeliveryPerson().getId());
        }
        notifications.statusChanged(order);
        log.info("Food order cancelled: orderId={} by={} paymentStatus={}", order.getId(), cancelledBy,
                order.getPaymentStatus());
    }

    /** Marks a picked-up order as not deliverable; an online payment is refunded. */
    @Transactional(propagation = Propagation.MANDATORY)
    public void failDelivery(FoodOrder order, String reason) {
        order.setStatus(FoodOrderStatus.DELIVERY_FAILED);
        order.setDeliveryFailureReason(truncate(reason));
        settleUnfulfilledPayment(order, reason);
        orderRepository.flush();
        notifications.statusChanged(order);
        log.info("Food delivery failed: orderId={} paymentStatus={}", order.getId(), order.getPaymentStatus());
    }

    /** Row-locked order of the signed-in customer (404 for other customers' orders). */
    @Transactional(propagation = Propagation.MANDATORY)
    public FoodOrder lockOwnOrder(UUID userId, UUID orderId) {
        Customer customer = customerService.getMyCustomer(userId);
        return orderRepository.findByIdAndCustomerIdForUpdate(orderId, customer.getId())
                .orElseThrow(() -> new ApiException(ErrorCode.ORDER_NOT_FOUND));
    }

    // ---------------------------------------------------------------- helpers

    /** Voids open payments; refunds a captured payment (REFUND_PENDING when Razorpay rejects); COD becomes VOID. */
    private void settleUnfulfilledPayment(FoodOrder order, String reason) {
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

    /** Distance restaurant -> address; 400 ADDRESS_NOT_SERVICEABLE outside the delivery radius. */
    private double requireServiceable(FoodVendor vendor, CustomerAddress address) {
        if (address.getLatitude() == null || address.getLongitude() == null) {
            throw new ApiException(ErrorCode.ADDRESS_NOT_SERVICEABLE,
                    "Add the map location (latitude / longitude) to this address to order food.");
        }
        double distanceKm = Geo.distanceKm(vendor.getLatitude().doubleValue(), vendor.getLongitude().doubleValue(),
                address.getLatitude().doubleValue(), address.getLongitude().doubleValue());
        if (distanceKm > properties.deliveryRadiusKm()) {
            throw new ApiException(ErrorCode.ADDRESS_NOT_SERVICEABLE, "The restaurant does not deliver to this address.");
        }
        return distanceKm;
    }

    private static void requireAvailable(FoodVendor vendor, List<FoodCartItem> lines) {
        List<String> problems = new ArrayList<>();
        for (FoodCartItem line : lines) {
            MenuItem dish = line.getMenuItem();
            if (!dish.getVendor().getId().equals(vendor.getId()) || !line.isAvailable()) {
                problems.add(dish.getName() + (line.getVariant() == null ? "" : " (" + line.getVariant().getName() + ")")
                        + " is not available right now");
            }
        }
        if (!problems.isEmpty()) {
            throw new ApiException(ErrorCode.CART_ITEMS_UNAVAILABLE, String.join("; ", problems) + ".");
        }
    }

    /** e.g. F261223-K7M2QX (date in IST + 6 random characters); grocery orders use the prefix G. */
    private String newOrderNumber() {
        StringBuilder sb = new StringBuilder("F")
                .append(LocalDate.now(CatalogService.ZONE).format(ORDER_NUMBER_DATE)).append('-');
        for (int i = 0; i < 6; i++) {
            sb.append(ORDER_NUMBER_ALPHABET.charAt(random.nextInt(ORDER_NUMBER_ALPHABET.length())));
        }
        return sb.toString();
    }
}


