package com.localagent.application.usecase;

import com.localagent.application.dto.RestockOrderResult;
import com.localagent.application.port.out.ProductPersistencePort;
import com.localagent.domain.model.Product;
import com.localagent.domain.model.RestockOrder;

import java.util.List;

final class RestockOrderMapper {

    private RestockOrderMapper() {
    }

    static RestockOrderResult toResult(RestockOrder order, ProductPersistencePort products) {
        List<RestockOrderResult.Item> items = order.getItems().stream().map(i -> {
            Product p = products.findById(i.productId()).orElse(null);
            return new RestockOrderResult.Item(i.productId(), p == null ? "desconocido" : p.getName(),
                    p == null ? 0 : p.getStock(), i.quantity());
        }).toList();
        return new RestockOrderResult(order.getId(), order.getStatus().name(), order.getCreatedAt(), items);
    }
}
