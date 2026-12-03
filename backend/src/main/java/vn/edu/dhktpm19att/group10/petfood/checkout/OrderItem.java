package vn.edu.dhktpm19att.group10.petfood.checkout;

import java.io.Serializable;
import java.math.BigDecimal;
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
import vn.edu.dhktpm19att.group10.petfood.catalog.Product;

/**
 * One order line. Its key is (order, product): a product appears at most once per order. Name, SKU and price are
 * snapshots taken at checkout, so later product edits do not change past orders.
 */
@Entity
@Table(name = "order_item")
public class OrderItem {
    @EmbeddedId
    private Key id;

    @MapsId("orderId")
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "order_id")
    private CustomerOrder order;

    @MapsId("productId")
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "product_id")
    private Product product;

    @Column(name = "sku_snapshot", nullable = false, updatable = false)
    private String skuSnapshot;

    @Column(name = "name_snapshot", nullable = false, updatable = false)
    private String nameSnapshot;

    @Column(name = "unit_price", nullable = false, updatable = false)
    private BigDecimal unitPrice;

    @Column(nullable = false)
    private int quantity;

    @Column(name = "line_total", nullable = false)
    private BigDecimal lineTotal;

    protected OrderItem() {}

    @Embeddable
    public record Key(@Column(name = "order_id") UUID orderId, @Column(name = "product_id") Long productId)
            implements Serializable {}

    public Key getId() { return id; }
    public CustomerOrder getOrder() { return order; }
    public Product getProduct() { return product; }
    public String getSkuSnapshot() { return skuSnapshot; }
    public String getNameSnapshot() { return nameSnapshot; }
    public BigDecimal getUnitPrice() { return unitPrice; }
    public int getQuantity() { return quantity; }
    public BigDecimal getLineTotal() { return lineTotal; }
}
