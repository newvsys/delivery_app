package com.delivery.grocery.service;

import com.delivery.common.exception.ApiException;
import com.delivery.common.exception.ErrorCode;
import com.delivery.common.util.Geo;
import com.delivery.fleet.model.VerificationStatus;
import com.delivery.grocery.dto.CatalogProductResponse;
import com.delivery.grocery.dto.CatalogStoreResponse;
import com.delivery.grocery.dto.GroceryCategoryResponse;
import com.delivery.grocery.dto.GrocerySearchResponse;
import com.delivery.grocery.model.GroceryCategory;
import com.delivery.grocery.model.GroceryProduct;
import com.delivery.grocery.repository.GroceryCategoryRepository;
import com.delivery.grocery.repository.GroceryProductRepository;
import com.delivery.grocery.repository.GroceryProductSpecs;
import com.delivery.menu.model.FoodType;
import com.delivery.merchant.model.FulfilmentCenter;
import com.delivery.merchant.repository.FulfilmentCenterRepository;
import com.delivery.user.dto.PageResponse;
import jakarta.persistence.criteria.Order;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.data.jpa.repository.query.QueryUtils;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Customer-facing instant grocery storefront (Instamart style): the dark store serving the customer's location,
 * its category tree, product listing / search and product details. Only ACTIVE centers and listed (active)
 * categories / products are returned.
 */
@Service
@RequiredArgsConstructor
public class GroceryStorefrontService {

    public static final ZoneId ZONE = ZoneId.of("Asia/Kolkata");
    /** Largest service radius a center can configure (see center settings). */
    static final double MAX_SERVICE_RADIUS_KM = 15.0;
    /** ~15 km/h average city riding speed. */
    private static final double TRAVEL_MINUTES_PER_KM = 4.0;
    private static final int HANDOVER_MINUTES = 2;

    private final FulfilmentCenterRepository centerRepository;
    private final GroceryCategoryRepository categoryRepository;
    private final GroceryProductRepository productRepository;
    private final Clock clock = Clock.system(ZONE);

    /** Product list order. RELEVANCE = shelf order set by the center. */
    public enum ProductSort {
        RELEVANCE,
        PRICE_LOW_TO_HIGH,
        PRICE_HIGH_TO_LOW,
        NAME
    }

    private record Candidate(FulfilmentCenter center, double distanceKm) {
    }

    // ---------------------------------------------------------------- store

    /**
     * The dark store that delivers to the location: among ACTIVE centers whose service radius covers it, open
     * stores first, then the closest one. 404 GROCERY_NOT_SERVICEABLE when no center covers the location.
     */
    @Transactional(readOnly = true)
    public CatalogStoreResponse storeFor(double latitude, double longitude) {
        validateLocation(latitude, longitude);
        LocalTime now = LocalTime.now(clock);
        Geo.BoundingBox box = Geo.BoundingBox.around(latitude, longitude, MAX_SERVICE_RADIUS_KM);
        return centerRepository.findInBoundingBox(VerificationStatus.ACTIVE, box.minLatitude(), box.maxLatitude(),
                        box.minLongitude(), box.maxLongitude()).stream()
                .map(c -> new Candidate(c, distanceKm(latitude, longitude, c)))
                .filter(c -> c.distanceKm() <= c.center().getServiceRadiusKm().doubleValue())
                .min(Comparator.comparing((Candidate c) -> !c.center().isOpenAt(now))
                        .thenComparingDouble(Candidate::distanceKm))
                .map(c -> view(c.center(), now, c.distanceKm()))
                .orElseThrow(() -> new ApiException(ErrorCode.GROCERY_NOT_SERVICEABLE));
    }

    /** Store details; distance and delivery estimate only when a location is given. */
    @Transactional(readOnly = true)
    public CatalogStoreResponse getStore(UUID centerId, Double latitude, Double longitude) {
        FulfilmentCenter center = visibleCenter(centerId);
        LocalTime now = LocalTime.now(clock);
        if (latitude == null || longitude == null) {
            return CatalogStoreResponse.from(center, center.isOpenAt(now), null, null);
        }
        validateLocation(latitude, longitude);
        return view(center, now, distanceKm(latitude, longitude, center));
    }

    // ---------------------------------------------------------------- catalog

    /** Listed categories (with listed subcategories) that contain at least one listed product. */
    @Transactional(readOnly = true)
    public List<GroceryCategoryResponse> categories(UUID centerId) {
        visibleCenter(centerId);
        return GroceryCatalogService.categoryTree(
                categoryRepository.findByCenterIdOrderByDisplayOrderAscCreatedAtAsc(centerId),
                GroceryCatalogService.productCounts(productRepository, centerId, true),
                GroceryCategory::isActive, true);
    }

