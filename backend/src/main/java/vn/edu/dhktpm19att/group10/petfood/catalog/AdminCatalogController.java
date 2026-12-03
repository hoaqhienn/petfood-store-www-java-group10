package vn.edu.dhktpm19att.group10.petfood.catalog;

import java.net.URI;

import com.fasterxml.jackson.databind.JsonNode;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.dao.DataAccessException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import vn.edu.dhktpm19att.group10.petfood.catalog.CatalogDtos.AdminCategoryResponse;
import vn.edu.dhktpm19att.group10.petfood.catalog.CatalogDtos.AdminProductResponse;
import vn.edu.dhktpm19att.group10.petfood.common.ApiError;
import vn.edu.dhktpm19att.group10.petfood.common.PageResponse;

/** Admin catalog endpoints (F07). Rules live in {@link AdminCatalogService}. */
@Tag(name = "Quản trị: catalog")
@RestController
@RequestMapping("/api/v1/admin")
class AdminCatalogController {
    private final AdminCatalogService catalog;

    AdminCatalogController(AdminCatalogService catalog) {
        this.catalog = catalog;
    }

    @GetMapping("/categories")
    PageResponse<AdminCategoryResponse> categories(Authentication auth, @RequestParam(defaultValue = "") String q,
            @RequestParam(required = false) String status, @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return catalog.categories(auth, q, status, page, size);
    }

    @GetMapping("/categories/{id}")
    AdminCategoryResponse category(Authentication auth, @PathVariable String id) {
        return catalog.category(auth, id);
    }

    @PostMapping("/categories")
    ResponseEntity<AdminCategoryResponse> createCategory(Authentication auth, @RequestBody JsonNode body) {
        var category = catalog.createCategory(auth, body);
        return ResponseEntity.created(URI.create("/api/v1/admin/categories/" + category.id())).body(category);
    }

    @PatchMapping("/categories/{id}")
    AdminCategoryResponse updateCategory(Authentication auth, @PathVariable String id, @RequestBody JsonNode body) {
        return catalog.updateCategory(auth, id, body);
    }

    @DeleteMapping("/categories/{id}")
    ResponseEntity<Void> deleteCategory(Authentication auth, @PathVariable String id) {
        catalog.deleteCategory(auth, id);
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/products")
    PageResponse<AdminProductResponse> products(Authentication auth, @RequestParam(defaultValue = "") String q,
            @RequestParam(required = false) Long categoryId, @RequestParam(required = false) String status,
            @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "20") int size) {
        return catalog.products(auth, q, categoryId, status, page, size);
    }

    @GetMapping("/products/{id}")
    AdminProductResponse product(Authentication auth, @PathVariable String id) {
        return catalog.product(auth, id);
    }

    @PostMapping("/products")
    ResponseEntity<AdminProductResponse> createProduct(Authentication auth, @RequestBody JsonNode body) {
        var product = catalog.createProduct(auth, body);
        return ResponseEntity.created(URI.create("/api/v1/admin/products/" + product.id())).body(product);
    }

    @PatchMapping("/products/{id}")
    AdminProductResponse updateProduct(Authentication auth, @PathVariable String id, @RequestBody JsonNode body) {
        return catalog.updateProduct(auth, id, body);
    }

    @PostMapping("/products/{id}/stock-adjustments")
    AdminProductResponse adjustStock(Authentication auth, @PathVariable String id, @RequestBody JsonNode body) {
        return catalog.adjustStock(auth, id, body);
    }

    @DeleteMapping("/products/{id}")
    ResponseEntity<Void> deleteProduct(Authentication auth, @PathVariable String id) {
        catalog.deleteProduct(auth, id);
        return ResponseEntity.noContent().build();
    }

    /** A UNIQUE race the service pre-check missed (JPA reports it at flush). */
    @ExceptionHandler(DataIntegrityViolationException.class)
    ResponseEntity<ApiError> duplicate() {
        return ApiError.of(409, "DUPLICATE_VALUE", "SKU hoặc slug đã tồn tại.");
    }

    @ExceptionHandler({HttpMessageNotReadableException.class, MethodArgumentTypeMismatchException.class})
    ResponseEntity<ApiError> malformed() {
        return ApiError.of(400, "INVALID_REQUEST", "Yêu cầu không hợp lệ.");
    }

    @ExceptionHandler(DataAccessException.class)
    ResponseEntity<ApiError> unavailable() {
        return ApiError.of(503, "DEPENDENCY_UNAVAILABLE", "Tạm thời không thể cập nhật danh mục.");
    }
}
