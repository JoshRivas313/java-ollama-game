package com.localagent.adapter.in.http.dto.response;

import com.localagent.application.dto.ProductResult;

import java.math.BigDecimal;

/** Contrato público de un producto; independiente del tipo interno de la capa de aplicación. */
public record ProductResponse(Long id, String name, int stock, int minimumStock, BigDecimal price, boolean lowStock) {

    public static ProductResponse from(ProductResult r) {
        return new ProductResponse(r.id(), r.name(), r.stock(), r.minimumStock(), r.price(), r.lowStock());
    }
}
