package com.delivery.payment.model;

import com.delivery.order.model.FoodOrder;
import com.delivery.order.model.GroceryOrder;
import com.delivery.order.model.PayableOrder;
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
import java.util.UUID;

/** One Razorpay order (payment session) of a grocery order or a food order, with its outcome and refund. */
@Entity
@Table(name = "payments")
@Getter
@Setter
@NoArgsConstructor
public class Payment {

    public static final String PROVIDER_RAZORPAY = "RAZORPAY";

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    /** Set for grocery order payments (exactly one of {@code order} / {@code foodOrder} is set). */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "order_id", updatable = false)
    private GroceryOrder order;

    /** Set for food order payments. */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "food_order_id", updatable = false)
    private FoodOrder foodOrder;

    @Column(name = "provider", nullable = false, length = 20, updatable = false)
    private String provider = PROVIDER_RAZORPAY;

    /** Razorpay order id (order_...). */
    @Column(name = "provider_order_id", nullable = false, unique = true, length = 50, updatable = false)
    private String providerOrderId;

    /** Razorpay payment id (pay_...) once paid / attempted. */
    @Column(name = "provider_payment_id", unique = true, length = 50)
    private String providerPaymentId;

    @Column(name = "amount", nullable = false, precision = 10, scale = 2, updatable = false)
    private BigDecimal amount;

    @Column(name = "currency", nullable = false, length = 3, updatable = false)
    private String currency;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(name = "status", nullable = false, length = 20)
    private PaymentStatus status = PaymentStatus.CREATED;

    @Column(name = "failure_code", length = 100)
    private String failureCode;

    @Column(name = "failure_reason", length = 500)
    private String failureReason;

    @Column(name = "refund_id", length = 50)
    private String refundId;

    @Column(name = "paid_at")
    private Instant paidAt;

    @Column(name = "refunded_at")
    private Instant refundedAt;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @Version
    @Column(name = "version", nullable = false)
    private long version;

    /** The grocery or food order this payment belongs to. */
    public PayableOrder payableOrder() {
        return order != null ? order : foodOrder;
    }

    public void setPayableOrder(PayableOrder payable) {
        if (payable instanceof GroceryOrder grocery) {
            this.order = grocery;
        } else if (payable instanceof FoodOrder food) {
            this.foodOrder = food;
        } else {
            throw new IllegalArgumentException("Unsupported order: " + payable);
        }
    }
}

