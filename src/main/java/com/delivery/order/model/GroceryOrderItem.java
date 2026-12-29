package com.delivery.order.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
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

import java.math.BigDecimal;
import java.util.UUID;

/** One line of a grocery order with a snapshot of the product at checkout. */
@Entity
@Table(name = "grocery_order_items")
@Getter
@Setter
@NoArgsConstructor
public class GroceryOrderItem {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "order_id", nullable = false, updatable = false)
    private GroceryOrder order;

    @Column(name = "line_number", nullable = false, updatable = false)
    private int lineNumber;

    /** Null once the product is deleted from the catalog. */
    @Column(name = "product_id")
    private UUID productId;

    @Column(name = "sku", nullable = false, length = 40)
    private String sku;

    @Column(name = "product_name", nullable = false, length = 150)
    private String productName;

    @Column(name = "brand", length = 100)
    private String brand;

    @Column(name = "pack_size", nullable = false, length = 30)
    private String packSize;

    @Column(name = "image_url", length = 1000)
    private String imageUrl;

    @Column(name = "unit_price", nullable = false, precision = 10, scale = 2)
    private BigDecimal unitPrice;

    /** MRP, or the price when the product has no MRP. */
    @Column(name = "unit_mrp", nullable = false, precision = 10, scale = 2)
    private BigDecimal unitMrp;

    @Column(name = "quantity", nullable = false)
    private int quantity;

    @Column(name = "line_total", nullable = false, precision = 10, scale = 2)
    private BigDecimal lineTotal;
}

