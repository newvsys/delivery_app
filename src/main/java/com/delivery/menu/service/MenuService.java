package com.delivery.menu.service;

import com.delivery.common.exception.ApiException;
import com.delivery.common.exception.ErrorCode;
import com.delivery.menu.dto.MenuCategoryRequest;
import com.delivery.menu.dto.MenuCategoryResponse;
import com.delivery.menu.dto.MenuItemRequest;
import com.delivery.menu.dto.MenuItemResponse;
import com.delivery.menu.dto.MenuItemVariantRequest;
import com.delivery.menu.dto.MenuResponse;
import com.delivery.menu.dto.ReorderRequest;
import com.delivery.menu.model.FoodType;
import com.delivery.menu.model.MenuCategory;
import com.delivery.menu.model.MenuItem;
import com.delivery.menu.model.MenuItemVariant;
import com.delivery.menu.repository.MenuCategoryRepository;
import com.delivery.menu.repository.MenuItemRepository;
import com.delivery.merchant.model.FoodVendor;
import com.delivery.merchant.repository.FoodVendorRepository;
import com.delivery.storage.model.FilePurpose;
import com.delivery.storage.model.StoredFile;
import com.delivery.storage.service.FileStorageService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Menu (catalog) management of the signed-in food vendor: categories, items, variants, stock and photos.
 * Vendors can build their menu while their onboarding is still under review; customers only see the menus of
 * ACTIVE outlets (see {@link CatalogService}).
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class MenuService {

    public static final int MAX_CATEGORIES = 50;
    public static final int MAX_ITEMS = 500;

    private final FoodVendorRepository vendorRepository;
    private final MenuCategoryRepository categoryRepository;
    private final MenuItemRepository itemRepository;
    private final FileStorageService fileStorageService;

    // ---------------------------------------------------------------- menu

    /** Full menu including hidden categories / items and out-of-stock items. */
    @Transactional(readOnly = true)
    public MenuResponse getMyMenu(UUID userId) {
        return menuOf(myVendor(userId).getId(), false, false);
    }

    // ---------------------------------------------------------------- categories

    @Transactional(readOnly = true)
    public MenuCategoryResponse getCategory(UUID userId, UUID categoryId) {
        FoodVendor vendor = myVendor(userId);
        return categoryView(findCategory(vendor, categoryId));
    }

    @Transactional
    public MenuCategoryResponse createCategory(UUID userId, MenuCategoryRequest request) {
        FoodVendor vendor = myVendor(userId);
        long count = categoryRepository.countByVendorId(vendor.getId());
        if (count >= MAX_CATEGORIES) {
            throw new ApiException(ErrorCode.LIMIT_REACHED, "A menu can have at most " + MAX_CATEGORIES + " categories.");
        }
        String name = clean(request.name());
        if (categoryRepository.existsByVendorIdAndNameKey(vendor.getId(), MenuCategory.keyOf(name))) {
            throw new ApiException(ErrorCode.MENU_CATEGORY_ALREADY_EXISTS);
        }
        MenuCategory category = new MenuCategory();
        category.setVendor(vendor);
        category.setName(name);
        category.setDescription(blankToNull(request.description()));
        category.setDisplayOrder(request.displayOrder() != null ? request.displayOrder() : (int) count);
        category.setActive(!Boolean.FALSE.equals(request.active()));
        category = categoryRepository.saveAndFlush(category);
        log.info("Menu category created: vendorId={} categoryId={}", vendor.getId(), category.getId());
        return MenuCategoryResponse.from(category, List.of());
    }

    /** Replaces name and description; displayOrder / active are only changed when given. */
    @Transactional
    public MenuCategoryResponse updateCategory(UUID userId, UUID categoryId, MenuCategoryRequest request) {
        FoodVendor vendor = myVendor(userId);
        MenuCategory category = findCategory(vendor, categoryId);
        String name = clean(request.name());
        if (categoryRepository.existsByVendorIdAndNameKeyAndIdNot(vendor.getId(), MenuCategory.keyOf(name), categoryId)) {
            throw new ApiException(ErrorCode.MENU_CATEGORY_ALREADY_EXISTS);
        }
        category.setName(name);
        category.setDescription(blankToNull(request.description()));
        if (request.displayOrder() != null) {
            category.setDisplayOrder(request.displayOrder());
        }
        if (request.active() != null) {
            category.setActive(request.active());
        }
        categoryRepository.flush();
        log.info("Menu category updated: vendorId={} categoryId={}", vendor.getId(), categoryId);
        return categoryView(category);
    }

    /** Only empty categories can be deleted (move or delete the items first). */
    @Transactional
    public void deleteCategory(UUID userId, UUID categoryId) {
        FoodVendor vendor = myVendor(userId);
        MenuCategory category = findCategory(vendor, categoryId);
        if (itemRepository.existsByCategoryId(categoryId)) {
            throw new ApiException(ErrorCode.MENU_CATEGORY_NOT_EMPTY);
        }
        categoryRepository.delete(category);
        categoryRepository.flush();
        log.info("Menu category deleted: vendorId={} categoryId={}", vendor.getId(), categoryId);
    }

    /** Sets the category order; the request must list every category of the outlet exactly once. */
    @Transactional
    public MenuResponse reorderCategories(UUID userId, ReorderRequest request) {
        FoodVendor vendor = myVendor(userId);
        Map<UUID, MenuCategory> categories = categoryRepository
                .findByVendorIdOrderByDisplayOrderAscCreatedAtAsc(vendor.getId()).stream()
                .collect(Collectors.toMap(MenuCategory::getId, Function.identity()));
        if (request.ids().size() != categories.size() || !categories.keySet().equals(new HashSet<>(request.ids()))) {
            throw new ApiException(ErrorCode.VALIDATION_FAILED,
                    "ids must contain every category of the menu exactly once.");
        }
        for (int i = 0; i < request.ids().size(); i++) {
            categories.get(request.ids().get(i)).setDisplayOrder(i);
        }
        categoryRepository.flush();
        log.info("Menu categories reordered: vendorId={}", vendor.getId());
        return menuOf(vendor.getId(), false, false);
    }

    // ---------------------------------------------------------------- items

    @Transactional(readOnly = true)
    public MenuItemResponse getItem(UUID userId, UUID itemId) {
        return MenuItemResponse.from(findItem(myVendor(userId), itemId));
    }

    @Transactional
    public MenuItemResponse createItem(UUID userId, MenuItemRequest request) {
        FoodVendor vendor = myVendor(userId);
        if (itemRepository.countByVendorId(vendor.getId()) >= MAX_ITEMS) {
            throw new ApiException(ErrorCode.LIMIT_REACHED, "A menu can have at most " + MAX_ITEMS + " items.");
        }
        MenuItem item = new MenuItem();
        item.setVendor(vendor);
        apply(item, request, findCategory(vendor, request.categoryId()));
        if (request.imageFileId() != null) {
            item.setImage(fileStorageService.claimForUser(request.imageFileId(), FilePurpose.MENU_ITEM_IMAGE, userId));
        }
        item = itemRepository.saveAndFlush(item);
        log.info("Menu item created: vendorId={} itemId={}", vendor.getId(), item.getId());
        return MenuItemResponse.from(item);
    }

    @Transactional
    public MenuItemResponse updateItem(UUID userId, UUID itemId, MenuItemRequest request) {
        FoodVendor vendor = myVendor(userId);
        MenuItem item = findItem(vendor, itemId);
        apply(item, request, findCategory(vendor, request.categoryId()));
        if (request.imageFileId() != null
                && (item.getImage() == null || !request.imageFileId().equals(item.getImage().getId()))) {
            replaceImage(item, request.imageFileId(), userId);
        }
        itemRepository.flush();
        log.info("Menu item updated: vendorId={} itemId={}", vendor.getId(), itemId);
        return MenuItemResponse.from(item);
    }

    @Transactional
    public void deleteItem(UUID userId, UUID itemId) {
        FoodVendor vendor = myVendor(userId);
        MenuItem item = findItem(vendor, itemId);
        fileStorageService.discard(item.getImage());
        itemRepository.delete(item);
        itemRepository.flush();
        log.info("Menu item deleted: vendorId={} itemId={}", vendor.getId(), itemId);
    }

    @Transactional
    public MenuItemResponse setItemStock(UUID userId, UUID itemId, boolean inStock) {
        FoodVendor vendor = myVendor(userId);
        MenuItem item = findItem(vendor, itemId);
        item.setInStock(inStock);
        itemRepository.flush();
        log.info("Menu item inStock={}: vendorId={} itemId={}", inStock, vendor.getId(), itemId);
        return MenuItemResponse.from(item);
    }

    @Transactional
    public MenuItemResponse setVariantStock(UUID userId, UUID itemId, UUID variantId, boolean inStock) {
        FoodVendor vendor = myVendor(userId);
        MenuItem item = findItem(vendor, itemId);
        MenuItemVariant variant = item.getVariants().stream()
                .filter(v -> v.getId().equals(variantId))
                .findFirst()
                .orElseThrow(() -> new ApiException(ErrorCode.MENU_ITEM_VARIANT_NOT_FOUND));
        variant.setInStock(inStock);
        itemRepository.flush();
        log.info("Menu item variant inStock={}: vendorId={} itemId={} variantId={}", inStock, vendor.getId(), itemId,
                variantId);
        return MenuItemResponse.from(item);
    }

    /** Sets / replaces the item photo (uploaded via POST /v1/uploads, purpose MENU_ITEM_IMAGE). */
    @Transactional
    public MenuItemResponse updateItemImage(UUID userId, UUID itemId, UUID fileId) {
        FoodVendor vendor = myVendor(userId);
        MenuItem item = findItem(vendor, itemId);
        replaceImage(item, fileId, userId);
        itemRepository.flush();
        log.info("Menu item image updated: vendorId={} itemId={}", vendor.getId(), itemId);
        return MenuItemResponse.from(item);
    }

    @Transactional
    public MenuItemResponse removeItemImage(UUID userId, UUID itemId) {
        FoodVendor vendor = myVendor(userId);
        MenuItem item = findItem(vendor, itemId);
        fileStorageService.discard(item.getImage());
        item.setImage(null);
        itemRepository.flush();
        log.info("Menu item image removed: vendorId={} itemId={}", vendor.getId(), itemId);
        return MenuItemResponse.from(item);
    }

    // ---------------------------------------------------------------- shared with the customer catalog

    /**
     * Menu of an outlet in display order. {@code listedOnly} drops hidden categories / items and empty categories
     * and lists unavailable (out of stock) items last within their category; {@code vegOnly} keeps only VEG items.
     */
    MenuResponse menuOf(UUID vendorId, boolean listedOnly, boolean vegOnly) {
        Map<UUID, List<MenuItemResponse>> itemsByCategory = new HashMap<>();
        for (MenuItem item : itemRepository.findByVendorIdOrderByDisplayOrderAscCreatedAtAsc(vendorId)) {
            if ((listedOnly && !item.isActive()) || (vegOnly && item.getFoodType() != FoodType.VEG)) {
                continue;
            }
            itemsByCategory.computeIfAbsent(item.getCategory().getId(), id -> new ArrayList<>())
                    .add(MenuItemResponse.from(item));
        }
        List<MenuCategoryResponse> categories = new ArrayList<>();
        for (MenuCategory category : categoryRepository.findByVendorIdOrderByDisplayOrderAscCreatedAtAsc(vendorId)) {
            List<MenuItemResponse> items = itemsByCategory.getOrDefault(category.getId(), List.of());
            if (listedOnly) {
                if (!category.isActive() || items.isEmpty()) {
                    continue;
                }
                items = items.stream().sorted(Comparator.comparing(i -> !i.available())).toList();
            }
            categories.add(MenuCategoryResponse.from(category, items));
        }
        return MenuResponse.of(vendorId, categories);
    }

    // ---------------------------------------------------------------- helpers

    private void apply(MenuItem item, MenuItemRequest request, MenuCategory category) {
        item.setCategory(category);
        item.setName(clean(request.name()));
        item.setDescription(blankToNull(request.description()));
        item.setFoodType(request.foodType());
        item.setServes(request.serves());
        item.setPreparationMinutes(request.preparationMinutes());
        item.setTags(normalizeTags(request.tags()));
        item.setBestseller(Boolean.TRUE.equals(request.bestseller()));
        item.setRecommended(Boolean.TRUE.equals(request.recommended()));
        item.setInStock(!Boolean.FALSE.equals(request.inStock()));
        item.setActive(!Boolean.FALSE.equals(request.active()));
        if (request.displayOrder() != null) {
            item.setDisplayOrder(request.displayOrder());
        }
        applyVariants(item, request.variants());
        if (item.getVariants().isEmpty()) {
            item.setPrice(request.price());
            item.setMrp(request.mrp());
        } else {
            MenuItemVariant defaultVariant = item.getVariants().stream()
                    .filter(MenuItemVariant::isDefaultVariant)
                    .findFirst()
                    .orElseThrow();
            item.setPrice(defaultVariant.getPrice());
            item.setMrp(defaultVariant.getMrp());
        }
    }

    /** Replaces the variants; variants sent with their id keep it, the others are removed. */
    private static void applyVariants(MenuItem item, List<MenuItemVariantRequest> requests) {
        Map<UUID, MenuItemVariant> existing = item.getVariants().stream()
                .collect(Collectors.toMap(MenuItemVariant::getId, Function.identity()));
        List<MenuItemVariant> variants = new ArrayList<>();
        if (requests != null) {
            Set<UUID> used = new HashSet<>();
            for (int i = 0; i < requests.size(); i++) {
                MenuItemVariantRequest request = requests.get(i);
                MenuItemVariant variant;
                if (request.id() != null) {
                    variant = existing.get(request.id());
                    if (variant == null || !used.add(request.id())) {
                        throw new ApiException(ErrorCode.MENU_ITEM_VARIANT_NOT_FOUND,
                                "Variant " + request.id() + " does not belong to this item or is listed twice.");
                    }
                } else {
                    variant = new MenuItemVariant();
                    variant.setItem(item);
                }
                variant.setName(clean(request.name()));
                variant.setPrice(request.price());
                variant.setMrp(request.mrp());
                variant.setInStock(!Boolean.FALSE.equals(request.inStock()));
                variant.setDefaultVariant(Boolean.TRUE.equals(request.defaultVariant()));
                variant.setDisplayOrder(i);
                variants.add(variant);
            }
            if (!variants.isEmpty() && variants.stream().noneMatch(MenuItemVariant::isDefaultVariant)) {
                variants.get(0).setDefaultVariant(true);
            }
        }
        item.getVariants().clear();
        item.getVariants().addAll(variants);
    }

    private void replaceImage(MenuItem item, UUID fileId, UUID userId) {
        StoredFile replacement = fileStorageService.claimForUser(fileId, FilePurpose.MENU_ITEM_IMAGE, userId);
        fileStorageService.discard(item.getImage());
        item.setImage(replacement);
    }

    private MenuCategoryResponse categoryView(MenuCategory category) {
        List<MenuItemResponse> items = itemRepository
                .findByVendorIdOrderByDisplayOrderAscCreatedAtAsc(category.getVendor().getId()).stream()
                .filter(i -> Objects.equals(i.getCategory().getId(), category.getId()))
                .map(MenuItemResponse::from)
                .toList();
        return MenuCategoryResponse.from(category, items);
    }

    private FoodVendor myVendor(UUID userId) {
        return vendorRepository.findByUserId(userId)
                .orElseThrow(() -> new ApiException(ErrorCode.FOOD_VENDOR_NOT_FOUND));
    }

    /** 404 for unknown ids and for categories of other outlets. */
    private MenuCategory findCategory(FoodVendor vendor, UUID categoryId) {
        return categoryRepository.findByIdAndVendorId(categoryId, vendor.getId())
                .orElseThrow(() -> new ApiException(ErrorCode.MENU_CATEGORY_NOT_FOUND));
    }

    /** 404 for unknown ids and for items of other outlets. */
    private MenuItem findItem(FoodVendor vendor, UUID itemId) {
        return itemRepository.findByIdAndVendorId(itemId, vendor.getId())
                .orElseThrow(() -> new ApiException(ErrorCode.MENU_ITEM_NOT_FOUND));
    }

    /** Trims, collapses whitespace and removes case-insensitive duplicates (first spelling wins). */
    static List<String> normalizeTags(List<String> tags) {
        if (tags == null) {
            return new ArrayList<>();
        }
        Map<String, String> unique = new LinkedHashMap<>();
        for (String tag : tags) {
            String clean = clean(tag);
            unique.putIfAbsent(clean.toLowerCase(Locale.ROOT), clean);
        }
        return new ArrayList<>(unique.values());
    }

    static String clean(String value) {
        return value.trim().replaceAll("\\s+", " ");
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }
}

