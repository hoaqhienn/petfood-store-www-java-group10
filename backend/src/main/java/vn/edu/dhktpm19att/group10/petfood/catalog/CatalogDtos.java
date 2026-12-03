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
        static AdminCategoryResponse from(AdminCatalogRepository.Category c) {
            return new AdminCategoryResponse(c.id(), c.name(), c.slug(), c.status(), c.version(), c.productCount());
        }
    }

    record AdminProductResponse(String id, String sku, String name, String description, String species,
            String lifeStage, String brand, int weightGrams, String price, int availableStock, String imageUrl,
            String status, long contentVersion, long version, String categoryId, String categoryName,
            String categoryStatus) {
        static AdminProductResponse from(AdminCatalogRepository.Product p) {
            return new AdminProductResponse(p.id(), p.sku(), p.name(), p.description(), p.species(),
                    p.lifeStage(), p.brand(), p.weightGrams(), p.price(), p.availableStock(), p.imageUrl(),
                    p.status(), p.contentVersion(), p.version(), p.categoryId(), p.categoryName(),
                    p.categoryStatus());
        }
    }
}
