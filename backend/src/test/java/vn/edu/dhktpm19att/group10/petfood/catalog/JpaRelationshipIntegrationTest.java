package vn.edu.dhktpm19att.group10.petfood.catalog;

import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;
import vn.edu.dhktpm19att.group10.petfood.account.UserAccountRepository;

import static org.assertj.core.api.Assertions.assertThat;

/** Queries that navigate JPA relationships see rows written with SQL, as checkout writes them. */
@Tag("integration")
@SpringBootTest
@Transactional
class JpaRelationshipIntegrationTest {
    @Autowired JdbcTemplate jdbc;
    @Autowired UserAccountRepository users;
    @Autowired ProductRepository products;

    @Test
    void ordersAreCountedThroughCustomerAndProductRelationships() {
        long customer = jdbc.queryForObject("""
                INSERT INTO user_account(email_normalized, display_name, password_hash, role, status)
                VALUES ('jpa-rel@example.test', 'Khách JPA', 'x', 'CUSTOMER', 'ACTIVE') RETURNING id
                """, Long.class);
        long category = jdbc.queryForObject(
                "INSERT INTO category(name, slug, status) VALUES ('Hạt JPA', 'hat-jpa', 'ACTIVE') RETURNING id", Long.class);
        long product = jdbc.queryForObject("""
                INSERT INTO product(category_id, sku, name, description, species, life_stage, brand, weight_grams,
                                    price, available_stock, status)
                VALUES (?, 'JPA-REL-1', 'Hạt mèo', 'Mô tả', 'CAT', 'ADULT', 'Brand', 1000, 120000, 9, 'ACTIVE')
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
                VALUES (?, ?, 'JPA-REL-1', 'Hạt mèo', 120000, 2, 240000)
                """, order, product);

        assertThat(users.countOrders(customer)).isEqualTo(1);
        assertThat(users.countOrdersByCustomer(List.of(customer)))
                .singleElement().satisfies(row -> assertThat(row).containsExactly(customer, 1L));
        assertThat(products.countOrderLines(product)).isEqualTo(1);
        assertThat(products.findWithCategoryById(product)).hasValueSatisfying(
                found -> assertThat(found.getCategory().getName()).isEqualTo("Hạt JPA"));
    }
}
