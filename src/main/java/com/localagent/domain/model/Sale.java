package com.localagent.domain.model;

import com.localagent.domain.exception.InvalidQuantityException;

import java.math.BigDecimal;
import java.time.LocalDate;

public record Sale(Long id, long productId, int quantity, BigDecimal total, LocalDate date) {

    public Sale {
        if (quantity <= 0) {
            throw new InvalidQuantityException("La cantidad vendida debe ser mayor a cero");
        }
    }
}
