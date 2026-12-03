package vn.edu.dhktpm19att.group10.petfood.assistant;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Keeps product vectors in step with the catalog. Admin edits bump content_version, which makes the old vector
 * stale; this job re-embeds ACTIVE products in small batches so the API quota is spent gradually.
 */
@Component
class ProductEmbeddingIndexer {
    private static final Logger log = LoggerFactory.getLogger(ProductEmbeddingIndexer.class);
    private static final int BATCH = 20;

    private final AssistantRepository repository;
    private final AiClient ai;

    ProductEmbeddingIndexer(AssistantRepository repository, AiClient ai) {
        this.repository = repository;
        this.ai = ai;
    }

    @Scheduled(fixedDelayString = "${app.ai.index-interval-ms:60000}", initialDelay = 10000)
    void scheduled() {
        if (!ai.enabled()) return;
        try {
            indexBatch();
        } catch (AiClient.Unavailable unavailable) {
            log.warn("Product indexing paused: {}", unavailable.getMessage());
        }
    }

    /** Embeds up to one batch of missing or stale products and returns how many were stored. */
    int indexBatch() {
        String model = ai.embeddingModel();
        int stored = 0;
        for (var product : repository.dueForEmbedding(model, BATCH)) {
            String text = document(product.name(), product.brand(), product.category(), product.species(),
                    product.lifeStage(), product.weightGrams(), product.description());
            float[] vector = ai.embed(text, AiClient.Purpose.DOCUMENT);
            if (vector.length != AiClient.DIMENSIONS) {
                throw new AiClient.Unavailable("Embedding có số chiều không đúng " + AiClient.DIMENSIONS + ".");
            }
            stored += repository.saveEmbedding(product.id(), model, product.version(), vector);
        }
        return stored;
    }

    /** Only reviewed catalog fields are embedded; no customer data goes to the model (BR25). */
    static String document(String name, String brand, String category, String species, String lifeStage,
            int weightGrams, String description) {
        return "Sản phẩm: " + name + "\nThương hiệu: " + brand + "\nDanh mục: " + category
                + "\nLoài: " + species + "\nĐộ tuổi: " + lifeStage + "\nKhối lượng: " + weightGrams + " g"
                + "\nMô tả: " + description;
    }

}
