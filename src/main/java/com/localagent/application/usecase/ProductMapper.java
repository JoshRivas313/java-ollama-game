package com.localagent.application.usecase;

import com.localagent.application.dto.ProductResult;
import com.localagent.domain.model.Product;

final class ProductMapper {

    private ProductMapper() {
    }

    static ProductResult toResult(Product p) {
        return new ProductResult(p.getId(), p.getName(), p.getStock(), p.getMinimumStock(), p.getPrice(),
                p.isLowStock());
    }
}
