package com.delivery.dispatch.dto;

import com.delivery.order.model.GroceryOrder;
import com.delivery.order.model.GroceryOrderItem;
import com.delivery.order.model.GroceryOrderStatus;
import com.delivery.order.model.OrderPaymentStatus;
import com.delivery.order.model.OrderType;
import com.delivery.order.model.PaymentMethod;
import com.fasterxml.jackson.annotation.JsonInclude;
import io.swagger.v3.oas.annotations.media.Schema;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/** An order assigned to the rider: pickup, drop (customer contact), items to verify, cash to collect. */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record RiderDeliveryResponse(
        UUID orderId,
        String orderNumber,
        @Schema(description = "GROCERY")
        OrderType orderType,
        GroceryOrderStatus status,
        DeliveryRequestResponse.Pickup pickup,
        @Schema(description = "Store contact number")
        String storePhone,
        Drop drop,
        List<Item> items,
        int itemCount,
        PaymentMethod paymentMethod,
        OrderPaymentStatus paymentStatus,
        @Schema(description = "Cash to collect at the door (0 for prepaid)")
        BigDecimal amountToCollect,
        BigDecimal deliveryDistanceKm,
        BigDecimal payout,
        Instant assignedAt,
        Instant packedAt,
        Instant pickedUpAt,
        Instant arrivedAt,
        Instant deliveredAt,
        String deliveryFailureReason,
        String cancelReason) {

    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record Drop(String customerName, String phone, String addressLine1, String addressLine2, String landmark,
                       String city, String postalCode, BigDecimal latitude, BigDecimal longitude, String note) {
    }

    public record Item(String name, String packSize, int quantity) {

        static Item from(GroceryOrderItem i) {
            return new Item(i.getProductName(), i.getPackSize(), i.getQuantity());
        }
    }

    public static RiderDeliveryResponse from(GroceryOrder o) {
        // customer contact details only while the delivery is in progress
        boolean inProgress = GroceryOrderStatus.RIDER_ACTIVE.contains(o.getStatus());
        Drop drop = new Drop(o.getDeliveryName(), inProgress ? o.getDeliveryPhone() : null, o.getAddressLine1(),
                o.getAddressLine2(), o.getLandmark(), o.getCity(), o.getPostalCode(), o.getLatitude(),
                o.getLongitude(), o.getCustomerNote());
        return new RiderDeliveryResponse(o.getId(), o.getOrderNumber(), OrderType.GROCERY, o.getStatus(),
                DeliveryRequestResponse.Pickup.from(o.getCenter()), o.getCenter().getUser().getPhone(), drop,
                o.getItems().stream().map(Item::from).toList(), o.getItemCount(), o.getPaymentMethod(),
                o.getPaymentStatus(), DeliveryRequestResponse.amountToCollect(o), o.getDeliveryDistanceKm(),
                o.getRiderPayout(), o.getAssignedAt(), o.getPackedAt(), o.getPickedUpAt(), o.getArrivedAt(),
                o.getDeliveredAt(), o.getDeliveryFailureReason(), o.getCancelReason());
    }
}

