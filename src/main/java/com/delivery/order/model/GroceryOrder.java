package com.delivery.order.model;

import com.delivery.customer.model.Customer;
import com.delivery.fleet.model.DeliveryPerson;
import com.delivery.merchant.model.FulfilmentCenter;
import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.annotations.UpdateTimestamp;
import org.hibernate.type.SqlTypes;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * A grocery order placed at one fulfilment center. Prices, products and the delivery address are snapshots taken
 * at checkout, so later catalog / address changes do not alter the order.
 */
@Entity
@Table(name = "grocery_orders")
@Getter
@Setter
@NoArgsConstructor
public class GroceryOrder implements PayableOrder {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    /** Customer-facing order number, e.g. G261223-K7M2QX. */
    @Column(name = "order_number", nullable = false, unique = true, length = 20, updatable = false)
    private String orderNumber;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "customer_id", nullable = false, updatable = false)
    private Customer customer;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "center_id", nullable = false, updatable = false)
    private FulfilmentCenter center;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(name = "status", nullable = false, length = 30)
    private GroceryOrderStatus status;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(name = "payment_method", nullable = false, length = 20, updatable = false)
    private PaymentMethod paymentMethod;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(name = "payment_status", nullable = false, length = 20)
    private OrderPaymentStatus paymentStatus;

    /** Total units over all lines. */
    @Column(name = "item_count", nullable = false)
    private int itemCount;

    @Column(name = "item_total", nullable = false, precision = 10, scale = 2)
    private BigDecimal itemTotal;

    @Column(name = "mrp_total", nullable = false, precision = 10, scale = 2)
    private BigDecimal mrpTotal;

    @Column(name = "delivery_fee", nullable = false, precision = 10, scale = 2)
    private BigDecimal deliveryFee;

    @Column(name = "handling_fee", nullable = false, precision = 10, scale = 2)
    private BigDecimal handlingFee;

    /** Amount payable: item total + delivery fee + handling fee. */
    @Column(name = "total_amount", nullable = false, precision = 10, scale = 2)
    private BigDecimal totalAmount;

    @Column(name = "delivery_name", nullable = false, length = 100)
    private String deliveryName;

    @Column(name = "delivery_phone", length = 20)
    private String deliveryPhone;

    @Column(name = "address_line1", nullable = false, length = 200)
    private String addressLine1;

    @Column(name = "address_line2", length = 200)
    private String addressLine2;

    @Column(name = "landmark", length = 100)
    private String landmark;

    @Column(name = "city", nullable = false, length = 100)
    private String city;

    @Column(name = "state", nullable = false, length = 100)
    private String state;

    @Column(name = "postal_code", nullable = false, length = 10)
    private String postalCode;

    @Column(name = "latitude", nullable = false, precision = 9, scale = 6)
    private BigDecimal latitude;

    @Column(name = "longitude", nullable = false, precision = 9, scale = 6)
    private BigDecimal longitude;

    @Column(name = "customer_note", length = 300)
    private String customerNote;

    @Column(name = "cancel_reason", length = 300)
    private String cancelReason;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(name = "cancelled_by", length = 20)
    private CancelledBy cancelledBy;

    /** Online orders still unpaid at this time are cancelled and their stock released. */
    @Column(name = "payment_expires_at")
    private Instant paymentExpiresAt;

    /** When the order reached the store (payment confirmed / cash on delivery placed). */
    @Column(name = "placed_at")
    private Instant placedAt;

    @Column(name = "paid_at")
    private Instant paidAt;

    @Column(name = "cancelled_at")
    private Instant cancelledAt;

    // ---------------------------------------------------------------- last-mile delivery

    /** Rider who accepted the delivery (kept after delivery / cancellation for history). */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "delivery_person_id")
    private DeliveryPerson deliveryPerson;

    /** 4-digit code the customer tells the rider at the door; never shown to the store or the rider. */
    @Column(name = "delivery_otp", length = 6)
    private String deliveryOtp;

    @Column(name = "delivery_otp_attempts", nullable = false)
    private int deliveryOtpAttempts;

    /** Straight-line distance store -> customer. */
    @Column(name = "delivery_distance_km", precision = 6, scale = 2)
    private BigDecimal deliveryDistanceKm;

    /** Rider's fee for this delivery (fixed when the rider accepts). */
    @Column(name = "rider_payout", precision = 10, scale = 2)
    private BigDecimal riderPayout;

    @Column(name = "delivery_failure_reason", length = 300)
    private String deliveryFailureReason;

    @Column(name = "accepted_at")
    private Instant acceptedAt;

    @Column(name = "packed_at")
    private Instant packedAt;

    @Column(name = "assigned_at")
    private Instant assignedAt;

    @Column(name = "picked_up_at")
    private Instant pickedUpAt;

    /** Rider reached the customer's address. */
    @Column(name = "arrived_at")
    private Instant arrivedAt;

    @Column(name = "delivered_at")
    private Instant deliveredAt;

    @OneToMany(mappedBy = "order", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("lineNumber ASC")
    private List<GroceryOrderItem> items = new ArrayList<>();

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @Version
    @Column(name = "version", nullable = false)
    private long version;

    @Override
    public OrderType getOrderType() {
        return OrderType.GROCERY;
    }

    public void addItem(GroceryOrderItem item) {
        item.setOrder(this);
        item.setLineNumber(items.size() + 1);
        items.add(item);
    }
}

