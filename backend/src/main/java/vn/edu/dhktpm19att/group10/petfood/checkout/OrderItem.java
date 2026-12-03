package vn.edu.dhktpm19att.group10.petfood.checkout;

import java.io.Serializable;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import jakarta.persistence.EmbeddedId;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.MapsId;
import jakarta.persistence.Table;
import org.hibernate.annotations.Immutable;
import vn.edu.dhktpm19att.group10.petfood.catalog.Product;

/**
 * Read-only view of an order line's product, so JPQL can tell whether a product was ever ordered. The key is
 * (order, product): a product appears at most once per order. Lines are written with SQL in {@link OrderRepository}.
 */
@Entity
@Immutable
@Table(name = "order_item")
public class OrderItem {
    @EmbeddedId
    private Key id;

    @MapsId("productId")
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "product_id")
    private Product product;

    protected OrderItem() {}

    @Embeddable
    record Key(@Column(name = "order_id") UUID orderId, @Column(name = "product_id") Long productId)
            implements Serializable {}
}
