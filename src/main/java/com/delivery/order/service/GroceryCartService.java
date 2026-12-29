package com.delivery.order.service;

import com.delivery.common.exception.ApiException;
import com.delivery.common.exception.ErrorCode;
import com.delivery.config.GroceryCheckoutProperties;
import com.delivery.customer.model.Customer;
import com.delivery.customer.service.CustomerService;
import com.delivery.grocery.model.GroceryProduct;
import com.delivery.grocery.repository.GroceryProductRepository;
import com.delivery.grocery.service.GroceryListing;
import com.delivery.grocery.service.GroceryStorefrontService;
import com.delivery.merchant.model.FulfilmentCenter;
import com.delivery.order.dto.AddCartItemRequest;
import com.delivery.order.dto.CartResponse;
import com.delivery.order.model.GroceryCart;
import com.delivery.order.model.GroceryCartItem;
import com.delivery.order.repository.GroceryCartRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Grocery cart of the signed-in customer (one cart, products of one store). Prices and availability are always
 * read live from the catalog; stock is only reserved at checkout. Changes lock the customer row so concurrent
 * requests of one customer are serialized.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class GroceryCartService {

    private final CustomerService customerService;
    private final GroceryCartRepository cartRepository;
    private final GroceryProductRepository productRepository;
    private final GroceryPricing pricing;
    private final GroceryCheckoutProperties properties;

    // not readOnly: a missing (legacy) customer profile is created on first access
    @Transactional
    public CartResponse getCart(UUID userId) {
        Customer customer = customerService.getMyCustomer(userId);
        return cartRepository.findByCustomerId(customer.getId()).map(this::view).orElseGet(this::emptyView);
    }

    @Transactional
    public CartResponse addItem(UUID userId, AddCartItemRequest request) {
        Customer customer = customerService.lockMyCustomer(userId);
        GroceryProduct product = productRepository.findById(request.productId())
                .filter(GroceryListing::isListed)
                .orElseThrow(() -> new ApiException(ErrorCode.GROCERY_PRODUCT_NOT_FOUND));
        GroceryCart cart = cartFor(customer);
        FulfilmentCenter center = product.getCenter();
        if (!cart.getItems().isEmpty() && cart.getCenter() != null && !cart.getCenter().getId().equals(center.getId())) {
            if (!Boolean.TRUE.equals(request.replaceCart())) {
                throw new ApiException(ErrorCode.CART_STORE_MISMATCH);
            }
            cart.getItems().clear();
            cartRepository.flush();
            log.info("Grocery cart replaced: customerId={} newCenterId={}", customer.getId(), center.getId());
        }
        cart.setCenter(center);
        GroceryCartItem item = cart.findItem(product.getId()).orElse(null);
        int quantity = (item == null ? 0 : item.getQuantity()) + request.quantity();
        requireAvailable(product, quantity);
        if (item == null) {
            if (cart.getItems().size() >= properties.maxCartItems()) {
                throw new ApiException(ErrorCode.LIMIT_REACHED,
                        "A cart can hold at most " + properties.maxCartItems() + " different products.");
            }
            item = new GroceryCartItem();
            item.setCart(cart);
            item.setProduct(product);
            cart.getItems().add(item);
        }
        item.setQuantity(quantity);
        cartRepository.saveAndFlush(cart);
        return view(cart);
    }

    /** Sets the quantity; 0 removes the product. Increasing is limited by the available stock. */
    @Transactional
    public CartResponse updateItem(UUID userId, UUID productId, int quantity) {
        Customer customer = customerService.lockMyCustomer(userId);
        GroceryCart cart = cartRepository.findByCustomerId(customer.getId())
                .orElseThrow(() -> new ApiException(ErrorCode.CART_ITEM_NOT_FOUND));
        GroceryCartItem item = cart.findItem(productId)
                .orElseThrow(() -> new ApiException(ErrorCode.CART_ITEM_NOT_FOUND));
        if (quantity == 0) {
            remove(cart, item);
        } else {
            if (quantity > item.getQuantity()) {
                GroceryProduct product = item.getProduct();
                if (!GroceryListing.isListed(product)) {
                    throw new ApiException(ErrorCode.GROCERY_PRODUCT_NOT_FOUND);
                }
                requireAvailable(product, quantity);
            }
            item.setQuantity(quantity);
        }
        cartRepository.flush();
        return view(cart);
    }

    @Transactional
    public CartResponse removeItem(UUID userId, UUID productId) {
        return updateItem(userId, productId, 0);
    }

    @Transactional
    public CartResponse clear(UUID userId) {
        Customer customer = customerService.lockMyCustomer(userId);
        cartRepository.findByCustomerId(customer.getId()).ifPresent(cart -> {
            cart.getItems().clear();
            cart.setCenter(null);
            cartRepository.flush();
        });
        return emptyView();
    }

    // ---------------------------------------------------------------- helpers

    private void remove(GroceryCart cart, GroceryCartItem item) {
        cart.getItems().remove(item);
        if (cart.getItems().isEmpty()) {
            cart.setCenter(null);
        }
    }

    private GroceryCart cartFor(Customer customer) {
        return cartRepository.findByCustomerId(customer.getId()).orElseGet(() -> {
            GroceryCart cart = new GroceryCart();
            cart.setCustomer(customer);
            return cart;
        });
    }

    private static void requireAvailable(GroceryProduct product, int quantity) {
        int max = product.maxOrderQuantity();
        if (quantity <= max) {
            return;
        }
        if (product.getStockQuantity() == 0) {
            throw new ApiException(ErrorCode.INSUFFICIENT_STOCK, product.getName() + " is out of stock.");
        }
        throw new ApiException(ErrorCode.INSUFFICIENT_STOCK,
                "Only " + max + " unit(s) of " + product.getName() + " can be ordered.");
    }

    private CartResponse view(GroceryCart cart) {
        if (cart.getItems().isEmpty() || cart.getCenter() == null) {
            return emptyView();
        }
        FulfilmentCenter center = cart.getCenter();
        boolean openNow = center.isOpenAt(LocalTime.now(GroceryStorefrontService.ZONE));
        List<CartResponse.Item> items = new ArrayList<>();
        BigDecimal itemTotal = BigDecimal.ZERO;
        BigDecimal mrpTotal = BigDecimal.ZERO;
        int units = 0;
        boolean allAvailable = true;
        for (GroceryCartItem cartItem : cart.getItems()) {
            GroceryProduct p = cartItem.getProduct();
            int quantity = cartItem.getQuantity();
            CartResponse.ItemIssue issue = issueOf(p, quantity);
            boolean available = issue == null;
            BigDecimal mrp = p.getMrp() != null ? p.getMrp() : p.getPrice();
            BigDecimal lineTotal = GroceryPricing.money(p.getPrice().multiply(BigDecimal.valueOf(quantity)));
            if (available) {
                itemTotal = itemTotal.add(lineTotal);
                mrpTotal = mrpTotal.add(mrp.multiply(BigDecimal.valueOf(quantity)));
                units += quantity;
            } else {
                allAvailable = false;
            }
            items.add(new CartResponse.Item(p.getId(), p.getName(), p.getBrand(), p.packSize(), p.getImageUrl(),
                    p.getFoodType(), p.getPrice(), mrp, quantity, lineTotal, available,
                    GroceryListing.isListed(p) ? p.maxOrderQuantity() : 0, issue));
        }
        List<CartResponse.IssueMessage> messages = new ArrayList<>();
        if (!openNow) {
            messages.add(new CartResponse.IssueMessage(CartResponse.Issue.STORE_CLOSED,
                    center.getCenterName() + " is closed right now. Please try again during store hours."));
        }
        if (!allAvailable) {
            messages.add(new CartResponse.IssueMessage(CartResponse.Issue.ITEMS_UNAVAILABLE,
                    "Some items are unavailable. Remove them or reduce the quantity to continue."));
        }
        if (!pricing.meetsMinimum(itemTotal)) {
            BigDecimal minimum = pricing.minOrderValue();
            messages.add(new CartResponse.IssueMessage(CartResponse.Issue.MIN_ORDER_VALUE_NOT_MET,
                    "Add items worth " + GroceryPricing.rupees(minimum.subtract(itemTotal))
                            + " more to place the order (minimum order " + GroceryPricing.rupees(minimum) + ")."));
        }
        List<CartResponse.Issue> issues = messages.stream().map(CartResponse.IssueMessage::code).toList();
        return new CartResponse(new CartResponse.Store(center.getId(), center.getCenterName(), center.getImageUrl(),
                openNow), items, units, pricing.bill(itemTotal, mrpTotal), issues.isEmpty(), issues, messages);
    }

    private static CartResponse.ItemIssue issueOf(GroceryProduct product, int quantity) {
        if (!GroceryListing.isListed(product)) {
            return CartResponse.ItemIssue.NOT_AVAILABLE;
        }
        if (product.getStockQuantity() == 0) {
            return CartResponse.ItemIssue.OUT_OF_STOCK;
        }
        return quantity > product.maxOrderQuantity() ? CartResponse.ItemIssue.QUANTITY_EXCEEDS_AVAILABLE : null;
    }

    private CartResponse emptyView() {
        return new CartResponse(null, List.of(), 0, pricing.bill(BigDecimal.ZERO, BigDecimal.ZERO), false,
                List.of(CartResponse.Issue.EMPTY),
                List.of(new CartResponse.IssueMessage(CartResponse.Issue.EMPTY, "Your cart is empty.")));
    }
}

