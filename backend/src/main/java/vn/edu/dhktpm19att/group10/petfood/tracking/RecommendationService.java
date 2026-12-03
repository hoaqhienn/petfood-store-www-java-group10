package vn.edu.dhktpm19att.group10.petfood.tracking;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import jakarta.servlet.http.HttpSession;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vn.edu.dhktpm19att.group10.petfood.common.ApiException;
import vn.edu.dhktpm19att.group10.petfood.tracking.TrackingRepository.Pick;

/**
 * Recommendations (F15). Personalized only with consent and only from this visitor's own history or pets;
 * otherwise the store's best sellers. Only products in stock are suggested.
 */
@Service
class RecommendationService {
    private final TrackingService consents;
    private final TrackingRepository tracking;

    RecommendationService(TrackingService consents, TrackingRepository tracking) {
        this.consents = consents;
        this.tracking = tracking;
    }

    record Recommendations(UUID recommendationId, boolean personalized, List<Item> items) {}
    record Item(UUID impressionId, String productId, String name, String price, int availableStock, String link,
            String reason) {}
    private record Profile(String species, String lifeStage, String reason) {}

    @Transactional
    public Recommendations recommend(int limit, HttpSession session, Authentication auth) {
        if (limit < 1 || limit > 12) throw new ApiException(400, "INVALID_QUERY", "limit phải từ 1 đến 12.");
        var subject = TrackingService.subject(session, auth);
        var consent = consents.consent(subject);
        Profile profile = consent.personalization() ? profile(subject) : null;
        List<Pick> picks = new ArrayList<>();
        boolean personalized = false;
        if (profile != null) {
            picks = tracking.picksFor(profile.species(), profile.lifeStage(), limit);
            personalized = !picks.isEmpty();
        }
        if (picks.isEmpty()) picks = tracking.popular(limit);

        UUID recommendationId = UUID.randomUUID();
        String reason = personalized ? profile.reason() : "Được nhiều khách mua gần đây.";
        var items = new ArrayList<Item>();
        for (int i = 0; i < picks.size(); i++) {
            var pick = picks.get(i);
            UUID impression = UUID.randomUUID();
            // Impressions are stored only with analytics consent, so CTR covers the consenting visitors only.
            if (consent.analytics()) {
                tracking.insertImpression(impression, recommendationId, subject.key(), subject.anonToken(),
                        subject.userId(), Long.parseLong(pick.id()), i, personalized);
            }
            items.add(new Item(impression, pick.id(), pick.name(), pick.price(), pick.availableStock(),
                    "/products/" + pick.id(), reason));
        }
        return new Recommendations(recommendationId, personalized, items);
    }

    /**
     * What this visitor's own history says: the species and life stage they viewed most in 90 days, or else the
     * species of their own pet profiles. Never uses another visitor's data (AC29).
     */
    private Profile profile(TrackingService.Subject subject) {
        var viewed = tracking.mostViewed(subject.key());
        if (viewed.isPresent()) {
            String stage = TrackingService.LIFE_STAGES.contains(viewed.get().lifeStage()) ? viewed.get().lifeStage() : null;
            return new Profile(viewed.get().species(), stage, "Gợi ý theo các sản phẩm bạn đã xem gần đây.");
        }
        if (subject.userId() == null) return null;
        return tracking.mostCommonPetSpecies(subject.userId())
                .map(species -> new Profile(species, null, "Gợi ý theo hồ sơ thú cưng của bạn."))
                .orElse(null);
    }
}
