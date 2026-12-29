package com.delivery.order.dto;

import com.delivery.fleet.model.DeliveryPerson;
import com.delivery.menu.model.FoodType;
import com.delivery.order.model.CancelledBy;
import com.delivery.order.model.FoodOrder;
import com.delivery.order.model.FoodOrderItem;
import com.delivery.order.model.FoodOrderStatus;
import com.delivery.order.model.OrderPaymentStatus;
import com.delivery.order.model.OrderType;
import com.delivery.order.model.PaymentMethod;
import com.fasterxml.jackson.annotation.JsonInclude;
import io.swagger.v3.oas.annotations.media.Schema;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/** Full view of a food order for the customer / the restaurant. */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record FoodOrderResponse(
        UUID id,
        String orderNumber,
        @Schema(description = "Always FOOD")
        OrderType orderType,
        FoodOrderStatus status,
        PaymentMethod paymentMethod,
        OrderPaymentStatus paymentStatus,
        Restaurant restaurant,
        List<Item> items,
        int itemCount,
        Bill bill,
        GroceryOrderResponse.DeliveryAddress deliveryAddress,
        String customerNote,
        @Schema(description = "Online orders not paid by then are cancelled automatically")
        Instant paymentExpiresAt,
        Instant placedAt,
        Instant paidAt,
        Instant cancelledAt,
        CancelledBy cancelledBy,
        String cancelReason,
        @Schema(description = "Tell this code to the delivery partner at the door (only for the customer, until delivered)")
        String deliveryOtp,
        @Schema(description = "Rider delivering the order, once assigned")
        GroceryOrderResponse.DeliveryPartner deliveryPartner,
        Instant acceptedAt,
        @Schema(description = "Restaurant's estimate when the food is ready for pickup")
        Instant estimatedReadyAt,
        Instant readyAt,
        Instant pickedUpAt,
        Instant arrivedAt,
        Instant deliveredAt,
        String deliveryFailureReason,
        Instant createdAt) {

    public record Restaurant(UUID id, String outletName) {
    }

    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record Item(UUID menuItemId, UUID variantId, String name, String variantName, FoodType foodType,
                       String imageUrl, BigDecimal unitPrice, int quantity, BigDecimal lineTotal) {

        static Item from(FoodOrderItem i) {
            return new Item(i.getMenuItemId(), i.getVariantId(), i.getItemName(), i.getVariantName(), i.getFoodType(),
                    i.getImageUrl(), i.getUnitPrice(), i.getQuantity(), i.getLineTotal());
        }
    }

    public record Bill(BigDecimal itemTotal, BigDecimal packagingCharge, BigDecimal deliveryFee,
                       BigDecimal platformFee, BigDecimal totalAmount) {
    }

    /** Customer view, including the delivery OTP while the order is on its way. */
    public static FoodOrderResponse from(FoodOrder o) {
        return of(o, true);
    }

    /** Restaurant view: the delivery OTP is never shown to the restaurant. */
    public static FoodOrderResponse forVendor(FoodOrder o) {
        return of(o, false);
    }

    private static FoodOrderResponse of(FoodOrder o, boolean customer) {
        boolean showOtp = customer && !o.getStatus().isFinished() && o.getStatus() != FoodOrderStatus.PAYMENT_PENDING;
        DeliveryPerson rider = o.getDeliveryPerson();
        return new FoodOrderResponse(o.getId(), o.getOrderNumber(), OrderType.FOOD, o.getStatus(), o.getPaymentMethod(),
                o.getPaymentStatus(), new Restaurant(o.getVendor().getId(), o.getVendor().getOutletName()),
                o.getItems().stream().map(Item::from).toList(), o.getItemCount(),
                new Bill(o.getItemTotal(), o.getPackagingCharge(), o.getDeliveryFee(), o.getPlatformFee(),
                        o.getTotalAmount()),
                new GroceryOrderResponse.DeliveryAddress(o.getDeliveryName(), o.getDeliveryPhone(), o.getAddressLine1(),
                        o.getAddressLine2(), o.getLandmark(), o.getCity(), o.getState(), o.getPostalCode(),
                        o.getLatitude(), o.getLongitude()),
                o.getCustomerNote(), o.getPaymentExpiresAt(), o.getPlacedAt(), o.getPaidAt(), o.getCancelledAt(),
                o.getCancelledBy(), o.getCancelReason(), showOtp ? o.getDeliveryOtp() : null,
                rider == null ? null : GroceryOrderResponse.DeliveryPartner.from(rider),
                o.getAcceptedAt(), o.getEstimatedReadyAt(), o.getReadyAt(), o.getPickedUpAt(), o.getArrivedAt(),
                o.getDeliveredAt(), o.getDeliveryFailureReason(), o.getCreatedAt());
    }
}


