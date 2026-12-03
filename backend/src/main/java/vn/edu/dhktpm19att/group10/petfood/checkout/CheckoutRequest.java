package vn.edu.dhktpm19att.group10.petfood.checkout;

import java.io.Serializable;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import jakarta.persistence.EmbeddedId;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.MapsId;
import jakarta.persistence.OneToOne;
import jakarta.persistence.Table;
import vn.edu.dhktpm19att.group10.petfood.account.UserAccount;

/**
 * Idempotency record of a checkout: one (customer, Idempotency-Key) creates exactly one order, so the order side
 * is one-to-one. The same key with another body is rejected by comparing {@code fingerprint}.
 */
@Entity
@Table(name = "checkout_request")
public class CheckoutRequest {
    @EmbeddedId
    private Key id;

    @MapsId("customerId")
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "customer_id")
    private UserAccount customer;

    @Column(nullable = false, updatable = false)
    private String fingerprint;

    @Column(name = "cart_token", nullable = false, updatable = false)
    private String cartToken;

    @Column(name = "cart_revision", nullable = false, updatable = false)
    private long cartRevision;

    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "order_id", nullable = false, unique = true, updatable = false)
    private CustomerOrder order;

    protected CheckoutRequest() {}

    @Embeddable
    public record Key(@Column(name = "customer_id") Long customerId,
            @Column(name = "idempotency_key") String idempotencyKey) implements Serializable {}

    public Key getId() { return id; }
    public UserAccount getCustomer() { return customer; }
    public String getFingerprint() { return fingerprint; }
    public String getCartToken() { return cartToken; }
    public long getCartRevision() { return cartRevision; }
    public CustomerOrder getOrder() { return order; }
}
