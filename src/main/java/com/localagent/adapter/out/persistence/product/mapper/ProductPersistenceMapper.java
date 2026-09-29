package com.localagent.adapter.out.persistence.product.mapper;

import com.localagent.adapter.out.persistence.product.entity.ProductEntity;
import com.localagent.domain.model.Product;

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
