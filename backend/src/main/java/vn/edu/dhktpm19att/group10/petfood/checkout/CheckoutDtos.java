package vn.edu.dhktpm19att.group10.petfood.checkout;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import com.fasterxml.jackson.databind.JsonNode;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;

/** Request and response bodies of the checkout module, shared by its controllers and services. */
final class CheckoutDtos {
    private CheckoutDtos() {}

    // Checkout
    record PreviewRequest(@NotNull @PositiveOrZero Long cartRevision) {}
    record QuoteLine(String productId, String sku, String name, int quantity, String unitPrice, String lineTotal) {}
    record Quote(String quoteToken, String cartToken, long cartRevision, Instant expiresAt, List<QuoteLine> items,
            String subtotal, String shippingFee, String grandTotal, String paymentMethod) {}
    /** A quote kept in Redis together with the customer it was made for. */
    record StoredQuote(String customerId, Quote quote) {}

    record OrderRequest(@NotBlank @Size(max = 64) String cartToken, @NotNull @PositiveOrZero Long cartRevision,
            @NotBlank @Size(max = 64) String quoteToken, @NotNull @Pattern(regexp = "COD") String paymentMethod,
            @NotNull @Valid Recipient recipient) {}
    record Recipient(@NotBlank @Size(max = 120) String name,
            @NotBlank @Pattern(regexp = "[+0-9][0-9 ()-]{7,19}") String phone,
            @NotBlank @Size(max = 500) String address) {}
    record PlacedOrder(String id, String orderCode, String status, String paymentMethod, String paymentStatus,
            String grandTotal) {}
    /** {@code replay} is true when the same Idempotency-Key returned an order placed earlier. */
    record Placement(PlacedOrder order, boolean replay) {}

    // Order history
    record Summary(String id, String orderCode, String status, String paymentMethod, String paymentStatus,
            String subtotal, String shippingFee, String grandTotal, Instant createdAt, Instant paidAt, long version) {}
    record OrderPage(List<Summary> items, int page, int size, long totalElements, long totalPages) {}
    record Line(String productId, String sku, String name, String unitPrice, int quantity, String lineTotal) {}
    record OrderDetail(String id, String orderCode, String status, String paymentMethod, String paymentStatus,
            String subtotal, String shippingFee, String grandTotal, Instant createdAt, Instant paidAt, long version,
            Recipient recipient, List<Line> items) {}

    // Admin search
    record AdminFilter(String orderCode, String customer, String status, java.time.LocalDate dateFrom,
            java.time.LocalDate dateTo) {}
    record AdminEntry(Summary order, String customerId, String customerName, String customerEmail) {}
    record AdminPage(List<AdminEntry> items, int page, int size, long totalElements, long totalPages) {}

    // Order commands
    record CancelRequest(@NotBlank @Size(max = 500) String reason, @NotNull @PositiveOrZero Long version) {}
    record Cancellation(UUID id, String status, long version) {}
    record Transition(@NotBlank @Size(max = 20) String toStatus, @Size(max = 500) String reason,
            @NotNull @PositiveOrZero Long version, Boolean codReceived) {}
    record QuantityChange(JsonNode quantity, @NotBlank @Size(max = 500) String reason,
            @NotNull @PositiveOrZero Long version) {}

    static long totalPages(long total, int size) {
        return total / size + (total % size == 0 ? 0 : 1);
    }
}
