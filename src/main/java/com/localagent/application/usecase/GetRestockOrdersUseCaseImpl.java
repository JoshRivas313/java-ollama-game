package com.localagent.application.usecase;

import com.localagent.domain.model.RestockOrder;
import com.localagent.application.dto.PageResult;
import com.localagent.application.dto.PageQuery;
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
    public PageResult<RestockOrderResult> getPage(PageQuery query) {
        PageResult<RestockOrder> page = orders.findPage(query);
        return new PageResult<>(RestockOrderMapper.toResults(page.content(), products), page.page(), page.size(),
                page.totalElements());
    }
}
