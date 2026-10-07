package com.localagent.application.usecase;

import com.localagent.application.dto.PageResult;
import com.localagent.application.dto.PageQuery;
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
