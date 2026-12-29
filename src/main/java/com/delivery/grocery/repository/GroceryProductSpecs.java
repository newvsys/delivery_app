package com.delivery.grocery.repository;

import com.delivery.grocery.model.GroceryProduct;
import com.delivery.grocery.model.StockStatus;
import org.springframework.data.jpa.domain.Specification;

import java.util.Collection;
import java.util.UUID;

/** Filters for paged grocery product queries. */
public final class GroceryProductSpecs {

    private GroceryProductSpecs() {
    }

    public static Specification<GroceryProduct> ofCenter(UUID centerId) {
        return (root, query, cb) -> cb.equal(root.get("center").get("id"), centerId);
    }

    public static Specification<GroceryProduct> inCategories(Collection<UUID> categoryIds) {
        return (root, query, cb) -> root.get("category").get("id").in(categoryIds);
    }

    public static Specification<GroceryProduct> active() {
        return (root, query, cb) -> cb.isTrue(root.get("active"));
    }

    /**
     * Name, brand, description or SKU contains the (already lower-cased) text. LIKE wildcards in the text are
     * escaped with {@code !}.
     */
    public static Specification<GroceryProduct> matches(String lowerCaseText) {
        String pattern = "%" + lowerCaseText.replace("!", "!!").replace("%", "!%").replace("_", "!_") + "%";
        return (root, query, cb) -> cb.or(
                cb.like(cb.lower(root.get("name")), pattern, '!'),
                cb.like(cb.lower(root.get("brand")), pattern, '!'),
                cb.like(cb.lower(root.get("description")), pattern, '!'),
                cb.like(cb.lower(root.get("sku")), pattern, '!'));
    }

    public static Specification<GroceryProduct> stock(StockStatus status) {
        return (root, query, cb) -> switch (status) {
            case IN_STOCK -> cb.greaterThan(root.get("stockQuantity"), 0);
            case OUT_OF_STOCK -> cb.equal(root.get("stockQuantity"), 0);
            case LOW_STOCK -> cb.and(cb.greaterThan(root.get("stockQuantity"), 0),
                    cb.lessThanOrEqualTo(root.<Integer>get("stockQuantity"), root.<Integer>get("lowStockThreshold")));
        };
    }
}

