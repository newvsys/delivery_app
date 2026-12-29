package com.delivery.grocery.service;

import com.delivery.grocery.model.GroceryCategory;
import com.delivery.grocery.model.GroceryProduct;

/** Visibility rule of the customer storefront, shared by catalog, cart and checkout. */
public final class GroceryListing {

    private GroceryListing() {
    }

    /** Product is shown to customers: active, in a listed category (active, with an active parent), of an ACTIVE center. */
    public static boolean isListed(GroceryProduct product) {
        GroceryCategory category = product.getCategory();
        GroceryCategory parent = category.getParent();
        return product.isActive() && category.isActive() && (parent == null || parent.isActive())
                && product.getCenter().isActive();
    }
}

