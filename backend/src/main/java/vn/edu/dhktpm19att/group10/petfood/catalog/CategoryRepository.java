package vn.edu.dhktpm19att.group10.petfood.catalog;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

import jakarta.persistence.LockModeType;
import jakarta.persistence.criteria.Predicate;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

/** Categories for the admin screens. The public catalog reads them with SQL in {@link CatalogRepository}. */
interface CategoryRepository extends JpaRepository<Category, Long>, JpaSpecificationExecutor<Category> {

    /** {@code q} matches inside the name (ignoring case) or the slug; a null status means any. */
    static Specification<Category> matching(String q, String status) {
        return (root, query, cb) -> {
            var where = new ArrayList<Predicate>();
            if (!q.isBlank()) {
                var needle = cb.lower(cb.literal(q.strip()));
                where.add(cb.or(cb.greaterThan(cb.locate(cb.lower(root.get("name")), needle), 0),
                        cb.greaterThan(cb.locate(root.get("slug"), needle), 0)));
            }
            if (status != null) where.add(cb.equal(root.get("status"), status));
            return cb.and(where.toArray(Predicate[]::new));
        };
    }

    boolean existsBySlug(String slug);

    boolean existsBySlugAndIdNot(String slug, long id);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT c FROM Category c WHERE c.id = :id")
    Optional<Category> lockById(long id);

    /** Locks categories in ascending id order, the order checkout uses. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT c FROM Category c WHERE c.id IN :ids ORDER BY c.id")
    List<Category> lockAllById(Collection<Long> ids);
}
