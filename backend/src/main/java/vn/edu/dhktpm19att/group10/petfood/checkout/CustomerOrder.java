package vn.edu.dhktpm19att.group10.petfood.checkout;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import org.hibernate.annotations.Generated;
import vn.edu.dhktpm19att.group10.petfood.account.UserAccount;

/**
 * A COD order: the aggregate root of its {@link OrderItem lines} and {@link OrderHistory history}, which exist
 * only inside an order, hence the two-way {@code @OneToMany(mappedBy)}. The customer is many-to-one. Orders are
 * written with row-locked SQL in {@link OrderRepository}; this mapping describes the same tables.
 */
@Entity
@Table(name = "customer_order")
public class CustomerOrder {
    @Id
    private UUID id;

    @Column(name = "order_code", nullable = false, unique = true, updatable = false)
    private String orderCode;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "customer_id", nullable = false, updatable = false)
    private UserAccount customer;

    @Column(nullable = false)
    private String status;

    @Column(name = "payment_method", nullable = false)
    private String paymentMethod;

    @Column(name = "payment_status", nullable = false)
    private String paymentStatus;

    @Column(name = "recipient_name", nullable = false)
    private String recipientName;

    @Column(nullable = false)
    private String phone;

    @Column(name = "address_text", nullable = false)
    private String addressText;

    @Column(nullable = false)
    private BigDecimal subtotal;

    @Column(name = "shipping_fee", nullable = false)
    private BigDecimal shippingFee;

    @Column(name = "grand_total", nullable = false)
    private BigDecimal grandTotal;

    @Generated
    @Column(name = "created_at", nullable = false, insertable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "paid_at")
    private Instant paidAt;

    @Version
    private long version;

    @OneToMany(mappedBy = "order")
    @OrderBy("id.productId")
    private List<OrderItem> items = new ArrayList<>();

    @OneToMany(mappedBy = "order")
    @OrderBy("id")
    private List<OrderHistory> history = new ArrayList<>();

    protected CustomerOrder() {}

    public UUID getId() { return id; }
    public String getOrderCode() { return orderCode; }
    public UserAccount getCustomer() { return customer; }
    public String getStatus() { return status; }
    public String getPaymentMethod() { return paymentMethod; }
    public String getPaymentStatus() { return paymentStatus; }
    public String getRecipientName() { return recipientName; }
    public String getPhone() { return phone; }
    public String getAddressText() { return addressText; }
    public BigDecimal getSubtotal() { return subtotal; }
    public BigDecimal getShippingFee() { return shippingFee; }
    public BigDecimal getGrandTotal() { return grandTotal; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getPaidAt() { return paidAt; }
    public long getVersion() { return version; }
    public List<OrderItem> getItems() { return List.copyOf(items); }
    public List<OrderHistory> getHistory() { return List.copyOf(history); }
}
