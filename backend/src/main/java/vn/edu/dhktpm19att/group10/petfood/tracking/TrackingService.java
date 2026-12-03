package vn.edu.dhktpm19att.group10.petfood.tracking;

import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.format.DateTimeParseException;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.http.HttpSession;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vn.edu.dhktpm19att.group10.petfood.common.ApiException;

/**
 * Opt-in tracking (BR24–BR26). A visitor is identified by the signed-in account or, for guests, by a random token
 * kept in the Session (never the Session id, IP or a browser fingerprint). Nothing is stored without consent.
 */
@Service
public class TrackingService {
    static final String POLICY_VERSION = "2026-11";
    private static final String TOKEN = "petfood.trackingToken";
    /** Events a browser may send. order_placed and recommendation_impression come only from the backend. */
    private static final Set<String> CLIENT_EVENTS = Set.of("page_view", "product_view", "search", "add_to_cart",
            "checkout_start", "recommendation_click");
    private static final Set<String> PRODUCT_EVENTS = Set.of("product_view", "add_to_cart");
    private static final Set<String> SPECIES = Set.of("DOG", "CAT");
    static final Set<String> LIFE_STAGES = Set.of("JUNIOR", "ADULT", "SENIOR");
    private static final int MAX_BATCH = 20;

    private final TrackingRepository tracking;
    private final ObjectMapper json;

    TrackingService(TrackingRepository tracking, ObjectMapper json) {
        this.tracking = tracking;
        this.json = json;
    }

    record Subject(Long userId, String anonToken) {
        String key() {
            return userId != null ? "user:" + userId : "anon:" + anonToken;
        }
    }

    record Consent(boolean analytics, boolean personalization, String policyVersion, Instant updatedAt) {}

    private record Parsed(UUID eventId, String name, Long productId, UUID impressionId, Map<String, Object> metadata,
            Instant clientTime) {}

    static Subject subject(HttpSession session, Authentication auth) {
        Object token = session.getAttribute(TOKEN);
        if (token == null) {
            token = UUID.randomUUID().toString();
            session.setAttribute(TOKEN, token);
        }
        Long user = auth == null || auth instanceof AnonymousAuthenticationToken || !auth.isAuthenticated()
                ? null : Long.valueOf(auth.getName());
        return new Subject(user, token.toString());
    }

    /** No stored choice means both are off. */
    Consent consent(Subject subject) {
        return tracking.findConsent(subject.key())
                .map(row -> new Consent(row.analytics(), row.personalization(), POLICY_VERSION, row.updatedAt()))
                .orElse(new Consent(false, false, POLICY_VERSION, null));
    }

    Consent consent(HttpSession session, Authentication auth) {
        return consent(subject(session, auth));
    }

    @Transactional
    public Consent updateConsent(JsonNode body, HttpSession session, Authentication auth) {
        if (body == null || !body.isObject() || !body.path("analytics").isBoolean()
                || !body.path("personalization").isBoolean() || body.size() != 2) {
            throw new ApiException(422, "INVALID_INPUT", "Cần đúng hai lựa chọn analytics và personalization (true/false).");
        }
        var subject = subject(session, auth);
        boolean analytics = body.get("analytics").asBoolean();
        tracking.saveConsent(subject.key(), subject.userId(), analytics, body.get("personalization").asBoolean(),
                POLICY_VERSION);
        // Withdrawing consent stops new writes and removes what was collected under it (BR26). Orders stay.
        if (!analytics) tracking.deleteBehaviour(subject.key());
        return consent(subject);
    }

    /** Stores a batch of browser events; invalid ones are counted as rejected, repeated ones as duplicates. */
    @Transactional
    public Map<String, Integer> recordEvents(JsonNode body, HttpSession session, Authentication auth) {
        JsonNode events = body == null ? null : body.get("events");
        if (events == null || !events.isArray() || events.isEmpty() || events.size() > MAX_BATCH) {
            throw new ApiException(422, "INVALID_INPUT", "Gửi từ 1 đến " + MAX_BATCH + " sự kiện mỗi lần.");
        }
        var subject = subject(session, auth);
        if (!consent(subject).analytics()) {
            // No consent: accept the request so the page keeps working, but store nothing (AC27).
            return Map.of("stored", 0, "duplicates", 0, "rejected", 0, "ignored", events.size());
        }
        int stored = 0, duplicates = 0, rejected = 0;
        for (JsonNode event : events) {
            var parsed = parse(event, subject);
            if (parsed == null) {
                rejected++;
                continue;
            }
            if (insert(subject, parsed.eventId(), parsed.name(), parsed.productId(), parsed.impressionId(),
                    parsed.metadata(), parsed.clientTime()) == 1) stored++;
            else duplicates++;
        }
        return Map.of("stored", stored, "duplicates", duplicates, "rejected", rejected, "ignored", 0);
    }

