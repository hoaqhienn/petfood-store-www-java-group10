package vn.edu.dhktpm19att.group10.petfood.account;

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

/**
 * JPA access to accounts for admin user management and for other modules that need a reference to an owner
 * ({@link #getReferenceById}). Sign-up, sign-in and access checks stay in {@link AccountRepository}.
 */
public interface UserAccountRepository extends JpaRepository<UserAccount, Long>, JpaSpecificationExecutor<UserAccount> {

    /** Admin filter: {@code q} matches inside the email or the display name, ignoring case; null means any. */
    static Specification<UserAccount> matching(String q, String status, String role) {
        return (root, query, cb) -> {
            var where = new ArrayList<Predicate>();
            if (!q.isBlank()) {
                var needle = cb.lower(cb.literal(q.strip()));
                where.add(cb.or(cb.greaterThan(cb.locate(root.get("email"), needle), 0),
                        cb.greaterThan(cb.locate(cb.lower(root.get("displayName")), needle), 0)));
            }
            if (status != null) where.add(cb.equal(root.get("status"), status));
            if (role != null) where.add(cb.equal(root.get("role"), role));
            return cb.and(where.toArray(Predicate[]::new));
        };
    }

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT u FROM UserAccount u WHERE u.id = :id")
    Optional<UserAccount> lockById(long id);

    /** Locks every ACTIVE admin in id order, so two admins cannot lock each other out at the same time. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT u FROM UserAccount u WHERE u.role = 'ADMIN' AND u.status = 'ACTIVE' ORDER BY u.id")
    List<UserAccount> lockActiveAdmins();

    /** Orders of any status, cancelled ones included. */
    @Query("SELECT count(o) FROM CustomerOrder o WHERE o.customer.id = :customerId")
    long countOrders(long customerId);

    /** [customerId, orderCount] for the given accounts; accounts without orders are absent. */
    @Query("SELECT o.customer.id, count(o) FROM CustomerOrder o WHERE o.customer.id IN :customerIds GROUP BY o.customer.id")
    List<Object[]> countOrdersByCustomer(Collection<Long> customerIds);
}
