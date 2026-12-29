package com.delivery.grocery.service;

import com.delivery.common.exception.ApiException;
import com.delivery.common.exception.ErrorCode;
import com.delivery.grocery.dto.BulkStockRequest;
import com.delivery.grocery.dto.GroceryCategoryRequest;
import com.delivery.grocery.dto.GroceryCategoryResponse;
import com.delivery.grocery.dto.GroceryProductRequest;
import com.delivery.grocery.dto.GroceryProductResponse;
import com.delivery.grocery.dto.StockUpdateRequest;
import com.delivery.grocery.model.GroceryCategory;
import com.delivery.grocery.model.GroceryProduct;
import com.delivery.grocery.model.StockStatus;
import com.delivery.grocery.model.StorageType;
import com.delivery.grocery.repository.GroceryCategoryRepository;
import com.delivery.grocery.repository.GroceryProductRepository;
import com.delivery.grocery.repository.GroceryProductSpecs;
import com.delivery.merchant.model.FulfilmentCenter;
import com.delivery.merchant.repository.FulfilmentCenterRepository;
import com.delivery.storage.model.FilePurpose;
import com.delivery.storage.model.StoredFile;
import com.delivery.storage.service.FileStorageService;
import com.delivery.user.dto.PageResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.stream.Collectors;

