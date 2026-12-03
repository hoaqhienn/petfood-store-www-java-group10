package vn.edu.dhktpm19att.group10.petfood.catalog;

import static vn.edu.dhktpm19att.group10.petfood.catalog.AdminCatalogInput.*;

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;

import com.fasterxml.jackson.databind.JsonNode;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import vn.edu.dhktpm19att.group10.petfood.account.AccountAccess;
import vn.edu.dhktpm19att.group10.petfood.catalog.AdminCatalogRepository.ProductRow;
import vn.edu.dhktpm19att.group10.petfood.catalog.AdminCatalogRepository.ProductValues;
import vn.edu.dhktpm19att.group10.petfood.catalog.CatalogDtos.AdminCategoryResponse;
import vn.edu.dhktpm19att.group10.petfood.catalog.CatalogDtos.AdminProductResponse;
import vn.edu.dhktpm19att.group10.petfood.common.ApiException;
import vn.edu.dhktpm19att.group10.petfood.common.PageResponse;

/**
 * Admin catalog management (F07, BR01–BR04). Stock changes only through signed adjustments with an audit row;
 * product and category locks follow the checkout order: categories by ascending id, then the SKU.
 */
@Service
class AdminCatalogService {
    private static final Set<String> CATEGORY_FIELDS = Set.of("name", "slug", "status", "version");
    private static final Set<String> PRODUCT_FIELDS = Set.of("categoryId", "sku", "name", "description", "species",
            "lifeStage", "brand", "weightGrams", "price", "imageUrl", "status", "version");
    private static final Set<String> CONTENT_FIELDS = Set.of("name", "description", "species", "lifeStage", "brand");

    private final AccountAccess access;
    private final AdminCatalogRepository catalog;

    AdminCatalogService(AccountAccess access, AdminCatalogRepository catalog) {
        this.access = access;
        this.catalog = catalog;
    }

    // ---- categories ----

    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public PageResponse<AdminCategoryResponse> categories(Authentication auth, String q, String status, int page, int size) {
        access.requireActiveAdmin(auth);
        checkPage(page, size, q);
        status = blankToNull(status);
        if (status != null && !STATUSES.contains(status)) throw invalidQuery();
        long total = catalog.countCategories(q, status);
        return PageResponse.of(catalog.searchCategories(q, status, size, (long) page * size),
                AdminCategoryResponse::from, page, size, total);
    }

    @Transactional(readOnly = true)
    public AdminCategoryResponse category(Authentication auth, String id) {
        access.requireActiveAdmin(auth);
        return findCategory(AdminCatalogInput.id(id, "CATEGORY_NOT_FOUND"));
    }

    @Transactional
    public AdminCategoryResponse createCategory(Authentication auth, JsonNode body) {
        access.requireActiveAdmin(auth);
        whitelist(body, CATEGORY_FIELDS);
        if (body.has("version")) throw invalid("Không gửi version khi tạo mới.");
        String name = text(body, "name", 1, 120, true);
        String slug = slug(body);
        String status = choice(body, "status", STATUSES, true);
        if (catalog.slugExists(slug, null)) throw duplicate();
        return findCategory(catalog.insertCategory(name, slug, status));
    }

    @Transactional
    public AdminCategoryResponse updateCategory(Authentication auth, String id, JsonNode body) {
        access.requireActiveAdmin(auth);
        long categoryId = AdminCatalogInput.id(id, "CATEGORY_NOT_FOUND");
        whitelist(body, CATEGORY_FIELDS);
        long version = version(body);
        var current = catalog.lockCategoryRow(categoryId).orElseThrow(AdminCatalogService::categoryNotFound);
        if (current.version() != version) throw versionConflict();
        String name = body.has("name") ? text(body, "name", 1, 120, true) : current.name();
        String slug = body.has("slug") ? slug(body) : current.slug();
        String status = body.has("status") ? choice(body, "status", STATUSES, true) : current.status();
        if (catalog.slugExists(slug, categoryId)) throw duplicate();
        catalog.updateCategory(categoryId, name, slug, status);
        return findCategory(categoryId);
    }

