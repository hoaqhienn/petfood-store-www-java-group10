package vn.edu.dhktpm19att.group10.petfood;

import java.util.UUID;

import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;
import vn.edu.dhktpm19att.group10.petfood.catalog.InventoryMovement;
import vn.edu.dhktpm19att.group10.petfood.checkout.CheckoutRequest;
import vn.edu.dhktpm19att.group10.petfood.checkout.CustomerOrder;
import vn.edu.dhktpm19att.group10.petfood.pet.PetProfile;

import static org.assertj.core.api.Assertions.assertThat;

/** Rows written with SQL (as checkout does) can be navigated through every JPA relationship. */
@Tag("integration")
@SpringBootTest
@Transactional
class JpaMappingIntegrationTest {
    @Autowired JdbcTemplate jdbc;
    @Autowired EntityManager em;

    @Test
    void orderAggregateAndItsReferencesAreNavigable() {
        long customer = jdbc.queryForObject("""
                INSERT INTO user_account(email_normalized, display_name, password_hash, role, status)
                VALUES ('jpa-map@example.test', 'Khách JPA', 'x', 'CUSTOMER', 'ACTIVE') RETURNING id
                """, Long.class);
        long category = jdbc.queryForObject(
                "INSERT INTO category(name, slug, status) VALUES ('Hạt JPA', 'hat-jpa', 'ACTIVE') RETURNING id", Long.class);
        long product = jdbc.queryForObject("""
                INSERT INTO product(category_id, sku, name, description, species, life_stage, brand, weight_grams,
                                    price, available_stock, status)
                VALUES (?, 'JPA-MAP-1', 'Hạt mèo', 'Mô tả', 'CAT', 'ADULT', 'Brand', 1000, 120000, 9, 'ACTIVE')
                RETURNING id
                """, Long.class, category);
        UUID order = UUID.randomUUID();
        jdbc.update("""
                INSERT INTO customer_order(id, order_code, customer_id, recipient_name, phone, address_text,
                                           subtotal, shipping_fee, grand_total)
                VALUES (?, ?, ?, 'Người nhận', '0900000000', 'Địa chỉ', 240000, 0, 240000)
                """, order, "PF-" + order, customer);
        jdbc.update("""
                INSERT INTO order_item(order_id, product_id, sku_snapshot, name_snapshot, unit_price, quantity, line_total)
                VALUES (?, ?, 'JPA-MAP-1', 'Hạt mèo', 120000, 2, 240000)
                """, order, product);
        jdbc.update("INSERT INTO order_history(order_id, actor_id, action, to_status) VALUES (?, ?, 'ORDER_PLACED', 'PENDING')",
                order, customer);
        jdbc.update("""
                INSERT INTO checkout_request(customer_id, idempotency_key, fingerprint, cart_token, cart_revision, order_id)
                VALUES (?, 'jpa-key', 'fp', 'cart-jpa', 1, ?)
                """, customer, order);
        long movement = jdbc.queryForObject("""
                INSERT INTO inventory_movement(product_id, sku_snapshot, order_id, actor_id, delta, reason)
                VALUES (?, 'JPA-MAP-1', ?, ?, -2, 'ORDER_PLACED') RETURNING id
                """, Long.class, product, order, customer);
        long pet = jdbc.queryForObject(
                "INSERT INTO pet_profile(owner_id, name, species) VALUES (?, 'Mướp', 'CAT') RETURNING id", Long.class, customer);

        var placed = em.find(CustomerOrder.class, order);
        assertThat(placed.getCustomer().getEmail()).isEqualTo("jpa-map@example.test");
        assertThat(placed.getItems()).singleElement().satisfies(item -> {
            assertThat(item.getQuantity()).isEqualTo(2);
            assertThat(item.getProduct().getCategory().getName()).isEqualTo("Hạt JPA");
            assertThat(item.getOrder()).isSameAs(placed);
        });
        assertThat(placed.getHistory()).singleElement().satisfies(entry -> {
            assertThat(entry.getAction()).isEqualTo("ORDER_PLACED");
            assertThat(entry.getActor().getId()).isEqualTo(customer);
        });

        var request = em.find(CheckoutRequest.class, new CheckoutRequest.Key(customer, "jpa-key"));
        assertThat(request.getOrder()).isSameAs(placed);
        assertThat(request.getCustomer()).isSameAs(placed.getCustomer());

        var stock = em.find(InventoryMovement.class, movement);
        assertThat(stock.getOrder()).isSameAs(placed);
        assertThat(stock.getProduct().getSku()).isEqualTo("JPA-MAP-1");

        assertThat(em.find(PetProfile.class, pet).getOwner()).isSameAs(placed.getCustomer());
    }
}
