package com.localagent.adapter.out.persistence.sale.mapper;

import com.localagent.adapter.out.persistence.sale.entity.SaleEntity;
import com.localagent.domain.model.Sale;

public final class SalePersistenceMapper {

    private SalePersistenceMapper() {
    }

    public static Sale toDomain(SaleEntity e) {
        return new Sale(e.getId(), e.getProductId(), e.getQuantity(), e.getTotal(), e.getDate());
    }
}