    /** BR04: a category with any product, hidden ones included, cannot be deleted. */
    @Transactional
    public void deleteCategory(Authentication auth, String id) {
        access.requireActiveAdmin(auth);
        long categoryId = AdminCatalogInput.id(id, "CATEGORY_NOT_FOUND");
        if (!catalog.lockCategory(categoryId)) throw categoryNotFound();
        if (catalog.countProductsIn(categoryId) > 0) {
            throw new ApiException(409, "CATEGORY_NOT_EMPTY", "Danh mục còn sản phẩm (kể cả sản phẩm ẩn) nên chưa thể xóa.");
        }
        catalog.deleteCategory(categoryId);
    }

    // ---- products ----

    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public PageResponse<AdminProductResponse> products(Authentication auth, String q, Long categoryId, String status, int page, int size) {
        access.requireActiveAdmin(auth);
        checkPage(page, size, q);
        status = blankToNull(status);
        if ((status != null && !STATUSES.contains(status)) || (categoryId != null && categoryId < 1)) {
            throw invalidQuery();
        }
        long total = catalog.countProducts(q, categoryId, status);
        return PageResponse.of(catalog.searchProducts(q, categoryId, status, size, (long) page * size),
                AdminProductResponse::from, page, size, total);
    }

    @Transactional(readOnly = true)
    public AdminProductResponse product(Authentication auth, String id) {
        access.requireActiveAdmin(auth);
        return findProduct(AdminCatalogInput.id(id, "PRODUCT_NOT_FOUND"));
    }

    @Transactional
    public AdminProductResponse createProduct(Authentication auth, JsonNode body) {
        long admin = access.requireActiveAdmin(auth);
        var allowed = new HashSet<>(PRODUCT_FIELDS);
        allowed.remove("version");
        allowed.add("initialStock");
        whitelist(body, allowed);
        long categoryId = positiveLong(body, "categoryId");
        var values = productValues(body, null);
        int initialStock = body.has("initialStock") ? integer(body, "initialStock", 0, 1_000_000) : 0;
        if (!catalog.lockCategory(categoryId)) throw invalid("Danh mục không tồn tại.");
        if (catalog.skuExists(values.sku(), null)) throw duplicate();
        long id = catalog.insertProduct(categoryId, values, initialStock);
        if (initialStock > 0) catalog.insertAdminMovement(id, values.sku(), admin, initialStock, "Tồn ban đầu");
        return findProduct(id);
    }

    /** Stock is not writable here; it changes only through {@link #adjustStock}. */
    @Transactional
    public AdminProductResponse updateProduct(Authentication auth, String id, JsonNode body) {
        access.requireActiveAdmin(auth);
        long productId = AdminCatalogInput.id(id, "PRODUCT_NOT_FOUND");
        whitelist(body, PRODUCT_FIELDS);
        long version = version(body);
        Long target = body.has("categoryId") ? positiveLong(body, "categoryId") : null;
        var current = lockProduct(productId, target);
        if (current.version() != version) throw versionConflict();
        if (target != null && !catalog.categoryExists(target)) throw invalid("Danh mục không tồn tại.");
        var values = productValues(body, current);
        if (catalog.skuExists(values.sku(), productId)) throw duplicate();
        boolean content = CONTENT_FIELDS.stream().anyMatch(body::has);
        catalog.updateProduct(productId, target == null ? current.categoryId() : target, values, content);
        return findProduct(productId);
    }

    @Transactional
    public AdminProductResponse adjustStock(Authentication auth, String id, JsonNode body) {
        long admin = access.requireActiveAdmin(auth);
        long productId = AdminCatalogInput.id(id, "PRODUCT_NOT_FOUND");
        whitelist(body, Set.of("delta", "reason", "version"));
        int delta = integer(body, "delta", -1_000_000, 1_000_000);
        if (delta == 0) throw invalid("Số lượng điều chỉnh phải khác 0.");
        String reason = text(body, "reason", 1, 500, true);
        long version = version(body);
        var current = lockProduct(productId, null);
        // Checkout also bumps the product version, so a stale form cannot overwrite stock sold meanwhile (AC30).
        if (current.version() != version) throw versionConflict();
        if ((long) current.stock() + delta < 0) {
            throw new ApiException(422, "INVALID_STOCK", "Tồn kho sau điều chỉnh không được âm.");
        }
        catalog.changeStock(productId, delta);
        catalog.insertAdminMovement(productId, current.sku(), admin, delta, reason);
        return findProduct(productId);
    }

