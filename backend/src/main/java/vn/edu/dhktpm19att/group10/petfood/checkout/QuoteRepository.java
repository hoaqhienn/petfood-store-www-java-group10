package vn.edu.dhktpm19att.group10.petfood.checkout;

import java.time.Duration;
import java.util.Optional;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Repository;
import vn.edu.dhktpm19att.group10.petfood.checkout.CheckoutDtos.StoredQuote;

/** Checkout quotes live in Redis only for their short lifetime. */
@Repository
class QuoteRepository {
    private static final String PREFIX = "petfood:checkout:quote:";

    private final StringRedisTemplate redis;
    private final ObjectMapper json;

    QuoteRepository(StringRedisTemplate redis, ObjectMapper json) {
        this.redis = redis;
        this.json = json;
    }

    void save(String quoteToken, StoredQuote quote, Duration ttl) {
        try {
            redis.opsForValue().set(PREFIX + quoteToken, json.writeValueAsString(quote), ttl);
        } catch (JsonProcessingException impossible) {
            throw new IllegalStateException("Quote cannot be serialized", impossible);
        }
    }

    Optional<StoredQuote> find(String quoteToken) {
        String value = redis.opsForValue().get(PREFIX + quoteToken);
        if (value == null) return Optional.empty();
        try {
            return Optional.of(json.readValue(value, StoredQuote.class));
        } catch (JsonProcessingException invalid) {
            throw new IllegalStateException("Invalid checkout quote data", invalid);
        }
    }
}
