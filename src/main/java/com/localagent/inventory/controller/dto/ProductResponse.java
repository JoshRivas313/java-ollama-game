package com.localagent.inventory.controller.dto;

import com.localagent.inventory.service.ProductResult;

import java.math.BigDecimal;

/** Contrato público de un producto; independiente del tipo interno de la capa de aplicación. */
public record ProductResponse(Long id, String name, int stock, int minimumStock, BigDecimal price, boolean lowStock) {

    public static ProductResponse from(ProductResult r) {
        return new ProductResponse(r.id(), r.name(), r.stock(), r.minimumStock(), r.price(), r.lowStock());
    }
}
