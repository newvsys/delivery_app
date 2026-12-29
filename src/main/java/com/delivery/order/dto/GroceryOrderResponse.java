package com.delivery.order.dto;

import com.delivery.fleet.model.DeliveryPerson;

import com.delivery.order.model.CancelledBy;
import com.delivery.order.model.GroceryOrder;
import com.delivery.order.model.GroceryOrderItem;
import com.delivery.order.model.GroceryOrderStatus;
import com.delivery.order.model.OrderPaymentStatus;
import com.delivery.order.model.PaymentMethod;
import com.fasterxml.jackson.annotation.JsonInclude;
import io.swagger.v3.oas.annotations.media.Schema;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/** Full view of a grocery order for the customer. */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record GroceryOrderResponse(
        UUID id,
        String orderNumber,
        GroceryOrderStatus status,
        PaymentMethod paymentMethod,
        OrderPaymentStatus paymentStatus,
        Store store,
        List<Item> items,
        int itemCount,
        Bill bill,
        DeliveryAddress deliveryAddress,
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
        DeliveryPartner deliveryPartner,
        Instant acceptedAt,
        Instant packedAt,
        Instant pickedUpAt,
        Instant arrivedAt,
        Instant deliveredAt,
        String deliveryFailureReason,
        Instant createdAt) {

    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record DeliveryPartner(UUID id, String name, String phone, String photoUrl,
                                  @Schema(description = "Last shared location (live tracking)")
                                  BigDecimal latitude, BigDecimal longitude, Instant locationUpdatedAt) {

        static DeliveryPartner from(DeliveryPerson p) {
            return new DeliveryPartner(p.getId(), p.getUser().getFullName(), p.getUser().getPhone(),
                    p.getProfilePhotoUrl(), p.getCurrentLatitude(), p.getCurrentLongitude(), p.getLastLocationAt());
        }
    }

    public record Store(UUID id, String centerName) {
    }

    public record Item(UUID productId, String sku, String name, String brand, String packSize, String imageUrl,
                       BigDecimal unitPrice, BigDecimal unitMrp, int quantity, BigDecimal lineTotal) {

        static Item from(GroceryOrderItem i) {
            return new Item(i.getProductId(), i.getSku(), i.getProductName(), i.getBrand(), i.getPackSize(),
                    i.getImageUrl(), i.getUnitPrice(), i.getUnitMrp(), i.getQuantity(), i.getLineTotal());
        }
    }

    public record Bill(BigDecimal itemTotal, BigDecimal mrpTotal, BigDecimal savings, BigDecimal deliveryFee,
                       BigDecimal handlingFee, BigDecimal totalAmount) {
    }

    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record DeliveryAddress(String name, String phone, String addressLine1, String addressLine2,
                                  String landmark, String city, String state, String postalCode,
                                  BigDecimal latitude, BigDecimal longitude) {
    }

    /** Customer view, including the delivery OTP while the order is on its way. */
    public static GroceryOrderResponse from(GroceryOrder o) {
        return of(o, true);
    }

    /** Store view: the delivery OTP is never shown to the store. */
    public static GroceryOrderResponse forStore(GroceryOrder o) {
        return of(o, false);
    }

    private static GroceryOrderResponse of(GroceryOrder o, boolean customer) {
        boolean showOtp = customer && !o.getStatus().isFinished() && o.getStatus() != GroceryOrderStatus.PAYMENT_PENDING;
        return new GroceryOrderResponse(o.getId(), o.getOrderNumber(), o.getStatus(), o.getPaymentMethod(),
                o.getPaymentStatus(), new Store(o.getCenter().getId(), o.getCenter().getCenterName()),
                o.getItems().stream().map(Item::from).toList(), o.getItemCount(),
                new Bill(o.getItemTotal(), o.getMrpTotal(), o.getMrpTotal().subtract(o.getItemTotal()),
                        o.getDeliveryFee(), o.getHandlingFee(), o.getTotalAmount()),
                new DeliveryAddress(o.getDeliveryName(), o.getDeliveryPhone(), o.getAddressLine1(),
                        o.getAddressLine2(), o.getLandmark(), o.getCity(), o.getState(), o.getPostalCode(),
                        o.getLatitude(), o.getLongitude()),
                o.getCustomerNote(), o.getPaymentExpiresAt(), o.getPlacedAt(), o.getPaidAt(), o.getCancelledAt(),
                o.getCancelledBy(), o.getCancelReason(), showOtp ? o.getDeliveryOtp() : null,
                o.getDeliveryPerson() == null ? null : DeliveryPartner.from(o.getDeliveryPerson()),
                o.getAcceptedAt(), o.getPackedAt(), o.getPickedUpAt(), o.getArrivedAt(), o.getDeliveredAt(),
                o.getDeliveryFailureReason(), o.getCreatedAt());
    }
}

