package vn.edu.dhktpm19att.group10.petfood.checkout;

import java.util.UUID;

import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import org.hibernate.annotations.Immutable;
import vn.edu.dhktpm19att.group10.petfood.account.UserAccount;

/**
 * Read-only view of an order's owner, so JPQL can count a customer's orders through the relationship. Orders are
 * written with row-locked SQL in {@link OrderRepository}.
 */
@Entity
@Immutable
@Table(name = "customer_order")
public class CustomerOrder {
    @Id
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "customer_id", nullable = false)
    private UserAccount customer;

    protected CustomerOrder() {}
}
