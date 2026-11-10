package com.localagent.inventory.repository;

import com.localagent.inventory.repository.ProductEntity;
import com.localagent.inventory.model.Product;

public final class ProductPersistenceMapper {

    private ProductPersistenceMapper() {
    }

    public static Product toDomain(ProductEntity e) {
        return new Product(e.getId(), e.getName(), e.getStock(), e.getMinimumStock(), e.getPrice());
    }

    public static ProductEntity toEntity(Product p) {
        return new ProductEntity(p.getId(), p.getName(), p.getStock(), p.getMinimumStock(), p.getPrice());
    }
}
