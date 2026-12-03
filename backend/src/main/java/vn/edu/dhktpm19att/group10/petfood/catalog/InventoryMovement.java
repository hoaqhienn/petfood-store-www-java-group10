package vn.edu.dhktpm19att.group10.petfood.catalog;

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

/**
 * One stock change, never edited. The product and actor may be deleted later (the database sets them to NULL);
 * {@code skuSnapshot} keeps the history readable. Movements of checkout and order edits are written with SQL.
 */
@Entity
@Table(name = "inventory_movement")
public class InventoryMovement {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "product_id")
    @OnDelete(action = OnDeleteAction.SET_NULL)
    private Product product;

    @Column(name = "sku_snapshot", nullable = false, updatable = false)
    private String skuSnapshot;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "actor_id")
    @OnDelete(action = OnDeleteAction.SET_NULL)
    private UserAccount actor;

    @Column(nullable = false, updatable = false)
    private int delta;

    @Column(nullable = false, updatable = false)
    private String reason;

    @Generated
    @Column(name = "created_at", nullable = false, insertable = false, updatable = false)
    private Instant createdAt;

    protected InventoryMovement() {}

    /** A manual adjustment by an admin (no order). */
    static InventoryMovement adminAdjustment(Product product, UserAccount admin, int delta, String reason) {
        var movement = new InventoryMovement();
        movement.product = product;
        movement.skuSnapshot = product.getSku();
        movement.actor = admin;
        movement.delta = delta;
        movement.reason = "ADMIN_ADJUSTMENT: " + reason;
        return movement;
    }
}
