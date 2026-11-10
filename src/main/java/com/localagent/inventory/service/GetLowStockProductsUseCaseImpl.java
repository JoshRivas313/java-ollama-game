package com.localagent.inventory.service;

import com.localagent.inventory.service.ProductResult;
import com.localagent.inventory.service.GetLowStockProductsUseCase;
import com.localagent.inventory.service.ProductPersistencePort;

import java.util.List;

public class GetLowStockProductsUseCaseImpl implements GetLowStockProductsUseCase {

    private final ProductPersistencePort products;

    public GetLowStockProductsUseCaseImpl(ProductPersistencePort products) {
        this.products = products;
    }

    @Override
    public List<ProductResult> getLowStockProducts() {
        return products.findLowStock().stream().map(ProductMapper::toResult).toList();
    }
}
