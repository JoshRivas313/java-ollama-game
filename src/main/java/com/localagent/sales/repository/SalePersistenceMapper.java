package com.localagent.sales.repository;

import com.localagent.sales.repository.SaleEntity;
import com.localagent.sales.model.Sale;

public final class SalePersistenceMapper {

    private SalePersistenceMapper() {
    }

    public static Sale toDomain(SaleEntity e) {
        return new Sale(e.getId(), e.getProductId(), e.getQuantity(), e.getTotal(), e.getDate());
    }
}
