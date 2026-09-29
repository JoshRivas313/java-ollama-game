package com.localagent.application.usecase;

import com.localagent.application.dto.RestockOrderResult;
import com.localagent.application.port.in.GetRestockOrdersUseCase;
import com.localagent.application.port.out.ProductPersistencePort;
import com.localagent.application.port.out.RestockOrderPersistencePort;

import java.util.List;

public class GetRestockOrdersUseCaseImpl implements GetRestockOrdersUseCase {

    private final RestockOrderPersistencePort orders;
    private final ProductPersistencePort products;

    public GetRestockOrdersUseCaseImpl(RestockOrderPersistencePort orders, ProductPersistencePort products) {
        this.orders = orders;
        this.products = products;
    }

    @Override
    public List<RestockOrderResult> getAll() {
        return orders.findAll().stream().map(o -> RestockOrderMapper.toResult(o, products)).toList();
    }
}
