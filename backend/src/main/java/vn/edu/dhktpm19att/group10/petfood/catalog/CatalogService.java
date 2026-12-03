package vn.edu.dhktpm19att.group10.petfood.catalog;

import java.math.BigDecimal;
import java.util.List;
import java.util.Set;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import vn.edu.dhktpm19att.group10.petfood.catalog.CatalogDtos.CategoryResponse;
import vn.edu.dhktpm19att.group10.petfood.catalog.CatalogDtos.ProductResponse;
import vn.edu.dhktpm19att.group10.petfood.common.ApiException;
import vn.edu.dhktpm19att.group10.petfood.common.PageResponse;

/** The public catalog: only ACTIVE products in ACTIVE categories are visible (BR03). */
@Service
class CatalogService {
    private static final Set<String> SORTS = Set.of("name,asc", "name,desc", "price,asc", "price,desc");
    private static final Set<String> SPECIES = Set.of("DOG", "CAT", "BOTH");
    private static final Set<String> LIFE_STAGES = Set.of("JUNIOR", "ADULT", "SENIOR", "ALL");

    private final CatalogRepository catalog;

    CatalogService(CatalogRepository catalog) {
        this.catalog = catalog;
    }

    record ProductFilter(String q, Long categoryId, String species, String lifeStage, BigDecimal minPrice,
            BigDecimal maxPrice, int page, int size, String sort) {}

    public List<CategoryResponse> categories() {
        return catalog.categories().stream().map(CategoryResponse::from).toList();
    }

    /** An unknown filter value is rejected instead of silently returning an empty page. */
    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public PageResponse<ProductResponse> products(ProductFilter f) {
        if (f.page() < 0 || f.size() < 1 || f.size() > 100 || f.q().length() > 200
                || (!f.species().isEmpty() && !SPECIES.contains(f.species()))
                || (!f.lifeStage().isEmpty() && !LIFE_STAGES.contains(f.lifeStage()))
                || (f.categoryId() != null && f.categoryId() < 1)
                || invalidPrice(f.minPrice()) || invalidPrice(f.maxPrice())
                || (f.minPrice() != null && f.maxPrice() != null && f.minPrice().compareTo(f.maxPrice()) > 0)
                || !SORTS.contains(f.sort())) {
            throw invalidQuery();
        }
        var found = catalog.products(f.q().strip(), f.categoryId(), f.species(), f.lifeStage(), f.minPrice(),
                f.maxPrice(), f.page(), f.size(), f.sort());
        return PageResponse.of(found.items(), ProductResponse::from, f.page(), f.size(), found.total());
    }

    /** An id that is not a positive bigint cannot exist, so it is reported like a missing product. */
    public ProductResponse product(String id) {
        if (id.matches("[1-9][0-9]{0,18}")) {
            try {
                var product = catalog.product(Long.parseLong(id));
                if (product.isPresent()) return ProductResponse.from(product.get());
            } catch (NumberFormatException outOfRange) {
                // Outside the database's bigint range.
            }
        }
        throw new ApiException(404, "PRODUCT_NOT_FOUND", "Không tìm thấy sản phẩm.");
    }

    static ApiException invalidQuery() {
        return new ApiException(400, "INVALID_QUERY", "Tham số truy vấn không hợp lệ.");
    }

    private static boolean invalidPrice(BigDecimal price) {
        return price != null && (price.signum() < 0 || price.scale() > 0
                || price.precision() - (long) price.scale() > 18);
    }
}