    /**
     * Records an event that only the backend may emit, such as order_placed (BR25). Never throws: tracking must
     * not turn a committed order into an error.
     */
    public void serverEvent(HttpSession session, Authentication auth, String name, Map<String, Object> metadata) {
        try {
            var subject = subject(session, auth);
            if (!consent(subject).analytics()) return;
            insert(subject, UUID.randomUUID(), name, null, null, metadata, null);
        } catch (RuntimeException ignored) {
            // Analytics is optional; the business action already succeeded.
        }
    }

    private int insert(Subject subject, UUID eventId, String name, Long productId, UUID impressionId,
            Map<String, Object> metadata, Instant clientTime) {
        try {
            return tracking.insertEvent(eventId, name, subject.key(), subject.anonToken(), subject.userId(), productId,
                    impressionId, json.writeValueAsString(metadata), clientTime);
        } catch (JsonProcessingException impossible) {
            throw new IllegalStateException(impossible);
        }
    }

    /** Validates one event against the whitelist; returns null when it must be dropped. */
    private Parsed parse(JsonNode event, Subject subject) {
        if (!event.isObject()) return null;
        String name = event.path("name").asText("");
        if (!CLIENT_EVENTS.contains(name)) return null;
        UUID eventId;
        try {
            eventId = UUID.fromString(event.path("eventId").asText(""));
        } catch (IllegalArgumentException invalid) {
            return null;
        }
        Instant clientTime = null;
        if (event.hasNonNull("clientTime")) {
            try {
                clientTime = OffsetDateTime.parse(event.get("clientTime").asText()).toInstant();
            } catch (DateTimeParseException invalid) {
                return null;
            }
        }
        Long productId = null;
        UUID impressionId = null;
        if (PRODUCT_EVENTS.contains(name)) {
            String id = event.path("productId").asText("");
            if (!id.matches("[1-9][0-9]{0,17}")) return null;
            productId = Long.valueOf(id);
            if (!tracking.productExists(productId)) return null;
        }
        if ("recommendation_click".equals(name)) {
            // A click only counts for an impression the backend issued to this same visitor (BR26).
            try {
                impressionId = UUID.fromString(event.path("impressionId").asText(""));
            } catch (IllegalArgumentException invalid) {
                return null;
            }
            var product = tracking.impressionProduct(impressionId, subject.key());
            if (product.isEmpty()) return null;
            productId = product.get();
        }
        var metadata = new HashMap<String, Object>();
        JsonNode raw = event.path("metadata");
        if ("search".equals(name)) {
            // Only normalised filters and sizes: raw search text could contain personal data (BR25).
            if (SPECIES.contains(raw.path("species").asText())) metadata.put("species", raw.get("species").asText());
            if (LIFE_STAGES.contains(raw.path("lifeStage").asText())) {
                metadata.put("lifeStage", raw.get("lifeStage").asText());
            }
            if (raw.path("resultCount").canConvertToInt() && raw.path("resultCount").isIntegralNumber()) {
                metadata.put("resultCount", Math.max(0, Math.min(1000, raw.get("resultCount").intValue())));
            }
            if (raw.path("queryLength").isIntegralNumber()) {
                metadata.put("queryLength", Math.max(0, Math.min(300, raw.get("queryLength").intValue())));
            }
        }
        if ("page_view".equals(name) && raw.path("path").isTextual()) {
            String path = raw.get("path").asText();
            // Keep only the route, never query strings that might carry personal data.
            if (path.matches("/[A-Za-z0-9/_-]{0,100}")) metadata.put("path", path);
        }
        return new Parsed(eventId, name, productId, impressionId, metadata, clientTime);
    }
}