/**
 * Grocery catalog and inventory of the signed-in fulfilment center (dark store): categories / subcategories,
 * products (SKUs), stock on hand and images. Centers can build their catalog while onboarding is under review;
 * customers only see the catalog of ACTIVE centers (see {@link GroceryStorefrontService}).
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class GroceryCatalogService {

    public static final int MAX_CATEGORIES = 200;
    public static final int MAX_PRODUCTS = 10_000;

    private final FulfilmentCenterRepository centerRepository;
    private final GroceryCategoryRepository categoryRepository;
    private final GroceryProductRepository productRepository;
    private final FileStorageService fileStorageService;

    // ---------------------------------------------------------------- categories

    /** All categories (including hidden ones) as a tree with product counts. */
    @Transactional(readOnly = true)
    public List<GroceryCategoryResponse> listCategories(UUID userId) {
        FulfilmentCenter center = myCenter(userId);
        return categoryTree(categoryRepository.findByCenterIdOrderByDisplayOrderAscCreatedAtAsc(center.getId()),
                productCounts(productRepository, center.getId(), false), c -> true, false);
    }

    @Transactional
    public GroceryCategoryResponse createCategory(UUID userId, GroceryCategoryRequest request) {
        FulfilmentCenter center = myCenter(userId);
        long count = categoryRepository.countByCenterId(center.getId());
        if (count >= MAX_CATEGORIES) {
            throw new ApiException(ErrorCode.LIMIT_REACHED, "At most " + MAX_CATEGORIES + " categories are allowed.");
        }
        String name = clean(request.name());
        if (categoryRepository.existsByCenterIdAndNameKey(center.getId(), GroceryCategory.keyOf(name))) {
            throw new ApiException(ErrorCode.GROCERY_CATEGORY_ALREADY_EXISTS);
        }
        GroceryCategory category = new GroceryCategory();
        category.setCenter(center);
        category.setParent(parentFor(center, null, request.parentId()));
        category.setName(name);
        category.setDescription(blankToNull(request.description()));
        category.setDisplayOrder(request.displayOrder() != null ? request.displayOrder() : (int) count);
        category.setActive(!Boolean.FALSE.equals(request.active()));
        if (request.imageFileId() != null) {
            category.setImage(fileStorageService.claimForUser(request.imageFileId(), FilePurpose.GROCERY_IMAGE, userId));
        }
        category = categoryRepository.saveAndFlush(category);
        log.info("Grocery category created: centerId={} categoryId={} parentId={}", center.getId(), category.getId(),
                category.getParentId());
        return GroceryCategoryResponse.from(category, 0, List.of());
    }

    /** Replaces parent, name and description; displayOrder / active / image are only changed when given. */
    @Transactional
    public GroceryCategoryResponse updateCategory(UUID userId, UUID categoryId, GroceryCategoryRequest request) {
        FulfilmentCenter center = myCenter(userId);
        GroceryCategory category = findCategory(center, categoryId);
        String name = clean(request.name());
        if (categoryRepository.existsByCenterIdAndNameKeyAndIdNot(center.getId(), GroceryCategory.keyOf(name), categoryId)) {
            throw new ApiException(ErrorCode.GROCERY_CATEGORY_ALREADY_EXISTS);
        }
        category.setParent(parentFor(center, category, request.parentId()));
        category.setName(name);
        category.setDescription(blankToNull(request.description()));
        if (request.displayOrder() != null) {
            category.setDisplayOrder(request.displayOrder());
        }
        if (request.active() != null) {
            category.setActive(request.active());
        }
        if (request.imageFileId() != null
                && (category.getImage() == null || !request.imageFileId().equals(category.getImage().getId()))) {
            StoredFile replacement = fileStorageService.claimForUser(request.imageFileId(), FilePurpose.GROCERY_IMAGE, userId);
            fileStorageService.discard(category.getImage());
            category.setImage(replacement);
        }
        categoryRepository.flush();
        log.info("Grocery category updated: centerId={} categoryId={}", center.getId(), categoryId);
        return categoryView(center, category);
    }

    /** Only categories without products and subcategories can be deleted. */
    @Transactional
    public void deleteCategory(UUID userId, UUID categoryId) {
        FulfilmentCenter center = myCenter(userId);
        GroceryCategory category = findCategory(center, categoryId);
        if (productRepository.existsByCategoryId(categoryId) || categoryRepository.existsByParent_Id(categoryId)) {
            throw new ApiException(ErrorCode.GROCERY_CATEGORY_NOT_EMPTY);
        }
        fileStorageService.discard(category.getImage());
        categoryRepository.delete(category);
        categoryRepository.flush();
        log.info("Grocery category deleted: centerId={} categoryId={}", center.getId(), categoryId);
    }

    // ---------------------------------------------------------------- products

    /**
     * Products of the center, optionally filtered by category (including its subcategories), text (name, brand,
     * description, SKU) and stock status; sorted by name.
     */
    @Transactional(readOnly = true)
    public PageResponse<GroceryProductResponse> listProducts(UUID userId, UUID categoryId, String q,
                                                             StockStatus stockStatus, Pageable pageable) {
        FulfilmentCenter center = myCenter(userId);
        Specification<GroceryProduct> spec = GroceryProductSpecs.ofCenter(center.getId());
        if (categoryId != null) {
            GroceryCategory category = findCategory(center, categoryId);
            Set<UUID> ids = new HashSet<>();
            ids.add(category.getId());
            categoryRepository.findByCenterIdOrderByDisplayOrderAscCreatedAtAsc(center.getId()).stream()
                    .filter(c -> category.getId().equals(c.getParentId()))
                    .forEach(c -> ids.add(c.getId()));
            spec = spec.and(GroceryProductSpecs.inCategories(ids));
        }
        String text = normalizeText(q);
        if (text != null) {
            spec = spec.and(GroceryProductSpecs.matches(text));
        }
        if (stockStatus != null) {
            spec = spec.and(GroceryProductSpecs.stock(stockStatus));
        }
        Pageable page = PageRequest.of(pageable.getPageNumber(), pageable.getPageSize(),
                Sort.by("name").and(Sort.by("id")));
        return PageResponse.from(productRepository.findAll(spec, page).map(GroceryProductResponse::from));
    }

    @Transactional(readOnly = true)
    public GroceryProductResponse getProduct(UUID userId, UUID productId) {
        return GroceryProductResponse.from(findProduct(myCenter(userId), productId));
    }

    @Transactional
    public GroceryProductResponse createProduct(UUID userId, GroceryProductRequest request) {
        FulfilmentCenter center = myCenter(userId);
        if (productRepository.countByCenterId(center.getId()) >= MAX_PRODUCTS) {
            throw new ApiException(ErrorCode.LIMIT_REACHED, "At most " + MAX_PRODUCTS + " products are allowed.");
        }
        String sku = request.sku().trim().toUpperCase(Locale.ROOT);
        if (productRepository.existsByCenterIdAndSku(center.getId(), sku)) {
            throw new ApiException(ErrorCode.SKU_ALREADY_EXISTS);
        }
        GroceryProduct product = new GroceryProduct();
        product.setCenter(center);
        product.setSku(sku);
        product.setStockQuantity(request.stockQuantity() == null ? 0 : request.stockQuantity());
        apply(center, product, request);
        if (request.imageFileId() != null) {
            product.setImage(fileStorageService.claimForUser(request.imageFileId(), FilePurpose.GROCERY_IMAGE, userId));
        }
        product = productRepository.saveAndFlush(product);
        log.info("Grocery product created: centerId={} productId={} sku={}", center.getId(), product.getId(), sku);
        return GroceryProductResponse.from(product);
    }

    @Transactional
    public GroceryProductResponse updateProduct(UUID userId, UUID productId, GroceryProductRequest request) {
        FulfilmentCenter center = myCenter(userId);
        GroceryProduct product = findProduct(center, productId);
        String sku = request.sku().trim().toUpperCase(Locale.ROOT);
        if (productRepository.existsByCenterIdAndSkuAndIdNot(center.getId(), sku, productId)) {
            throw new ApiException(ErrorCode.SKU_ALREADY_EXISTS);
        }
        product.setSku(sku);
        if (request.stockQuantity() != null) {
            product.setStockQuantity(request.stockQuantity());
        }
        apply(center, product, request);
        if (request.imageFileId() != null
                && (product.getImage() == null || !request.imageFileId().equals(product.getImage().getId()))) {
            replaceImage(product, request.imageFileId(), userId);
        }
        productRepository.flush();
        log.info("Grocery product updated: centerId={} productId={}", center.getId(), productId);
        return GroceryProductResponse.from(product);
    }

    @Transactional
    public void deleteProduct(UUID userId, UUID productId) {
        FulfilmentCenter center = myCenter(userId);
        GroceryProduct product = findProduct(center, productId);
        fileStorageService.discard(product.getImage());
        productRepository.delete(product);
        productRepository.flush();
        log.info("Grocery product deleted: centerId={} productId={}", center.getId(), productId);
    }

    // ---------------------------------------------------------------- inventory

    /** Sets the stock on hand or changes it by a delta (the result must not be negative). */
    @Transactional
    public GroceryProductResponse updateStock(UUID userId, UUID productId, StockUpdateRequest request) {
        FulfilmentCenter center = myCenter(userId);
        GroceryProduct product = findProduct(center, productId);
        int previous = product.getStockQuantity();
        long next = request.quantity() != null ? request.quantity() : (long) previous + request.adjustBy();
        if (next < 0) {
            throw new ApiException(ErrorCode.INSUFFICIENT_STOCK,
                    "Only " + previous + " units are in stock; cannot adjust by " + request.adjustBy() + ".");
        }
        if (next > 1_000_000) {
            throw new ApiException(ErrorCode.VALIDATION_FAILED, "Stock must not exceed 1000000 units.");
        }
        product.setStockQuantity((int) next);
        productRepository.flush();
        log.info("Grocery stock {} -> {}: centerId={} productId={}", previous, next, center.getId(), productId);
        return GroceryProductResponse.from(product);
    }

    /** Sets the stock on hand of several products in one transaction (all or nothing). */
    @Transactional
    public List<GroceryProductResponse> bulkUpdateStock(UUID userId, BulkStockRequest request) {
        FulfilmentCenter center = myCenter(userId);
        Map<UUID, Integer> quantities = new LinkedHashMap<>();
        for (BulkStockRequest.Item item : request.items()) {
            if (quantities.put(item.productId(), item.quantity()) != null) {
                throw new ApiException(ErrorCode.VALIDATION_FAILED, "Product " + item.productId() + " is listed twice.");
            }
        }
        Map<UUID, GroceryProduct> products = productRepository.findByCenterIdAndIdIn(center.getId(), quantities.keySet())
                .stream().collect(Collectors.toMap(GroceryProduct::getId, Function.identity()));
        List<GroceryProductResponse> result = new ArrayList<>();
        for (Map.Entry<UUID, Integer> entry : quantities.entrySet()) {
            GroceryProduct product = products.get(entry.getKey());
            if (product == null) {
                throw new ApiException(ErrorCode.GROCERY_PRODUCT_NOT_FOUND, "Product " + entry.getKey() + " not found.");
            }
            product.setStockQuantity(entry.getValue());
            result.add(GroceryProductResponse.from(product));
        }
        productRepository.flush();
        log.info("Grocery bulk stock update: centerId={} products={}", center.getId(), result.size());
        return result;
    }

    /** Sets / replaces the product image (uploaded via POST /v1/uploads, purpose GROCERY_IMAGE). */
    @Transactional
    public GroceryProductResponse updateProductImage(UUID userId, UUID productId, UUID fileId) {
        FulfilmentCenter center = myCenter(userId);
        GroceryProduct product = findProduct(center, productId);
        replaceImage(product, fileId, userId);
        productRepository.flush();
        log.info("Grocery product image updated: centerId={} productId={}", center.getId(), productId);
        return GroceryProductResponse.from(product);
    }

    @Transactional
    public GroceryProductResponse removeProductImage(UUID userId, UUID productId) {
        FulfilmentCenter center = myCenter(userId);
        GroceryProduct product = findProduct(center, productId);
        fileStorageService.discard(product.getImage());
        product.setImage(null);
        productRepository.flush();
        log.info("Grocery product image removed: centerId={} productId={}", center.getId(), productId);
        return GroceryProductResponse.from(product);
    }

    // ---------------------------------------------------------------- shared with the storefront

    /** Product count per category id; only active products when {@code activeOnly}. */
    static Map<UUID, Long> productCounts(GroceryProductRepository repository, UUID centerId, boolean activeOnly) {
        return repository.countByCategory(centerId, activeOnly).stream()
                .collect(Collectors.toMap(row -> (UUID) row[0], row -> ((Number) row[1]).longValue()));
    }

    /**
     * Builds the category tree in display order. Parent counts include their subcategories' products. Categories
     * failing {@code visible} (and subcategories of invisible parents) are left out; {@code dropEmpty} also drops
     * categories without products.
     */
    static List<GroceryCategoryResponse> categoryTree(List<GroceryCategory> categories, Map<UUID, Long> counts,
                                                      Predicate<GroceryCategory> visible, boolean dropEmpty) {
        List<GroceryCategoryResponse> tree = new ArrayList<>();
        for (GroceryCategory parent : categories) {
            if (parent.getParentId() != null || !visible.test(parent)) {
                continue;
            }
            List<GroceryCategoryResponse> children = new ArrayList<>();
            for (GroceryCategory child : categories) {
                if (parent.getId().equals(child.getParentId()) && visible.test(child)) {
                    long childCount = counts.getOrDefault(child.getId(), 0L);
                    if (!dropEmpty || childCount > 0) {
                        children.add(GroceryCategoryResponse.from(child, childCount, List.of()));
                    }
                }
            }
            long total = counts.getOrDefault(parent.getId(), 0L)
                    + children.stream().mapToLong(GroceryCategoryResponse::productCount).sum();
            if (!dropEmpty || total > 0) {
                tree.add(GroceryCategoryResponse.from(parent, total, children));
            }
        }
        return tree;
    }

    // ---------------------------------------------------------------- helpers

    private void apply(FulfilmentCenter center, GroceryProduct product, GroceryProductRequest request) {
        requireStorage(center, request.storageType());
        product.setCategory(findCategory(center, request.categoryId()));
        product.setName(clean(request.name()));
        product.setBrand(request.brand() == null || request.brand().isBlank() ? null : clean(request.brand()));
        product.setDescription(blankToNull(request.description()));
        product.setBarcode(blankToNull(request.barcode()));
        product.setQuantityValue(request.quantityValue());
        product.setUnit(request.unit());
        product.setStorageType(request.storageType());
        product.setFoodType(request.foodType());
        product.setPrice(request.price());
        product.setMrp(request.mrp());
        if (request.lowStockThreshold() != null) {
            product.setLowStockThreshold(request.lowStockThreshold());
        }
        product.setMaxPerOrder(request.maxPerOrder());
        product.setTags(normalizeTags(request.tags()));
        product.setActive(!Boolean.FALSE.equals(request.active()));
        if (request.displayOrder() != null) {
            product.setDisplayOrder(request.displayOrder());
        }
    }

    private static void requireStorage(FulfilmentCenter center, StorageType storageType) {
        if ((storageType == StorageType.CHILLED && !center.isHasChilledStorage())
                || (storageType == StorageType.FROZEN && !center.isHasFrozenStorage())) {
            throw new ApiException(ErrorCode.STORAGE_NOT_SUPPORTED, "This fulfilment center has no "
                    + storageType.name().toLowerCase(Locale.ROOT) + " storage. Update the center settings first.");
        }
    }

    /**
     * Validates the requested parent: it must belong to the center, be a top-level category and differ from the
     * category itself; a category that has subcategories cannot become a subcategory.
     */
    private GroceryCategory parentFor(FulfilmentCenter center, GroceryCategory category, UUID parentId) {
        if (parentId == null) {
            return null;
        }
        GroceryCategory parent = findCategory(center, parentId);
        if (category != null && (parent.getId().equals(category.getId())
                || categoryRepository.existsByParent_Id(category.getId()))) {
            throw new ApiException(ErrorCode.VALIDATION_FAILED,
                    "A category cannot be its own parent, and a category with subcategories cannot become a subcategory.");
        }
        if (parent.getParentId() != null) {
            throw new ApiException(ErrorCode.VALIDATION_FAILED, "Subcategories cannot have subcategories.");
        }
        return parent;
    }

    private GroceryCategoryResponse categoryView(FulfilmentCenter center, GroceryCategory category) {
        List<GroceryCategory> all = categoryRepository.findByCenterIdOrderByDisplayOrderAscCreatedAtAsc(center.getId());
        Map<UUID, Long> counts = productCounts(productRepository, center.getId(), false);
        if (category.getParentId() != null) {
            return GroceryCategoryResponse.from(category, counts.getOrDefault(category.getId(), 0L), List.of());
        }
        return categoryTree(all, counts, c -> true, false).stream()
                .filter(c -> c.id().equals(category.getId()))
                .findFirst()
                .orElseThrow();
    }

    private void replaceImage(GroceryProduct product, UUID fileId, UUID userId) {
        StoredFile replacement = fileStorageService.claimForUser(fileId, FilePurpose.GROCERY_IMAGE, userId);
        fileStorageService.discard(product.getImage());
        product.setImage(replacement);
    }

    private FulfilmentCenter myCenter(UUID userId) {
        return centerRepository.findByUserId(userId)
                .orElseThrow(() -> new ApiException(ErrorCode.FULFILMENT_CENTER_NOT_FOUND));
    }

    /** 404 for unknown ids and for categories of other centers. */
    private GroceryCategory findCategory(FulfilmentCenter center, UUID categoryId) {
        return categoryRepository.findByIdAndCenterId(categoryId, center.getId())
                .orElseThrow(() -> new ApiException(ErrorCode.GROCERY_CATEGORY_NOT_FOUND));
    }

    /** 404 for unknown ids and for products of other centers. */
    private GroceryProduct findProduct(FulfilmentCenter center, UUID productId) {
        return productRepository.findByIdAndCenterId(productId, center.getId())
                .orElseThrow(() -> new ApiException(ErrorCode.GROCERY_PRODUCT_NOT_FOUND));
    }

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

    /** Optional search text: trimmed, whitespace collapsed, lower-cased; null when blank. */
    static String normalizeText(String q) {
        if (q == null || q.isBlank()) {
            return null;
        }
        String text = clean(q).toLowerCase(Locale.ROOT);
        if (text.length() > 100) {
            throw new ApiException(ErrorCode.VALIDATION_FAILED, "q must not be longer than 100 characters.");
        }
        return text;
    }

    static String clean(String value) {
        return value.trim().replaceAll("\\s+", " ");
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }
}

