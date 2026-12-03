package vn.edu.dhktpm19att.group10.petfood.catalog;

/** Response bodies of the catalog module. Repository rows never leave the service layer. */
final class CatalogDtos {
    private CatalogDtos() {}

    // ---- public catalog ----

    record CategoryResponse(String id, String name, String slug) {
        static CategoryResponse from(CatalogRepository.Category c) {
            return new CategoryResponse(c.id(), c.name(), c.slug());
        }
    }

    record ProductResponse(String id, String sku, String name, String description, String species,
            String lifeStage, String brand, int weightGrams, String price, int availableStock, String imageUrl,
            String categoryId, String categoryName) {
        static ProductResponse from(CatalogRepository.Product p) {
            return new ProductResponse(p.id(), p.sku(), p.name(), p.description(), p.species(), p.lifeStage(),
                    p.brand(), p.weightGrams(), p.price(), p.availableStock(), p.imageUrl(), p.categoryId(),
                    p.categoryName());
        }
    }

    // ---- admin catalog ----

    record AdminCategoryResponse(String id, String name, String slug, String status, long version,
            long productCount) {
        static AdminCategoryResponse from(Category c, long productCount) {
            return new AdminCategoryResponse(c.getId().toString(), c.getName(), c.getSlug(), c.getStatus(),
                    c.getVersion(), productCount);
        }
    }

    record AdminProductResponse(String id, String sku, String name, String description, String species,
            String lifeStage, String brand, int weightGrams, String price, int availableStock, String imageUrl,
            String status, long contentVersion, long version, String categoryId, String categoryName,
            String categoryStatus) {
        static AdminProductResponse from(Product p) {
            var category = p.getCategory();
            return new AdminProductResponse(p.getId().toString(), p.getSku(), p.getName(), p.getDescription(),
                    p.getSpecies(), p.getLifeStage(), p.getBrand(), p.getWeightGrams(), p.getPrice().toPlainString(),
                    p.getAvailableStock(), p.getImageUrl(), p.getStatus(), p.getContentVersion(), p.getVersion(),
                    category.getId().toString(), category.getName(), category.getStatus());
        }
    }
}
