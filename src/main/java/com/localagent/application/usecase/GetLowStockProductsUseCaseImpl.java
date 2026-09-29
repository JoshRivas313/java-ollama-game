package com.localagent.application.usecase;

import com.localagent.application.dto.ProductResult;
import com.localagent.application.port.in.GetLowStockProductsUseCase;
import com.localagent.application.port.out.ProductPersistencePort;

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
