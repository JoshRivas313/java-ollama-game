package com.localagent.application.usecase;

import com.localagent.application.dto.ProductResult;
import com.localagent.application.port.in.GetProductUseCase;
import com.localagent.application.port.out.ProductPersistencePort;
import com.localagent.domain.exception.ProductNotFoundException;

import java.util.List;

public class GetProductUseCaseImpl implements GetProductUseCase {

    private final ProductPersistencePort products;

    public GetProductUseCaseImpl(ProductPersistencePort products) {
        this.products = products;
    }

    @Override
    public ProductResult byId(long id) {
        return products.findById(id).map(ProductMapper::toResult)
                .orElseThrow(() -> ProductNotFoundException.withId(id));
    }

    @Override
    public ProductResult byName(String name) {
        return products.findByName(name).map(ProductMapper::toResult)
                .orElseThrow(() -> ProductNotFoundException.withName(name));
    }

    @Override
    public List<ProductResult> listAll() {
        return products.findAll().stream().map(ProductMapper::toResult).toList();
    }
}
