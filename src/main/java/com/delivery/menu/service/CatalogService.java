package com.delivery.menu.service;

import com.delivery.common.exception.ApiException;
import com.delivery.common.exception.ErrorCode;
import com.delivery.common.util.Geo;
import com.delivery.fleet.model.VerificationStatus;
import com.delivery.menu.dto.CatalogItemSearchResult;
import com.delivery.menu.dto.CatalogVendorResponse;
import com.delivery.menu.dto.MenuItemResponse;
import com.delivery.menu.dto.MenuResponse;
import com.delivery.menu.model.FoodType;
import com.delivery.menu.model.MenuItem;
import com.delivery.menu.repository.MenuItemRepository;
import com.delivery.merchant.model.FoodPreference;
import com.delivery.merchant.model.FoodVendor;
import com.delivery.merchant.repository.FoodVendorRepository;
import com.delivery.user.dto.PageResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Customer-facing food catalog: nearby outlets, outlet storefront, menu and dish search. Only ACTIVE (admin
 * approved) outlets are visible; hidden categories / items are never returned.
 */
@Service
@RequiredArgsConstructor
public class CatalogService {

    /** Outlet hours are local (India) times. */
    public static final ZoneId ZONE = ZoneId.of("Asia/Kolkata");
    public static final double DEFAULT_RADIUS_KM = 7.0;
    public static final double MAX_RADIUS_KM = 20.0;

    /** Closest outlets considered for the cross-outlet dish search. */
    static final int MAX_SEARCH_VENDORS = 300;
    static final int MIN_QUERY_LENGTH = 2;
    static final int MAX_QUERY_LENGTH = 100;

    /** ~15 km/h average city riding speed. */
    private static final double TRAVEL_MINUTES_PER_KM = 4.0;
    /** Pick-up and hand-over time added to every estimate. */
    private static final int HANDOVER_MINUTES = 5;

    private final FoodVendorRepository vendorRepository;
    private final MenuItemRepository itemRepository;
    private final MenuService menuService;
    private final Clock clock = Clock.system(ZONE);

    /** How nearby outlets are ordered (outlets open now always come first). */
    public enum VendorSort {
        DISTANCE,
        DELIVERY_TIME
    }

    /** Nearby-outlet search filters; all optional except the location. */
    public record NearbyQuery(double latitude, double longitude, Double radiusKm, String cuisine, String q,
                              boolean vegOnly, boolean openNowOnly, VendorSort sort) {
    }

    private record Located(FoodVendor vendor, double distanceKm) {
    }

    // ---------------------------------------------------------------- outlets

    @Transactional(readOnly = true)
    public PageResponse<CatalogVendorResponse> nearbyVendors(NearbyQuery query, Pageable pageable) {
        LocalTime now = LocalTime.now(clock);
        String cuisine = query.cuisine() == null || query.cuisine().isBlank() ? null
                : query.cuisine().trim().toLowerCase(Locale.ROOT);
        String text = normalizeOptionalQuery(query.q());

        Comparator<Located> order = Comparator.comparing((Located l) -> !isOpen(l.vendor(), now));
        order = query.sort() == VendorSort.DELIVERY_TIME
                ? order.thenComparingInt(l -> estimatedMinutes(l.vendor(), l.distanceKm()))
                : order;
        order = order.thenComparingDouble(Located::distanceKm);

        List<Located> matches = locate(query.latitude(), query.longitude(), query.radiusKm()).stream()
                .filter(l -> !query.vegOnly() || l.vendor().getFoodPreference() == FoodPreference.PURE_VEG)
                .filter(l -> !query.openNowOnly() || isOpen(l.vendor(), now))
                .filter(l -> cuisine == null || l.vendor().getCuisines().stream()
                        .anyMatch(c -> c.toLowerCase(Locale.ROOT).equals(cuisine)))
                .filter(l -> text == null || matchesText(l.vendor(), text))
                .sorted(order)
                .toList();

        int from = (int) Math.min(pageable.getOffset(), matches.size());
        int to = Math.min(from + pageable.getPageSize(), matches.size());
        List<CatalogVendorResponse> content = matches.subList(from, to).stream()
                .map(l -> view(l.vendor(), now, l.distanceKm()))
                .toList();
        return PageResponse.from(new PageImpl<>(content, PageRequest.of(pageable.getPageNumber(), pageable.getPageSize()),
                matches.size()));
    }

    /** Storefront of an outlet; distance and delivery estimate only when a location is given. */
    @Transactional(readOnly = true)
    public CatalogVendorResponse getVendor(UUID vendorId, Double latitude, Double longitude) {
        FoodVendor vendor = visibleVendor(vendorId);
        LocalTime now = LocalTime.now(clock);
        if (latitude == null || longitude == null) {
            return CatalogVendorResponse.from(vendor, isOpen(vendor, now), null, null);
        }
        validateLocation(latitude, longitude);
        return view(vendor, now, distanceKm(latitude, longitude, vendor));
    }

    // ---------------------------------------------------------------- menu

    @Transactional(readOnly = true)
    public MenuResponse getMenu(UUID vendorId, boolean vegOnly) {
        visibleVendor(vendorId);
        return menuService.menuOf(vendorId, true, vegOnly);
    }

    /** Dishes of one outlet whose name, description or tags contain the query. */
    @Transactional(readOnly = true)
    public List<MenuItemResponse> searchMenu(UUID vendorId, String q, boolean vegOnly) {
        String text = normalizeQuery(q);
        return getMenu(vendorId, vegOnly).categories().stream()
                .flatMap(c -> c.items().stream())
                .filter(i -> contains(i.name(), text) || contains(i.description(), text)
                        || i.tags().stream().anyMatch(t -> contains(t, text)))
                .sorted(Comparator.comparing((MenuItemResponse i) -> !i.available()))
                .toList();
    }

