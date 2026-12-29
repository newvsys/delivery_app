package com.delivery.dispatch.dto;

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

/** A food order assigned to the rider: pickup restaurant, drop (customer contact), dishes, cash to collect. */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record RiderFoodDeliveryResponse(
        UUID orderId,
        String orderNumber,
        @Schema(description = "Always FOOD")
        OrderType orderType,
        FoodOrderStatus status,
        FoodDeliveryRequestResponse.Pickup pickup,
        @Schema(description = "Restaurant contact number")
        String restaurantPhone,
        RiderDeliveryResponse.Drop drop,
        List<Item> items,
        int itemCount,
        PaymentMethod paymentMethod,
        OrderPaymentStatus paymentStatus,
        @Schema(description = "Cash to collect at the door (0 for prepaid)")
        BigDecimal amountToCollect,
        BigDecimal deliveryDistanceKm,
        BigDecimal payout,
        Instant estimatedReadyAt,
        Instant assignedAt,
        Instant readyAt,
        Instant pickedUpAt,
        Instant arrivedAt,
        Instant deliveredAt,
        String deliveryFailureReason,
        String cancelReason) {

    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record Item(String name, String variantName, int quantity) {

        static Item from(FoodOrderItem i) {
            return new Item(i.getItemName(), i.getVariantName(), i.getQuantity());
        }
    }

    public static RiderFoodDeliveryResponse from(FoodOrder o) {
        // customer contact details only while the delivery is in progress
        boolean inProgress = FoodOrderStatus.RIDER_ACTIVE.contains(o.getStatus());
        RiderDeliveryResponse.Drop drop = new RiderDeliveryResponse.Drop(o.getDeliveryName(),
                inProgress ? o.getDeliveryPhone() : null, o.getAddressLine1(), o.getAddressLine2(), o.getLandmark(),
                o.getCity(), o.getPostalCode(), o.getLatitude(), o.getLongitude(), o.getCustomerNote());
        return new RiderFoodDeliveryResponse(o.getId(), o.getOrderNumber(), OrderType.FOOD, o.getStatus(),
                FoodDeliveryRequestResponse.Pickup.from(o.getVendor()), o.getVendor().getUser().getPhone(), drop,
                o.getItems().stream().map(Item::from).toList(), o.getItemCount(), o.getPaymentMethod(),
                o.getPaymentStatus(), FoodDeliveryRequestResponse.amountToCollect(o), o.getDeliveryDistanceKm(),
                o.getRiderPayout(), o.getEstimatedReadyAt(), o.getAssignedAt(), o.getReadyAt(), o.getPickedUpAt(),
                o.getArrivedAt(), o.getDeliveredAt(), o.getDeliveryFailureReason(), o.getCancelReason());
    }
}


