package vn.edu.dhktpm19att.group10.petfood.catalog;

import java.math.BigDecimal;
import java.util.List;

import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.dao.DataAccessException;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import vn.edu.dhktpm19att.group10.petfood.catalog.CatalogDtos.CategoryResponse;
import vn.edu.dhktpm19att.group10.petfood.catalog.CatalogDtos.ProductResponse;
import vn.edu.dhktpm19att.group10.petfood.common.ApiError;
import vn.edu.dhktpm19att.group10.petfood.common.PageResponse;

/** Public catalog for guests and customers. */
@Tag(name = "Catalog")
@RestController
@RequestMapping("/api/v1")
class CatalogController {
    private final CatalogService catalog;

    CatalogController(CatalogService catalog) {
        this.catalog = catalog;
    }

    @GetMapping("/categories")
    List<CategoryResponse> categories() {
        return catalog.categories();
    }

    @GetMapping("/products")
    PageResponse<ProductResponse> products(
            @RequestParam(defaultValue = "") String q,
            @RequestParam(required = false) Long categoryId,
            @RequestParam(defaultValue = "") String species,
            @RequestParam(defaultValue = "") String lifeStage,
            @RequestParam(required = false) BigDecimal minPrice,
            @RequestParam(required = false) BigDecimal maxPrice,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size,
            @RequestParam(defaultValue = "name,asc") String sort) {
        return catalog.products(new CatalogService.ProductFilter(q, categoryId, species, lifeStage, minPrice, maxPrice,
                page, size, sort));
    }

    @GetMapping("/products/{id}")
    ProductResponse product(@PathVariable String id) {
        return catalog.product(id);
    }

    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    ResponseEntity<ApiError> invalidQuery() {
        return ApiError.of(400, "INVALID_QUERY", "Tham số truy vấn không hợp lệ.");
    }

    @ExceptionHandler(DataAccessException.class)
    ResponseEntity<ApiError> unavailable() {
        return ApiError.of(503, "DEPENDENCY_UNAVAILABLE", "Danh mục tạm thời chưa khả dụng.");
    }
}
