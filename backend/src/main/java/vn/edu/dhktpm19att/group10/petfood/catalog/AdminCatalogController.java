package vn.edu.dhktpm19att.group10.petfood.catalog;

import com.fasterxml.jackson.databind.JsonNode;
import org.springframework.dao.DataAccessException;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import vn.edu.dhktpm19att.group10.petfood.catalog.AdminCatalogRepository.Category;
import vn.edu.dhktpm19att.group10.petfood.catalog.AdminCatalogRepository.Product;
import vn.edu.dhktpm19att.group10.petfood.catalog.AdminCatalogService.Page;
import vn.edu.dhktpm19att.group10.petfood.common.ApiError;

/** Admin catalog endpoints (F07). Rules live in {@link AdminCatalogService}. */
@RestController
@RequestMapping("/api/v1/admin")
class AdminCatalogController {
    private final AdminCatalogService catalog;

    AdminCatalogController(AdminCatalogService catalog) {
        this.catalog = catalog;
    }

    @GetMapping("/categories")
    Page<Category> categories(Authentication auth, @RequestParam(defaultValue = "") String q,
            @RequestParam(required = false) String status, @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return catalog.categories(auth, q, status, page, size);
    }

    @GetMapping("/categories/{id}")
    Category category(Authentication auth, @PathVariable String id) {
        return catalog.category(auth, id);
    }

    @PostMapping("/categories")
    ResponseEntity<Category> createCategory(Authentication auth, @RequestBody JsonNode body) {
        return ResponseEntity.status(HttpStatus.CREATED).body(catalog.createCategory(auth, body));
    }

    @PatchMapping("/categories/{id}")
    Category updateCategory(Authentication auth, @PathVariable String id, @RequestBody JsonNode body) {
        return catalog.updateCategory(auth, id, body);
    }

    @DeleteMapping("/categories/{id}")
    ResponseEntity<Void> deleteCategory(Authentication auth, @PathVariable String id) {
        catalog.deleteCategory(auth, id);
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/products")
    Page<Product> products(Authentication auth, @RequestParam(defaultValue = "") String q,
            @RequestParam(required = false) Long categoryId, @RequestParam(required = false) String status,
            @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "20") int size) {
        return catalog.products(auth, q, categoryId, status, page, size);
    }

    @GetMapping("/products/{id}")
    Product product(Authentication auth, @PathVariable String id) {
        return catalog.product(auth, id);
    }

    @PostMapping("/products")
    ResponseEntity<Product> createProduct(Authentication auth, @RequestBody JsonNode body) {
        return ResponseEntity.status(HttpStatus.CREATED).body(catalog.createProduct(auth, body));
    }

    @PatchMapping("/products/{id}")
    Product updateProduct(Authentication auth, @PathVariable String id, @RequestBody JsonNode body) {
        return catalog.updateProduct(auth, id, body);
    }

    @PostMapping("/products/{id}/stock-adjustments")
    Product adjustStock(Authentication auth, @PathVariable String id, @RequestBody JsonNode body) {
        return catalog.adjustStock(auth, id, body);
    }

    @DeleteMapping("/products/{id}")
    ResponseEntity<Void> deleteProduct(Authentication auth, @PathVariable String id) {
        catalog.deleteProduct(auth, id);
        return ResponseEntity.noContent().build();
    }

    @ExceptionHandler(DuplicateKeyException.class)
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
