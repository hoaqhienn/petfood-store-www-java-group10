package vn.edu.dhktpm19att.group10.petfood.checkout;

import java.time.Instant;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import org.hibernate.annotations.Generated;
import org.hibernate.annotations.OnDelete;
import org.hibernate.annotations.OnDeleteAction;
import vn.edu.dhktpm19att.group10.petfood.account.UserAccount;

/** An audit entry of an order (placed, status change, cancellation, quantity edit). Never edited. */
@Entity
@Table(name = "order_history")
public class OrderHistory {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "order_id", nullable = false, updatable = false)
    private CustomerOrder order;

    /** Who did it; NULL once that account is deleted. */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "actor_id")
    @OnDelete(action = OnDeleteAction.SET_NULL)
    private UserAccount actor;

    @Column(nullable = false, updatable = false)
    private String action;

    @Column(name = "from_status", updatable = false)
    private String fromStatus;

    @Column(name = "to_status", nullable = false, updatable = false)
    private String toStatus;

    @Column(updatable = false)
    private String reason;

    @Column(name = "sku_snapshot", updatable = false)
    private String skuSnapshot;

    @Column(name = "quantity_change", updatable = false)
    private Integer quantityChange;

    @Generated
    @Column(name = "created_at", nullable = false, insertable = false, updatable = false)
    private Instant createdAt;

    protected OrderHistory() {}

    public Long getId() { return id; }
    public CustomerOrder getOrder() { return order; }
    public UserAccount getActor() { return actor; }
    public String getAction() { return action; }
    public String getFromStatus() { return fromStatus; }
    public String getToStatus() { return toStatus; }
    public String getReason() { return reason; }
    public String getSkuSnapshot() { return skuSnapshot; }
    public Integer getQuantityChange() { return quantityChange; }
    public Instant getCreatedAt() { return createdAt; }
}