    /** Dishes matching the query across the outlets near the location (closest outlets considered first). */
    @Transactional(readOnly = true)
    public PageResponse<CatalogItemSearchResult> searchItems(String q, double latitude, double longitude,
                                                             Double radiusKm, boolean vegOnly, Pageable pageable) {
        String text = normalizeQuery(q);
        LocalTime now = LocalTime.now(clock);
        List<Located> nearby = locate(latitude, longitude, radiusKm).stream()
                .sorted(Comparator.comparingDouble(Located::distanceKm))
                .limit(MAX_SEARCH_VENDORS)
                .toList();
        Pageable page = PageRequest.of(pageable.getPageNumber(), pageable.getPageSize(),
                Sort.by("name").and(Sort.by("id")));
        if (nearby.isEmpty()) {
            return PageResponse.from(Page.empty(page));
        }
        Map<UUID, Located> byId = nearby.stream()
                .collect(Collectors.toMap(l -> l.vendor().getId(), Function.identity()));
        Page<MenuItem> items = itemRepository.searchListed(byId.keySet(), "%" + escapeLike(text) + "%",
                vegOnly ? FoodType.VEG : null, page);
        return PageResponse.from(items.map(item -> {
            Located located = byId.get(item.getVendor().getId());
            return new CatalogItemSearchResult(MenuItemResponse.from(item),
                    view(located.vendor(), now, located.distanceKm()));
        }));
    }

    // ---------------------------------------------------------------- rules

    /** Accepting orders and within opening hours; no hours = open 24 hours; closing before opening = past midnight. */
    static boolean isOpen(FoodVendor vendor, LocalTime now) {
        return vendor.isOpenAt(now);
    }

    static int estimatedMinutes(FoodVendor vendor, double distanceKm) {
        return vendor.getAvgPreparationMinutes() + (int) Math.ceil(distanceKm * TRAVEL_MINUTES_PER_KM) + HANDOVER_MINUTES;
    }

    // ---------------------------------------------------------------- helpers

    /** ACTIVE outlets within the radius (bounding box in the database, exact distance here). */
    private List<Located> locate(double latitude, double longitude, Double radiusKm) {
        validateLocation(latitude, longitude);
        double radius = radiusKm == null ? DEFAULT_RADIUS_KM : radiusKm;
        if (radius <= 0 || radius > MAX_RADIUS_KM) {
            throw new ApiException(ErrorCode.VALIDATION_FAILED,
                    "radiusKm must be greater than 0 and at most " + MAX_RADIUS_KM + ".");
        }
        Geo.BoundingBox box = Geo.BoundingBox.around(latitude, longitude, radius);
        return vendorRepository.findInBoundingBox(VerificationStatus.ACTIVE, box.minLatitude(), box.maxLatitude(),
                        box.minLongitude(), box.maxLongitude()).stream()
                .map(v -> new Located(v, distanceKm(latitude, longitude, v)))
                .filter(l -> l.distanceKm() <= radius)
                .toList();
    }

    private FoodVendor visibleVendor(UUID vendorId) {
        return vendorRepository.findById(vendorId)
                .filter(FoodVendor::isActive)
                .orElseThrow(() -> new ApiException(ErrorCode.FOOD_VENDOR_NOT_FOUND));
    }

    private static CatalogVendorResponse view(FoodVendor vendor, LocalTime now, double distanceKm) {
        return CatalogVendorResponse.from(vendor, isOpen(vendor, now),
                BigDecimal.valueOf(distanceKm).setScale(2, RoundingMode.HALF_UP), estimatedMinutes(vendor, distanceKm));
    }

    private static double distanceKm(double latitude, double longitude, FoodVendor vendor) {
        return Geo.distanceKm(latitude, longitude, vendor.getLatitude().doubleValue(), vendor.getLongitude().doubleValue());
    }

    private static boolean matchesText(FoodVendor vendor, String text) {
        return contains(vendor.getOutletName(), text) || vendor.getCuisines().stream().anyMatch(c -> contains(c, text));
    }

    private static boolean contains(String value, String lowerCaseText) {
        return value != null && value.toLowerCase(Locale.ROOT).contains(lowerCaseText);
    }

    private static void validateLocation(double latitude, double longitude) {
        if (!Geo.isValidLocation(latitude, longitude)) {
            throw new ApiException(ErrorCode.VALIDATION_FAILED,
                    "latitude must be between -90 and 90 and longitude between -180 and 180.");
        }
    }

    /** Required search text: trimmed, lower-cased, 2 - 100 characters. */
    private static String normalizeQuery(String q) {
        String text = normalizeOptionalQuery(q);
        if (text == null || text.length() < MIN_QUERY_LENGTH) {
            throw new ApiException(ErrorCode.VALIDATION_FAILED,
                    "q must contain at least " + MIN_QUERY_LENGTH + " characters.");
        }
        return text;
    }

    private static String normalizeOptionalQuery(String q) {
        if (q == null || q.isBlank()) {
            return null;
        }
        String text = q.trim().replaceAll("\\s+", " ").toLowerCase(Locale.ROOT);
        if (text.length() > MAX_QUERY_LENGTH) {
            throw new ApiException(ErrorCode.VALIDATION_FAILED, "q must not be longer than " + MAX_QUERY_LENGTH + " characters.");
        }
        return text;
    }

    /** Escapes LIKE wildcards with the escape character {@code !} used by {@link MenuItemRepository#searchListed}. */
    static String escapeLike(String text) {
        return text.replace("!", "!!").replace("%", "!%").replace("_", "!_");
    }

}

