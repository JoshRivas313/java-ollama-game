package com.localagent.inventory.service;

import com.localagent.inventory.service.ProductResult;
import com.localagent.inventory.model.Product;

final class ProductMapper {

    private ProductMapper() {
    }

    static ProductResult toResult(Product p) {
        return new ProductResult(p.getId(), p.getName(), p.getStock(), p.getMinimumStock(), p.getPrice(),
                p.isLowStock());
    }
}
