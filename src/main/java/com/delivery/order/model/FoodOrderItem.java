package com.delivery.order.model;

import com.delivery.menu.model.FoodType;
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
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.math.BigDecimal;
import java.util.UUID;

/** One line of a food order with a snapshot of the dish (and portion) at checkout. */
@Entity
@Table(name = "food_order_items")
@Getter
@Setter
@NoArgsConstructor
public class FoodOrderItem {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "order_id", nullable = false, updatable = false)
    private FoodOrder order;

    @Column(name = "line_number", nullable = false, updatable = false)
    private int lineNumber;

    /** Null once the dish is deleted from the menu. */
    @Column(name = "menu_item_id")
    private UUID menuItemId;

    @Column(name = "variant_id")
    private UUID variantId;

    @Column(name = "item_name", nullable = false, length = 150)
    private String itemName;

    /** e.g. "Half", "Full"; null for dishes without variants. */
    @Column(name = "variant_name", length = 60)
    private String variantName;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(name = "food_type", nullable = false, length = 10)
    private FoodType foodType;

    @Column(name = "image_url", length = 1000)
    private String imageUrl;

    @Column(name = "unit_price", nullable = false, precision = 10, scale = 2)
    private BigDecimal unitPrice;

    @Column(name = "quantity", nullable = false)
    private int quantity;

    @Column(name = "line_total", nullable = false, precision = 10, scale = 2)
    private BigDecimal lineTotal;
}