    /**
     * Listed products, optionally in one category (including its subcategories) and / or matching the text
     * (name, brand, description). In-stock products come first.
     */
    @Transactional(readOnly = true)
    public PageResponse<CatalogProductResponse> products(UUID centerId, UUID categoryId, String q, boolean vegOnly,
                                                         boolean inStockOnly, ProductSort sort, Pageable pageable) {
        visibleCenter(centerId);
        Set<UUID> categoryIds = listedCategoryIds(centerId, categoryId);
        if (categoryIds.isEmpty()) {
            return PageResponse.from(Page.empty(pageable));
        }
        Specification<GroceryProduct> spec = GroceryProductSpecs.ofCenter(centerId)
                .and(GroceryProductSpecs.active())
                .and(GroceryProductSpecs.inCategories(categoryIds));
        String text = GroceryCatalogService.normalizeText(q);
        if (text != null) {
            if (text.length() < 2) {
                throw new ApiException(ErrorCode.VALIDATION_FAILED, "q must contain at least 2 characters.");
            }
            spec = spec.and(GroceryProductSpecs.matches(text));
        }
        if (vegOnly) {
            spec = spec.and((root, query, cb) -> cb.equal(root.get("foodType"), FoodType.VEG));
        }
        if (inStockOnly) {
            spec = spec.and((root, query, cb) -> cb.greaterThan(root.get("stockQuantity"), 0));
        }
        // in-stock products first, then the requested order (applied to the select query only, not the count query)
        spec = spec.and((root, query, cb) -> {
            if (query.getResultType() != Long.class && query.getResultType() != long.class) {
                List<Order> orders = new ArrayList<>();
                orders.add(cb.asc(cb.selectCase().when(cb.greaterThan(root.get("stockQuantity"), 0), 0).otherwise(1)));
                orders.addAll(QueryUtils.toOrders(sortOf(sort), root, cb));
                query.orderBy(orders);
            }
            return null;
        });
        // unsorted page: the ordering above is kept
        Pageable page = PageRequest.of(pageable.getPageNumber(), pageable.getPageSize());
        return PageResponse.from(productRepository.findAll(spec, page).map(CatalogProductResponse::from));
    }

    @Transactional(readOnly = true)
    public CatalogProductResponse product(UUID centerId, UUID productId) {
        visibleCenter(centerId);
        GroceryProduct product = productRepository.findByIdAndCenterId(productId, centerId)
                .filter(GroceryProduct::isActive)
                .filter(p -> listedCategoryIds(centerId, null).contains(p.getCategory().getId()))
                .orElseThrow(() -> new ApiException(ErrorCode.GROCERY_PRODUCT_NOT_FOUND));
        return CatalogProductResponse.from(product);
    }

    /**
     * Instamart-style search: finds the dark store delivering to the location and searches its listed products
     * (name, brand, description). {@code q} needs at least 2 characters.
     */
    @Transactional(readOnly = true)
    public GrocerySearchResponse searchNear(double latitude, double longitude, String q, boolean vegOnly,
                                            boolean inStockOnly, ProductSort sort, Pageable pageable) {
        if (GroceryCatalogService.normalizeText(q) == null) {
            throw new ApiException(ErrorCode.VALIDATION_FAILED, "q must contain at least 2 characters.");
        }
        CatalogStoreResponse store = storeFor(latitude, longitude);
        return new GrocerySearchResponse(store,
                products(store.id(), null, q, vegOnly, inStockOnly, sort, pageable));
    }

    // ---------------------------------------------------------------- helpers

    /**
     * Ids of listed categories (active, with an active parent); restricted to {@code categoryId} and its
     * subcategories when given (404 if that category is not listed).
     */
    private Set<UUID> listedCategoryIds(UUID centerId, UUID categoryId) {
        List<GroceryCategory> all = categoryRepository.findByCenterIdOrderByDisplayOrderAscCreatedAtAsc(centerId);
        Map<UUID, GroceryCategory> byId = new HashMap<>();
        all.forEach(c -> byId.put(c.getId(), c));
        Set<UUID> listed = new HashSet<>();
        for (GroceryCategory c : all) {
            GroceryCategory parent = c.getParentId() == null ? null : byId.get(c.getParentId());
            if (c.isActive() && (parent == null || parent.isActive())) {
                listed.add(c.getId());
            }
        }
        if (categoryId == null) {
            return listed;
        }
        if (!listed.contains(categoryId)) {
            throw new ApiException(ErrorCode.GROCERY_CATEGORY_NOT_FOUND);
        }
        Set<UUID> selected = new HashSet<>();
        selected.add(categoryId);
        for (GroceryCategory c : all) {
            if (categoryId.equals(c.getParentId()) && listed.contains(c.getId())) {
                selected.add(c.getId());
            }
        }
        return selected;
    }

    private static Sort sortOf(ProductSort sort) {
        Sort order = switch (sort == null ? ProductSort.RELEVANCE : sort) {
            case PRICE_LOW_TO_HIGH -> Sort.by("price").and(Sort.by("name"));
            case PRICE_HIGH_TO_LOW -> Sort.by(Sort.Direction.DESC, "price").and(Sort.by("name"));
            case NAME -> Sort.by("name");
            case RELEVANCE -> Sort.by("displayOrder").and(Sort.by("name"));
        };
        return order.and(Sort.by("id"));
    }

    private FulfilmentCenter visibleCenter(UUID centerId) {
        return centerRepository.findById(centerId)
                .filter(FulfilmentCenter::isActive)
                .orElseThrow(() -> new ApiException(ErrorCode.FULFILMENT_CENTER_NOT_FOUND));
    }

    private static CatalogStoreResponse view(FulfilmentCenter center, LocalTime now, double distanceKm) {
        int minutes = center.getAvgDispatchMinutes() + (int) Math.ceil(distanceKm * TRAVEL_MINUTES_PER_KM)
                + HANDOVER_MINUTES;
        return CatalogStoreResponse.from(center, center.isOpenAt(now),
                BigDecimal.valueOf(distanceKm).setScale(2, RoundingMode.HALF_UP), minutes);
    }

    private static double distanceKm(double latitude, double longitude, FulfilmentCenter center) {
        return Geo.distanceKm(latitude, longitude, center.getLatitude().doubleValue(), center.getLongitude().doubleValue());
    }

    private static void validateLocation(double latitude, double longitude) {
        if (!Geo.isValidLocation(latitude, longitude)) {
            throw new ApiException(ErrorCode.VALIDATION_FAILED,
                    "latitude must be between -90 and 90 and longitude between -180 and 180.");
        }
    }
}



