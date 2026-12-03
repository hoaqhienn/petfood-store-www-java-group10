package vn.edu.dhktpm19att.group10.petfood.catalog;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

import jakarta.persistence.LockModeType;
import jakarta.persistence.criteria.Predicate;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

/**
 * Products for the admin screens, hidden ones included. The public catalog and checkout read products with SQL
 * ({@link CatalogRepository}, the order repository) because they need ACTIVE-only views and row locks in a fixed order.
 */
interface ProductRepository extends JpaRepository<Product, Long>, JpaSpecificationExecutor<Product> {

    /** {@code q} matches inside the name or SKU, ignoring case; null filters mean any. */
    static Specification<Product> matching(String q, Long categoryId, String status) {
        return (root, query, cb) -> {
            var where = new ArrayList<Predicate>();
            if (!q.isBlank()) {
                var needle = cb.lower(cb.literal(q.strip()));
                where.add(cb.or(cb.greaterThan(cb.locate(cb.lower(root.get("name")), needle), 0),
                        cb.greaterThan(cb.locate(cb.lower(root.get("sku")), needle), 0)));
            }
            if (categoryId != null) where.add(cb.equal(root.get("category").get("id"), categoryId));
            if (status != null) where.add(cb.equal(root.get("status"), status));
            return cb.and(where.toArray(Predicate[]::new));
        };
    }

    /** Loads each product's category in the same query, so a page does not run one query per product. */
    @Override
    @EntityGraph(attributePaths = "category")
    Page<Product> findAll(Specification<Product> spec, Pageable pageable);

    @EntityGraph(attributePaths = "category")
    Optional<Product> findWithCategoryById(long id);

    boolean existsBySku(String sku);

    boolean existsBySkuAndIdNot(String sku, long id);

    /** Counts hidden products too. */
    long countByCategoryId(long categoryId);

    /** [categoryId, productCount] for the given categories; empty categories are absent. */
    @Query("SELECT p.category.id, count(p) FROM Product p WHERE p.category.id IN :categoryIds GROUP BY p.category.id")
    List<Object[]> countByCategory(Collection<Long> categoryIds);

    @Query("SELECT p.category.id FROM Product p WHERE p.id = :id")
    Optional<Long> findCategoryIdById(long id);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT p FROM Product p WHERE p.id = :id")
    Optional<Product> lockById(long id);

    /** Lines in any order, cancelled ones included. */
    @Query("SELECT count(i) FROM OrderItem i WHERE i.product.id = :productId")
    long countOrderLines(long productId);
}