    /** BR04: a product in any order, cancelled ones included, can only be hidden. */
    @Transactional
    public void deleteProduct(Authentication auth, String id) {
        access.requireActiveAdmin(auth);
        long productId = AdminCatalogInput.id(id, "PRODUCT_NOT_FOUND");
        lockProduct(productId, null);
        if (catalog.countOrderLines(productId) > 0) {
            throw new ApiException(409, "PRODUCT_REFERENCED", "Sản phẩm đã có trong đơn hàng (kể cả đơn hủy). Hãy ẩn thay vì xóa.");
        }
        catalog.deleteProduct(productId);
    }

    // ---- helpers ----

    /** Locks the current and target categories in id order, then the product. */
    private ProductRow lockProduct(long productId, Long targetCategory) {
        long category = catalog.categoryOfProduct(productId).orElseThrow(AdminCatalogService::productNotFound);
        var lockIds = new TreeSet<Long>(List.of(category));
        if (targetCategory != null) lockIds.add(targetCategory);
        catalog.lockCategories(lockIds);
        var current = catalog.lockProductRow(productId).orElseThrow(AdminCatalogService::productNotFound);
        if (!lockIds.contains(current.categoryId())) {
            throw new ApiException(409, "VERSION_CONFLICT", "Sản phẩm vừa đổi danh mục. Hãy tải lại.");
        }
        return current;
    }

    /** On create every field is required; on update only the fields sent replace the current ones. */
    private static ProductValues productValues(JsonNode body, ProductRow current) {
        boolean create = current == null;
        String sku = body.has("sku") || create ? sku(body) : current.sku();
        String name = body.has("name") || create ? text(body, "name", 1, 200, true) : current.name();
        String description = body.has("description") || create
                ? text(body, "description", 0, 5000, true) : current.description();
        String species = body.has("species") || create ? choice(body, "species", SPECIES, true) : current.species();
        String lifeStage = body.has("lifeStage") || create
                ? choice(body, "lifeStage", LIFE_STAGES, true) : current.lifeStage();
        String brand = body.has("brand") || create ? text(body, "brand", 1, 120, true) : current.brand();
        int weight = body.has("weightGrams") || create
                ? integer(body, "weightGrams", 1, 1_000_000) : current.weightGrams();
        var price = body.has("price") || create ? price(body) : current.price();
        String imageUrl = body.has("imageUrl") || create ? imageUrl(body) : current.imageUrl();
        String status = body.has("status") || create ? choice(body, "status", STATUSES, true) : current.status();
        return new ProductValues(sku, name, description, species, lifeStage, brand, weight, price, imageUrl, status);
    }

    private AdminCategoryResponse findCategory(long id) {
        return catalog.findCategory(id).map(AdminCategoryResponse::from).orElseThrow(AdminCatalogService::categoryNotFound);
    }

    private AdminProductResponse findProduct(long id) {
        return catalog.findProduct(id).map(AdminProductResponse::from).orElseThrow(AdminCatalogService::productNotFound);
    }

    /** An empty filter from a form (status=) means "no filter", not an invalid value. */
    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.strip();
    }

    private static void checkPage(int page, int size, String q) {
        if (page < 0 || size < 1 || size > 100 || q.length() > 200) throw invalidQuery();
    }

    /** Checked before writing so a duplicate does not abort the transaction; the UNIQUE index covers races. */
    private static ApiException duplicate() {
        return new ApiException(409, "DUPLICATE_VALUE", "SKU hoặc slug đã tồn tại.");
    }

    private static ApiException invalidQuery() {
        return new ApiException(400, "INVALID_QUERY", "Bộ lọc hoặc phân trang không hợp lệ.");
    }

    private static ApiException categoryNotFound() {
        return new ApiException(404, "CATEGORY_NOT_FOUND", "Không tìm thấy danh mục.");
    }

    private static ApiException productNotFound() {
        return new ApiException(404, "PRODUCT_NOT_FOUND", "Không tìm thấy sản phẩm.");
    }

    private static ApiException versionConflict() {
        return new ApiException(409, "VERSION_CONFLICT", "Dữ liệu đã thay đổi. Hãy tải lại.");
    }
}
