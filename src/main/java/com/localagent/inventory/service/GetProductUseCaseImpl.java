package com.localagent.inventory.service;

import com.localagent.common.service.PageResult;
import com.localagent.common.service.PageQuery;
import com.localagent.inventory.service.ProductResult;
import com.localagent.inventory.service.GetProductUseCase;
import com.localagent.inventory.service.ProductPersistencePort;
import com.localagent.inventory.model.ProductNotFoundException;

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
    public List<ProductResult> searchByName(String name) {
        List<ProductResult> matches = products.searchByName(name).stream().map(ProductMapper::toResult).toList();
        if (matches.isEmpty()) {
            throw ProductNotFoundException.withName(name);
        }
        return matches;
    }

    @Override
    public PageResult<ProductResult> getPage(PageQuery query) {
        return products.findPage(query).map(ProductMapper::toResult);
    }
}
