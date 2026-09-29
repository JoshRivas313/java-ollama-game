package com.localagent.adapter.out.persistence.restock.mapper;

import com.localagent.adapter.out.persistence.restock.entity.RestockOrderEntity;
import com.localagent.adapter.out.persistence.restock.entity.RestockOrderItemEntity;
import com.localagent.domain.model.RestockOrder;
import com.localagent.domain.model.RestockOrderItem;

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
