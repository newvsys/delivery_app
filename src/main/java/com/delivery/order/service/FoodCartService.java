package com.delivery.order.service;

import com.delivery.common.exception.ApiException;
import com.delivery.common.exception.ErrorCode;
import com.delivery.config.FoodCheckoutProperties;
import com.delivery.customer.model.Customer;
import com.delivery.customer.service.CustomerService;
import com.delivery.menu.model.MenuItem;
import com.delivery.menu.model.MenuItemVariant;
import com.delivery.menu.repository.MenuItemRepository;
import com.delivery.menu.service.CatalogService;
import com.delivery.merchant.model.FoodVendor;
import com.delivery.order.dto.AddFoodCartItemRequest;
import com.delivery.order.dto.FoodCartResponse;
import com.delivery.order.model.FoodCart;
import com.delivery.order.model.FoodCartItem;
import com.delivery.order.model.OrderType;
import com.delivery.order.repository.FoodCartRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;

/**
 * Food cart of the signed-in customer: dishes of one restaurant only. It is completely independent of the grocery
 * cart, so food is always checked out (and delivered) as its own order. Prices and availability are read live
 * from the menu. Changes lock the customer row so concurrent requests of one customer are serialized.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class FoodCartService {

    private final CustomerService customerService;
    private final FoodCartRepository cartRepository;
    private final MenuItemRepository menuItemRepository;
    private final FoodPricing pricing;
    private final FoodCheckoutProperties properties;

    // not readOnly: a missing (legacy) customer profile is created on first access
    @Transactional
    public FoodCartResponse getCart(UUID userId) {
        Customer customer = customerService.getMyCustomer(userId);
        return cartRepository.findByCustomerId(customer.getId()).map(this::view).orElseGet(this::emptyView);
    }

    @Transactional
    public FoodCartResponse addItem(UUID userId, AddFoodCartItemRequest request) {
        Customer customer = customerService.lockMyCustomer(userId);
        MenuItem dish = menuItemRepository.findById(request.menuItemId())
                .filter(i -> i.isActive() && i.getCategory().isActive() && i.getVendor().isActive())
                .orElseThrow(() -> new ApiException(ErrorCode.MENU_ITEM_NOT_FOUND));
        MenuItemVariant variant = portionOf(dish, request.variantId());
        if (!dish.isInStock() || (variant != null && !variant.isInStock())) {
            throw new ApiException(ErrorCode.CART_ITEMS_UNAVAILABLE, dish.getName() + " is out of stock.");
        }

        FoodCart cart = cartFor(customer);
        FoodVendor vendor = dish.getVendor();
        if (!cart.getItems().isEmpty() && cart.getVendor() != null && !cart.getVendor().getId().equals(vendor.getId())) {
            if (!Boolean.TRUE.equals(request.replaceCart())) {
                throw new ApiException(ErrorCode.CART_VENDOR_MISMATCH);
            }
            cart.getItems().clear();
            cartRepository.flush();
            log.info("Food cart replaced: customerId={} newVendorId={}", customer.getId(), vendor.getId());
        }
        cart.setVendor(vendor);
        UUID variantId = variant == null ? null : variant.getId();
        FoodCartItem line = cart.findLine(dish.getId(), variantId).orElse(null);
        int quantity = (line == null ? 0 : line.getQuantity()) + request.quantity();
        requireQuantity(quantity);
        if (line == null) {
            if (cart.getItems().size() >= properties.maxCartItems()) {
                throw new ApiException(ErrorCode.LIMIT_REACHED,
                        "A food cart can hold at most " + properties.maxCartItems() + " different dishes.");
            }
            line = new FoodCartItem();
            line.setCart(cart);
            line.setMenuItem(dish);
            line.setVariant(variant);
            cart.getItems().add(line);
        }
        line.setQuantity(quantity);
        cartRepository.saveAndFlush(cart);
        return view(cart);
    }

    /** Sets the quantity of a cart line; 0 removes it. */
    @Transactional
    public FoodCartResponse updateItem(UUID userId, UUID cartItemId, int quantity) {
        Customer customer = customerService.lockMyCustomer(userId);
        FoodCart cart = cartRepository.findByCustomerId(customer.getId())
                .orElseThrow(() -> new ApiException(ErrorCode.CART_ITEM_NOT_FOUND));
        FoodCartItem line = cart.findLine(cartItemId)
                .orElseThrow(() -> new ApiException(ErrorCode.CART_ITEM_NOT_FOUND));
        if (quantity == 0) {
            cart.getItems().remove(line);
            if (cart.getItems().isEmpty()) {
                cart.setVendor(null);
            }
        } else {
            requireQuantity(quantity);
            line.setQuantity(quantity);
        }
        cartRepository.flush();
        return view(cart);
    }

    @Transactional
    public FoodCartResponse removeItem(UUID userId, UUID cartItemId) {
        return updateItem(userId, cartItemId, 0);
    }

    @Transactional
    public FoodCartResponse clear(UUID userId) {
        Customer customer = customerService.lockMyCustomer(userId);
        cartRepository.findByCustomerId(customer.getId()).ifPresent(cart -> {
            cart.getItems().clear();
            cart.setVendor(null);
            cartRepository.flush();
        });
        return emptyView();
    }

    // ---------------------------------------------------------------- helpers

    /**
     * The chosen portion: required to belong to the dish; for dishes with variants the default (or first) portion
     * when none is given; null for dishes without variants.
     */
    static MenuItemVariant portionOf(MenuItem dish, UUID variantId) {
        if (dish.getVariants().isEmpty()) {
            if (variantId != null) {
                throw new ApiException(ErrorCode.MENU_ITEM_VARIANT_NOT_FOUND);
            }
            return null;
        }
        if (variantId == null) {
            return dish.getVariants().stream()
                    .min(Comparator.comparing((MenuItemVariant v) -> !v.isDefaultVariant())
                            .thenComparingInt(MenuItemVariant::getDisplayOrder))
                    .orElseThrow();
        }
        return dish.getVariants().stream().filter(v -> v.getId().equals(variantId)).findFirst()
                .orElseThrow(() -> new ApiException(ErrorCode.MENU_ITEM_VARIANT_NOT_FOUND));
    }

    private void requireQuantity(int quantity) {
        if (quantity > properties.maxQuantityPerItem()) {
            throw new ApiException(ErrorCode.LIMIT_REACHED,
                    "At most " + properties.maxQuantityPerItem() + " units of a dish can be ordered.");
        }
    }

    private FoodCart cartFor(Customer customer) {
        return cartRepository.findByCustomerId(customer.getId()).orElseGet(() -> {
            FoodCart cart = new FoodCart();
            cart.setCustomer(customer);
            return cart;
        });
    }

    private FoodCartResponse view(FoodCart cart) {
        if (cart.getItems().isEmpty() || cart.getVendor() == null) {
            return emptyView();
        }
        FoodVendor vendor = cart.getVendor();
        boolean openNow = vendor.isOpenAt(LocalTime.now(CatalogService.ZONE));
        List<FoodCartResponse.Item> items = new ArrayList<>();
        BigDecimal itemTotal = BigDecimal.ZERO;
        int units = 0;
        boolean allAvailable = true;
        for (FoodCartItem line : cart.getItems()) {
            MenuItem dish = line.getMenuItem();
            boolean available = line.isAvailable();
            BigDecimal unitPrice = line.unitPrice();
            BigDecimal lineTotal = FoodPricing.money(unitPrice.multiply(BigDecimal.valueOf(line.getQuantity())));
            if (available) {
                itemTotal = itemTotal.add(lineTotal);
                units += line.getQuantity();
            } else {
                allAvailable = false;
            }
            items.add(new FoodCartResponse.Item(line.getId(), dish.getId(),
                    line.getVariant() == null ? null : line.getVariant().getId(), dish.getName(),
                    line.getVariant() == null ? null : line.getVariant().getName(), dish.getFoodType(),
                    dish.getImageUrl(), unitPrice, line.getQuantity(), lineTotal, available));
        }
        List<FoodCartResponse.IssueMessage> messages = new ArrayList<>();
        if (!openNow) {
            messages.add(new FoodCartResponse.IssueMessage(FoodCartResponse.Issue.RESTAURANT_CLOSED,
                    vendor.getOutletName() + " is closed right now. Please try again during opening hours."));
        }
        if (!allAvailable) {
            messages.add(new FoodCartResponse.IssueMessage(FoodCartResponse.Issue.ITEMS_UNAVAILABLE,
                    "Some dishes are unavailable. Remove them to continue."));
        }
        if (!pricing.meetsMinimum(vendor, itemTotal)) {
            BigDecimal minimum = FoodPricing.minOrderValue(vendor);
            messages.add(new FoodCartResponse.IssueMessage(FoodCartResponse.Issue.MIN_ORDER_VALUE_NOT_MET,
                    "Add dishes worth " + GroceryPricing.rupees(minimum.subtract(itemTotal))
                            + " more to place the order (minimum order " + GroceryPricing.rupees(minimum) + ")."));
        }
        List<FoodCartResponse.Issue> issues = messages.stream().map(FoodCartResponse.IssueMessage::code).toList();
        return new FoodCartResponse(OrderType.FOOD,
                new FoodCartResponse.Restaurant(vendor.getId(), vendor.getOutletName(), vendor.getLogoUrl(), openNow,
                        vendor.getAvgPreparationMinutes()),
                items, units, pricing.bill(vendor, itemTotal), issues.isEmpty(), issues, messages);
    }

    private FoodCartResponse emptyView() {
        BigDecimal zero = FoodPricing.money(BigDecimal.ZERO);
        return new FoodCartResponse(OrderType.FOOD, null, List.of(), 0,
                new FoodPricing.Bill(zero, zero, zero, zero, zero, zero, zero), false,
                List.of(FoodCartResponse.Issue.EMPTY),
                List.of(new FoodCartResponse.IssueMessage(FoodCartResponse.Issue.EMPTY, "Your cart is empty.")));
    }
}



