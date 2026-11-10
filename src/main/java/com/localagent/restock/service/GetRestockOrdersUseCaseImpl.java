package com.localagent.restock.service;

import com.localagent.restock.model.RestockOrder;
import com.localagent.common.service.PageResult;
import com.localagent.common.service.PageQuery;
import com.localagent.restock.service.RestockOrderResult;
import com.localagent.restock.service.GetRestockOrdersUseCase;
import com.localagent.inventory.service.ProductPersistencePort;
import com.localagent.restock.service.RestockOrderPersistencePort;

import java.util.List;

public class GetRestockOrdersUseCaseImpl implements GetRestockOrdersUseCase {

    private final RestockOrderPersistencePort orders;
    private final ProductPersistencePort products;

    public GetRestockOrdersUseCaseImpl(RestockOrderPersistencePort orders, ProductPersistencePort products) {
        this.orders = orders;
        this.products = products;
    }

    @Override
    public PageResult<RestockOrderResult> getPage(PageQuery query) {
        PageResult<RestockOrder> page = orders.findPage(query);
        return new PageResult<>(RestockOrderMapper.toResults(page.content(), products), page.page(), page.size(),
                page.totalElements());
    }
}
