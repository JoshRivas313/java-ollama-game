package com.localagent.restock.repository;

import com.localagent.restock.repository.RestockOrderEntity;
import com.localagent.restock.repository.RestockOrderItemEntity;
import com.localagent.restock.model.RestockOrder;
import com.localagent.restock.model.RestockOrderItem;

public final class RestockPersistenceMapper {

    private RestockPersistenceMapper() {
    }

    public static RestockOrder toDomain(RestockOrderEntity e) {
        return new RestockOrder(e.getId(), e.getStatus(), e.getCreatedAt(),
                e.getItems().stream().map(i -> new RestockOrderItem(i.getProductId(), i.getQuantity())).toList());
    }

    public static RestockOrderEntity toEntity(RestockOrder o) {
        return new RestockOrderEntity(o.getId(), o.getStatus(), o.getCreatedAt(),
                o.getItems().stream().map(i -> new RestockOrderItemEntity(i.productId(), i.quantity())).toList());
    }
}
